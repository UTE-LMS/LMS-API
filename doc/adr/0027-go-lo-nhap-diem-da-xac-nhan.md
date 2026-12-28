# ADR 0027: Gỡ lô nhập điểm đã xác nhận

- **Trạng thái:** ĐÃ CHỐT theo yêu cầu của sinh viên trong phiên làm việc ngày 2026-12-26.
- **Ngày:** 2026-12-26
- **Liên quan:** US-24/AC-4, TD-36, TD-31, ADR 0013, ADR 0024; `plan/F05b-nhap-diem.md` D15, D17

## Bối cảnh

`POST /api/v1/import-batches/{id}/rollback` chỉ hủy được lô chưa xác nhận; lô `CONFIRMED` trả 422. Giảng viên lưu nhầm tệp
không có đường quay lại, chỉ có thể nhập lại điểm bằng chính sách `OVERWRITE`, và không xóa được điểm đã thêm nhầm.

Rà mã trước khi làm cho thấy dữ liệu cũ **không đủ** để khôi phục lô `OVERWRITE`:

- `scores` bị ghi đè tại chỗ: `rawScore`, `maxScore`, `importBatchId`, `sourceRow`, `updatedBy`, `updatedAt`.
- `audit_logs` `SCORE_UPDATE` chỉ lưu tối đa 200 ô, chỉ những ô đổi giá trị, và không lưu `importBatchId`, `sourceRow`,
  `updatedAt` cũ. Vì vậy nhật ký là dấu vết để đọc, không phải nguồn khôi phục.

## Quyết định

1. **Lưu giá trị cũ ngay trên điểm.** Trước khi ghi đè, `ImportBatchConfirmProcessor` thêm giá trị hiện tại vào cuối
   `scores.previousVersions[]` (`rawScore`, `maxScore`, `importBatchId`, `sourceRow`, `updatedBy`, `updatedAt`).
   `import_batches.stats` có thêm `insertedCount`, `overwrittenCount`.
2. **Gỡ lô `CONFIRMED`** dùng lại endpoint `/rollback`, thân `{ "reason": "..." }`, trong một transaction:
   - điểm lô ghi đè trở về phần tử cuối của `previousVersions` (phần tử đó được lấy ra); điểm lô thêm mới bị xóa;
   - còn điểm khác trong bài thì tính lại mức đạt CLO (ADR 0024) và giữ `SCORE_ENTERED`; không còn điểm nào thì xóa
     `assessment_clo_results`, bỏ `attainmentSummary` và đưa bài về `LOCKED`;
   - lô chuyển `ROLLED_BACK` (giữ `confirmedBy`, `confirmedAt`); các `calculation_runs` `SUCCESS` của lớp bị đánh dấu
     `isStale`;
   - ghi hai `audit_logs` có lý do: `STATUS_CHANGE` trên lô (trạng thái, số điểm xóa/khôi phục) và `SCORE_UPDATE` (giá trị
     trước/sau từng ô, tối đa 200 ô như lúc xác nhận). Không thêm `AuditAction` mới.
3. **Điều kiện.** Thiếu một điều kiện thì từ chối và không đổi gì:

| Điều kiện | Khi vi phạm |
|---|---|
| Quyền giống xác nhận: `ADMIN` hoặc giảng viên phụ trách lớp | 403 |
| Có lý do, tối đa 500 ký tự | 400 `VALIDATION_ERROR` |
| Lớp không `LOCKED` | 422 `SECTION_SCORE_LOCKED` |
| Lớp không có lượt tính đang `PENDING`/`PROCESSING` | 422 `CALCULATION_RUNNING` |
| Không có lượt tính chính thức `SUCCESS` của lớp kết thúc từ lúc lô được xác nhận trở đi (kể cả lượt đã `isStale`) | 422 `SCORES_USED_IN_OFFICIAL_RUN` |
| Mọi điểm của lô vẫn mang mã lô, tức chưa bị lô sau ghi đè | 422 `SCORES_CHANGED_LATER` (gỡ lô sau trước) |
| Lô `OVERWRITE` có `overwrittenCount` (xác nhận từ khi có ADR này) | 422 `PREVIOUS_SCORES_UNKNOWN` |
| Số điểm và số giá trị cũ khớp thống kê của lô | 422 `SCORES_INCONSISTENT` / `SCORE_COUNT_UNKNOWN` |

4. Lô chưa xác nhận vẫn hủy như trước, không cần thân yêu cầu hay lý do. Gỡ xong thì nhập lại được chính tệp đó, vì kiểm tra
   trùng checksum chỉ xét lô `CONFIRMED`.

Lượt tính chính thức xong **trước** khi lô được xác nhận không chặn, vì nó không thể đã đọc điểm của lô.

## Phương án đã cân nhắc và loại bỏ

- **Khôi phục từ `audit_logs`:** loại vì không đủ dữ liệu (xem Bối cảnh).
- **Lưu ảnh chụp trong `import_batches`:** loại vì lô 5.000 dòng có thể vượt giới hạn 16 MB của một document và làm nặng
  màn hình lịch sử.
- **Collection riêng cho giá trị cũ:** loại vì thêm collection, chỉ mục và một bước nối dữ liệu, trong khi giá trị cũ luôn
  được đọc cùng điểm.
- **Xóa điểm của lô `OVERWRITE` cũ rồi yêu cầu nhập lại:** loại vì làm mất điểm trước đó mà người dùng không biết.

## Đồng thời

Khóa lạc quan `revision` của lô và của bài cùng cơ chế báo xung đột ghi của MongoDB bảo đảm hai người gỡ cùng lô, hoặc gỡ
trong lúc xác nhận lô khác của cùng bài, thì chỉ có kết quả như chạy lần lượt; người thua nhận 409 hoặc 422.

**Giới hạn còn lại:** lượt tính được **bắt đầu đúng trong lúc** transaction gỡ lô đang chạy có thể đọc điểm cũ mà không bị
đánh dấu `isStale`, vì `calculation_runs` không ghi chung document nào với việc nhập điểm. Bước xác nhận lô đã có sẵn khe hở
này; muốn đóng phải sửa luồng tính (F06), ngoài phạm vi ADR này.

## Hệ quả

- Lô `OVERWRITE` xác nhận trước thay đổi này không gỡ được; muốn sửa thì nhập lại bằng `OVERWRITE`. Lô nhập mới
  (`REJECT_ON_CONFLICT`) cũ vẫn gỡ được vì mọi điểm đều do lô thêm.
- Mỗi lần ghi đè làm document `scores` lớn thêm một phần tử nhỏ. Validator cũ vẫn nhận trường mới nên không cần chuyển đổi dữ
  liệu; chạy lại `database_import.js` để kiểm tra kiểu của `previousVersions`.
- Tệp gốc của lô đã gỡ được giữ lại, nên điểm bị xóa vẫn truy được dù nhật ký chỉ lưu 200 ô.
