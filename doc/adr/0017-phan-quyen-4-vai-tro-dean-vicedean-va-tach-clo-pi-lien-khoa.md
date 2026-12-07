# ADR 0017 — Chuyển đổi 4 vai trò theo `doc/phan-quyen.md` và tách luồng Import Đề cương / CLO–PI liên khoa

- **Trạng thái:** ĐÃ CHỐT theo quyết định của sinh viên trong phiên làm việc ngày 2026-12-04.
- **Ngày:** 2026-12-04
- **Liên quan:** `doc/phan-quyen.md`, `doc/ke-hoach-cap-nhat-phan-quyen-va-import.md`, ADR 0003, ADR 0014, ADR 0015.

## 1. Bối cảnh

1. Bảng phân quyền mới tại `doc/phan-quyen.md` tổ chức quản trị theo cơ cấu Khoa với 4 vai trò: `ADMIN`, `DEAN` (Trưởng khoa), `VICE_DEAN` (Phó trưởng khoa) và `LECTURER` (Giảng viên), thay thế cho bộ `ADMIN`, `PROGRAM_MANAGER`, `LECTURER`, `QA` của ADR 0014.
2. Mã nguồn trước đó gộp chung import Đề cương và liên kết `CLO–PI` qua tham số bắt buộc `programVersionId`, đồng thời khóa quyền theo khoa chủ quản học phần. Điều này làm các học phần dùng chung liên khoa (ví dụ môn Toán do Khoa KHƯD quản lý nhưng Khoa CNTT đưa vào CTĐT) không thể ánh xạ `CLO` sang `PI` của CTĐT khoa khác.

## 2. Quyết định

1. **Chuyển đổi 4 vai trò cốt lõi:**
   - `Role` gồm: `ADMIN`, `DEAN`, `VICE_DEAN`, `LECTURER`.
   - `DEAN` và `VICE_DEAN` có cùng phạm vi quyền quản lý theo Khoa (`facultyId`) như bảng `doc/phan-quyen.md`.
   - Tài khoản dữ liệu cũ mang `PROGRAM_MANAGER` được chuyển sang `DEAN`; tài khoản mang `QA` bị xóa hẳn khỏi collection `users` qua script `doc/migrations/migrate-roles-dean-vicedean.js`.
   - Đường dẫn nhân sự khoa trên `FacultyController` đổi sang `/api/v1/faculties/{facultyId}/managers`, `/api/v1/faculties/{facultyId}/managers/{userId}` và `/api/v1/faculties/transfer-manager`.
2. **Bổ sung phạm vi dữ liệu theo Khoa & phân công soạn đề cương:**
   - Thêm `courses.assignedLecturerIds` và API `PUT /api/v1/courses/{id}/syllabus-lecturers` để `ADMIN`, `DEAN`, `VICE_DEAN` cùng khoa chỉ định giảng viên biên soạn đề cương và khung bài đánh giá (`SYLLABUS_TEMPLATE`).
   - Thêm `students.facultyId` để `DEAN`/`VICE_DEAN` quản lý sinh viên theo Khoa, và `LECTURER` xem sinh viên thuộc các lớp phụ trách.
   - Thêm `audit_logs.facultyId` để `DEAN`/`VICE_DEAN` tra cứu nhật ký kiểm toán thuộc phạm vi Khoa.
3. **Tách độc lập Đề cương và ánh xạ `CLO – PI` liên khoa (Cách 1):**
   - Bỏ hẳn tham số `programVersionId` (và các cột PI) khỏi luồng import đề cương; re-import đề cương bảo toàn và tự remap `cloId` cho các `clo_pi_links` liên khoa hiện có (chặn xóa CLO đang có liên kết).
   - Mở luồng **import CSV/XLSX** (`import-template`, `import/preview`, `import`) trên `CloPiLinkController` theo `programVersionId` (tệp mẫu tự điền sẵn toàn bộ `cloCode` của `syllabusId`), phân quyền cho `ADMIN` và `DEAN`/`VICE_DEAN` sở hữu `programVersionId`. Không mở API CRUD gán tay từng liên kết.

## 3. Hệ quả

- Cần cập nhật đồng bộ `doc/database_import.js`, `ScopeAuthorizationService`, các controller/service và bộ kiểm thử liên quan.
- Cần đồng bộ các đường dẫn `/managers`, vai trò `DEAN`/`VICE_DEAN`, API chỉ định giảng viên đề cương và luồng import `clo-pi-links` sang repo `LMS-UI`.
