# ADR 0030 — Bỏ cột `courseCodes` khỏi tệp import phiên bản CTĐT và tự động điền `pis.courseIds` khi import liên kết CLO–PI

- **Trạng thái:** Chấp nhận (thay thế [ADR 0026](0026-gioi-han-pi-theo-hoc-phan.md))
- **Ngày:** 2026-12-29

## Bối cảnh

Theo ADR 0026, tệp import phiên bản chương trình đào tạo (`POST /api/v1/program-versions/import`) chứa cột `courseCodes` trên từng dòng PI để khai báo trước học phần nào được đóng góp vào PI đó (`pis.courseIds`), đồng thời tự sinh `program_courses` và chặn ánh xạ CLO–PI nếu học phần chưa nằm trong `pis.courseIds`.

Trong thực tế vận hành, việc phải điền danh sách mã học phần ngay trên tệp import PLO/PI gây trùng lặp với luồng nhập khung học phần riêng (`POST /api/v1/program-versions/{programVersionId}/courses/import`) và rườm rà khi lập tệp CTĐT. Thay vào đó, quan hệ PI gồm những học phần nào phát sinh trực tiếp từ bước khai báo/import ánh xạ CLO–PI của từng đề cương học phần.

## Quyết định

1. **Bỏ hẳn cột `courseCodes` khỏi tệp mẫu và bộ đọc import phiên bản CTĐT** (`ProgramImportParser`, `ProgramImportServiceImpl`):
   - Tệp mẫu CSV và sheet `PIs` của tệp mẫu XLSX không còn cột `courseCodes`.
   - Khi import phiên bản CTĐT, `pis.courseIds` khởi tạo rỗng (`[]`), `courseCount = 0`, và thao tác import đè phiên bản `ACTIVE` không xóa dữ liệu `program_courses` đã nhập riêng.
   - Danh sách học phần thuộc phiên bản CTĐT (`program_courses`) được quản lý độc lập qua API khung học phần (`/api/v1/program-versions/{programVersionId}/courses/import`).
2. **Tự động cập nhật `pis.courseIds` khi import liên kết CLO–PI** (`CloPiLinkServiceImpl`):
   - Bỏ ràng buộc chặn `pi.getCourseIds().contains(courseId)` khi xem trước hoặc import liên kết CLO–PI; vẫn giữ ràng buộc học phần của đề cương phải thuộc phiên bản CTĐT (`program_courses`).
   - Tệp mẫu import CLO–PI (CSV và sheet tham khảo khóa chống sửa trên XLSX) liệt kê toàn bộ PI của phiên bản CTĐT.
   - Khi `importLinks` ghi vào CSDL, hệ thống tự động thêm `syllabus.courseId` vào `pis.courseIds` của các PI được liên kết (không trùng lặp). Thao tác `previewImportLinks` không ghi CSDL và không sửa `pis.courseIds`.
   - Dọn bỏ các phương thức nội bộ không còn endpoint (`createLink`, `deleteLink`) trong `CloPiLinkService` / `CloPiLinkServiceImpl`.

## Hệ quả

- Nhập liệu CTĐT tách bạch rõ ràng: (1) Import PLO/PI → (2) Import khung học phần (`program_courses`) → (3) Import đề cương & ánh xạ CLO–PI (tự động điền `pis.courseIds`).
- Không làm thay đổi schema MongoDB (`pis.courseIds` vẫn giữ nguyên kiểu mảng ObjectId) và không ảnh hưởng công thức tính CLO/PI/PLO.
- Bỏ lớp kiểm soát chặn trước theo ma trận học phần–PI ở bước tạo liên kết; độ chính xác của ánh xạ CLO–PI do người quản lý học thuật kiểm tra ở bước xem trước (`preview`) trước khi import.
