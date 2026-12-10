# ADR 0019 — Gộp import CLO và chương học vào luồng import đề cương

- **Trạng thái:** ĐÃ CHỐT theo yêu cầu của sinh viên trong phiên làm việc ngày 2026-12-10.
- **Ngày:** 2026-12-10
- **Liên quan:** `SyllabusController`, `SyllabusChapterController`, `SyllabusImportServiceImpl`, `SyllabusChapterServiceImpl`, `doc/adr/0014-import-ctdt-de-cuong-va-do-luong-4-cap-clo-pi-plo.md`, `doc/adr/0015-nhap-tep-excel-xlsx.md`.

## 1. Bối cảnh

1. Trước đây, việc nhập dữ liệu đề cương tách làm hai bước rời rạc: `POST /api/v1/courses/{courseId}/syllabi/import` chỉ nhập danh sách CLO (`clos`), và `POST /api/v1/syllabi/{syllabusId}/chapters/import` nhập riêng danh sách chương (`syllabus_chapters`) với cột `cloCodes` tùy chọn.
2. Việc tách lẻ cho phép tạo đề cương có CLO nhưng không có chương hoặc chương chưa gán CLO, làm mất liên kết đầy đủ giữa chương học và CLO khi giảng viên thiết lập bài kiểm tra và kiểm tra độ phủ CLO theo chương (`AssessmentChapterCoverageEvaluator`).

## 2. Quyết định

1. **Gỡ bỏ 2 endpoint import chương lẻ:**
   - Gỡ `GET /api/v1/syllabi/{syllabusId}/chapters/import-template` và `POST /api/v1/syllabi/{syllabusId}/chapters/import` (cùng DTO `SyllabusChapterImportResponse`).
   - Giữ lại duy nhất `GET /api/v1/syllabi/{syllabusId}/chapters` để tra cứu danh sách chương kèm CLO.
2. **Gộp luồng tải tệp mẫu và import đề cương (Excel 2 sheet / CSV 2 tệp):**
   - `GET /api/v1/courses/{courseId}/syllabi/import-template`:
     - `format=xlsx`: trả về 1 tệp `syllabus-template.xlsx` gồm 2 sheet `CLOs` và `Chapters`.
     - `format=csv` (mặc định): bổ sung tham số `part=clos|chapters` (mặc định `clos`) để tải `syllabus-clo-template.csv` hoặc `syllabus-chapters-template.csv`.
   - `POST /api/v1/courses/{courseId}/syllabi/import` và `/import/preview`:
     - Nhận `@RequestPart("file")` và `@RequestPart(value = "chaptersFile", required = false)`.
     - Nếu `file` là `.xlsx`: bắt buộc workbook có đủ 2 sheet `CLOs` và `Chapters` (không gửi kèm `chaptersFile`).
     - Nếu `file` là `.csv`: bắt buộc gửi kèm `chaptersFile` định dạng `.csv`.
3. **Ràng buộc gán CLO 2 chiều và bảo toàn tham chiếu khi re-import:**
   - Mọi chương bắt buộc khai báo cột `cloCodes` với **ít nhất 1 mã CLO** hợp lệ thuộc danh sách CLO cùng lượt import.
   - Mọi CLO được khai báo trong sheet/tệp `CLOs` bắt buộc phải thuộc **ít nhất 1 chương**.
   - Khi re-import cùng `version` (nếu chưa `ARCHIVED`): giữ nguyên `_id` của chương trùng `code` (cập nhật `title`, `description`, `cloIds` theo CLO mới) để bảo toàn tham chiếu `Assessment.chapterIds`; chặn xóa chương (422) nếu chương đó đang được gắn vào bài đánh giá của đề cương.

## 3. Hệ quả

- `SyllabusCsvImportResponse` bổ sung `chapterCount` và `chapters` để trả đầy đủ dữ liệu sau import và `confirm-import`.
- Đảm bảo 100% đề cương mới nạp đều có đầy đủ tập CLO, chương học và ánh xạ 2 chiều giữa chúng ngay trong một transaction.
- Frontend (`LMS-UI`) cần cập nhật giao diện import đề cương: tải mẫu Excel 2 sheet hoặc 2 mẫu CSV (`part=clos` / `part=chapters`), gửi 1 tệp `.xlsx` hoặc 2 tệp `.csv` (`file` + `chaptersFile`) và gỡ nút import chương riêng lẻ trên màn hình chi tiết đề cương.
