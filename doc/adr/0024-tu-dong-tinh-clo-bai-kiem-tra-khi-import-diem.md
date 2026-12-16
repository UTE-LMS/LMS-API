# ADR 0024: Tự động tính mức độ đạt CLO của bài kiểm tra khi import điểm và tách collection `assessment_clo_results`

- **Trạng thái:** Đã chấp nhận và triển khai (chờ sinh viên rà soát)
- **Ngày:** 2026-12-16
- **Người đề xuất:** minhat5

## Bối cảnh

Trước đây, luồng xác nhận import điểm (`POST /api/v1/import-batches/{id}/confirm`) chỉ lưu bản ghi vào `scores` và đánh dấu `stale = true` cho các lượt tính cũ. Giảng viên muốn xem mức đạt CLO của bài kiểm tra phải chờ đủ các bài kiểm tra trong lớp có tổng trọng số `cloWeights = 1.0` rồi mới chạy `CalculationRun` (`ASSESSMENT_CLO -> CLO -> PI -> PLO`). Ngoài ra:

- Việc hiển thị `ASSESSMENT_CLO` trong màn hình Đo lường chuẩn đầu ra là không cần thiết vì giảng viên xem trực tiếp trong màn hình bài kiểm tra.
- Mỗi lần chạy đo lường `CLO -> PI -> PLO`, engine phải quét lại toàn bộ `scores` từng câu hỏi của từng bài kiểm tra, gây dư thừa chi phí tính toán.

## Quyết định

1. **Thêm collection mới `assessment_clo_results` (25 → 26 collections)** với đúng 9 trường nghiệp vụ cốt lõi (`sectionId`, `assessmentId`, `cloId`, `studentId`, `status`, `value`, `passThreshold`, `passed`, `inputs[]`), khóa duy nhất `{ sectionId, assessmentId, cloId, studentId }`.
2. **Nhúng tóm tắt `attainmentSummary` trực tiếp vào document `assessments`** (tương tự `coverageSummary`) gồm `calculatedAt`, `enrolledCount` và `byClo[]` để UI bài kiểm tra hiển thị ngay mà không cần truy vấn phụ.
3. **Tự động tính và cập nhật ngay khi xác nhận import điểm (`ImportBatchConfirmProcessor.confirm`):** xóa kết quả cũ trong `assessment_clo_results` của bài đó, gọi `CourseCloCalculationEngine.computeAssessmentCloAttainment(...)` tính từ `scores` hiện hành, ghi `assessment_clo_results` và cập nhật `assessments.attainmentSummary` trong cùng luồng.
4. **Bỏ `ASSESSMENT_CLO` khỏi `ResultLevel` và `ASSESSMENT` khỏi `AggregateScopeType`:** `calculation_runs`, `student_results`, `aggregate_results` chỉ còn lưu 3 cấp đo lường chính thức `CLO -> PI -> PLO`. Bổ sung `ResultInputSourceType.ASSESSMENT_CLO_RESULT` để giữ nguyên chuỗi truy vết ngược `PLO -> PI -> CLO -> assessment_clo_results -> scores -> import_batches`.
5. **Tái sử dụng khi chạy đo lường `CLO -> PI -> PLO` (`CalculationServiceImpl`):** nạp trực tiếp `assessment_clo_results` theo `sectionIdIn` thay vì quét lại `scores`; có nhánh tương thích ngược tự tính một lần nếu gặp bài `SCORE_ENTERED` cũ chưa có `assessment_clo_results`.
6. **Bổ sung API xem kết quả đạt CLO ngay trong bài kiểm tra và truy vết:**
   - `GET /api/v1/assessments/{id}/attainment`
   - `GET /api/v1/sections/{sectionId}/assessments/{assessmentId}/attainment`
   - `GET /api/v1/trace/assessment-clo-results/{id}`

## Phương án đã cân nhắc và loại bỏ

- **Lưu `ASSESSMENT_CLO` trong `student_results` / `aggregate_results` với `runId = null`:** loại bỏ vì phải nới ràng buộc `runId` bắt buộc trên validator MongoDB và trộn lẫn dữ liệu động (cập nhật theo từng lần import) với snapshot bất biến của `calculation_runs`.

## Hệ quả

- **Tích cực:** Giảng viên thấy ngay mức đạt CLO sau khi import điểm bài kiểm tra kể cả khi chưa nhập các bài khác; `CalculationRun` gọn hơn và không tính lặp từ `scores`; truy vết ngược vẫn liền mạch 100%.
- **Cần đồng bộ:** Cập nhật Frontend `LMS-UI` để hiển thị `attainmentSummary` + gọi API `/attainment` trong màn hình bài kiểm tra và bỏ tab `ASSESSMENT_CLO` khỏi màn hình đo lường.
- **Lưu ý dữ liệu cũ:** Các bài `SCORE_ENTERED` tạo trước thay đổi sẽ tự được tính bù một lần ở lượt chạy `CalculationRun` đầu tiên.
