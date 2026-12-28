# ADR 0028 — Gợi ý trọng số CLO và xem trước mức đạt CLO trước khi xác nhận điểm

- **Trạng thái:** ĐÃ CHỐT theo yêu cầu của sinh viên trong phiên làm việc ngày 2026-12-26.
- **Ngày:** 2026-12-26
- **Liên quan:** ADR 0014 (`cloWeights`, tự khóa ma trận), ADR 0024 (tính mức đạt CLO khi xác nhận điểm),
  `doc/dac-ta-thay-doi-nghiep-vu-va-phuong-an-tinh-clo.md` §4.3

## Bối cảnh

Nhận xét phản biện nêu hai điểm còn thiếu:

1. Giảng viên phải tự nhẩm trọng số `cloWeights` của từng bài. Hệ thống chỉ báo tổng của lớp đang `UNDER`/`EXACT`/`OVER`
   (`sectionCloWeightTotals`), không cho biết nên điền bao nhiêu.
2. Sau khi lô điểm được kiểm tra, giảng viên chỉ thấy số dòng hợp lệ. Mức đạt CLO chỉ có sau khi đã xác nhận và ghi điểm.

## Quyết định

### Phần A. Gợi ý trọng số

- Quy tắc duy nhất: với mỗi CLO, **gợi ý = 1 − tổng trọng số của các bài khác trong lớp**. Quy tắc này suy trực tiếp từ bất biến
  $\sum_p W_{p,j} = 1$.
- "Các bài khác" gồm mọi bài của lớp ở mọi trạng thái, kể cả `DRAFT`, để khớp với `sectionCloWeightTotals` đang hiển thị. Khi
  khóa bài, hệ thống vẫn chỉ cộng các bài đã khóa như trước.
- Các bài khác đã dùng hết (còn lại ≤ 1e-9) hoặc vượt 100%: không có gợi ý (`suggestedWeight = null`), giao diện nêu lý do.
- Chỉ có gợi ý khi bài là bản lớp (`SECTION`) còn `DRAFT`. CLO được gợi ý là CLO có trong `cloWeights` hoặc trong câu hỏi đã lưu.
- Backend tính và trả trong `GET /assessments/{id}/coverage` (`cloWeightSuggestions`). Giao diện chỉ điền vào form khi giảng viên
  bấm "Áp dụng"; sau đó vẫn sửa được và chỉ lưu khi bấm "Lưu trọng số".

### Phần B. Xem trước mức đạt

- `GET /import-batches/{id}/attainment-preview` trả tóm tắt dự kiến (`expected`), tóm tắt đang lưu (`current`) và số ô điểm sẽ
  thêm, ghi đè, đổi giá trị. Quyền giống xem lô.
- Chỉ dùng cho lô `VALIDATED`, với cùng điều kiện như xác nhận: lớp/bài còn cho nhập điểm và tệp được kiểm tra lại với dữ liệu hiện
  tại. Không đạt thì trả 422, vì con số dự kiến của một lô không xác nhận được sẽ gây hiểu nhầm.
- Điểm đang lưu được ghép với điểm trong lô ở bộ nhớ theo khóa (sinh viên, câu hỏi, CLO): có sẵn thì thay, chưa có thì thêm, sinh viên
  không có trong tệp giữ điểm cũ. Sau đó gọi `AssessmentAttainmentProcessor.compute(...)`, cũng là hàm mà bước xác nhận dùng.
- Không ghi gì vào CSDL, kể cả nhật ký.
- CLO thiếu ngưỡng đạt: trả 422 nêu mã CLO. Xác nhận lô đó cũng bị từ chối với cùng lý do. Sinh viên thiếu điểm được đếm ở
  `insufficientData`; không ai đủ dữ liệu thì `passRate = null` và giao diện ghi "Chưa đủ dữ liệu".
- Giao diện luôn gắn nhãn "Dự kiến, chưa lưu" và hiển thị số đạt trên số sinh viên đủ dữ liệu, kèm sĩ số.

## Phương án đã loại bỏ

- **Gợi ý theo số câu hỏi hoặc số điểm của CLO:** đặc tả giao việc phân bổ cho giảng viên theo độ khó và tầm quan trọng của bài;
  không có tài liệu nào quy định công thức này.
- **Tự điền hoặc tự lưu gợi ý:** giảng viên có thể còn dự định tạo thêm bài đo cùng CLO.
- **Chạy xác nhận trong transaction rồi rollback để lấy kết quả:** khóa dữ liệu và phụ thuộc vào rollback chỉ để đọc.
- **Tính dự kiến ở giao diện:** trái quy tắc UI không tự tính công thức đo lường.

## Tiêu chí chấp nhận và kiểm thử

| AC | Nội dung | Test |
|---|---|---|
| 0028/AC-1 | Dự kiến có số đạt, chưa đạt, thiếu dữ liệu, sĩ số và ngưỡng của từng CLO | `ImportBatchAttainmentPreviewIntegrationTest#firstImport_previewWritesNothingAndEqualsConfirmedResult` |
| 0028/AC-2 | Xem trước không ghi `import_batches`, `scores`, `assessments`, `assessment_clo_results`, `audit_logs` | cùng test trên và `#overwrite_previewIncludesExistingScores` |
| 0028/AC-3 | Dự kiến bằng đúng kết quả lưu sau khi xác nhận cùng lô | hai test trên |
| 0028/AC-4 | `OVERWRITE`: tính cả điểm đang lưu, điểm ghi đè và điểm thêm mới | `#overwrite_previewIncludesExistingScores` |
| 0028/AC-5 | CLO thiếu ngưỡng đạt: báo rõ, không trả 0% | `#missingThreshold_isReported`; UI `import-attainment-preview.component.spec.ts` |
| 0028/AC-6 | Lô không `VALIDATED`, dữ liệu đã đổi hoặc lớp khóa: 422 | `#onlyValidatedBatchCanBePreviewed`, `#changedDataOrLockedSection_isRejected` |
| 0028/AC-7 | Quyền giống xem lô | `#authorizationMatchesReadingTheBatch` |
| 0028/AC-8 | Gợi ý bằng phần còn lại; hết phần còn lại thì không gợi ý; chỉ cho bài lớp còn `DRAFT` | `CloWeightSuggesterTest`; `AssessmentCloEnrichmentTest#getCoverage_cloWeightSuggestionsOnlyForDraft` |
| 0028/AC-9 | Giảng viên phải bấm áp dụng, sửa lại được, không tự lưu | UI `clo-weight-suggestion.component.spec.ts`, `detail-assessment.component.spec.ts` |

## Hệ quả

- Xem trước đọc lại tệp gốc và kiểm tra lại mọi dòng, nên tốn thời gian gần bằng một lần kiểm tra lô.
- Nếu điểm, ghi danh hoặc ngưỡng đổi giữa lúc xem trước và lúc xác nhận thì kết quả thật theo dữ liệu lúc xác nhận.
- Gợi ý cho bài đầu tiên của lớp là 100%, vì chưa có bài nào khác đo CLO đó. Giảng viên cần giảm xuống nếu còn bài sau.
