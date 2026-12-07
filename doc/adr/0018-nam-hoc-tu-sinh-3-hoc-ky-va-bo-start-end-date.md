# ADR 0018 — Tạo năm học tự sinh 3 học kỳ, bỏ `startDate`/`endDate` và giữ `terms` phẳng

- **Trạng thái:** ĐÃ CHỐT theo quyết định của sinh viên trong phiên làm việc ngày 2026-12-07.
- **Ngày:** 2026-12-07
- **Liên quan:** `doc/GiaiThich_CoSoDuLieu.md` (§3.13), `doc/database_import.js`, US-18, US-19, US-10, US-27.

## 1. Bối cảnh

1. Người dùng mong muốn quy trình tạo dữ liệu học kỳ gọn nhẹ hơn: chỉ cần nhập **năm học** (`YYYY-YYYY`, ví dụ `2025-2026`) thì hệ thống tự sinh đủ 3 học kỳ (`HK1`, `HK2`, `HK3`), không cần nhập thủ công `startDate` và `endDate`, đồng thời các màn hình lọc và chọn học kỳ (lớp học phần, đề cương, báo cáo/phân tích) hiển thị theo phân cấp `Năm học -> Học kỳ`.
2. Trước đây đã cân nhắc phương án nhúng mảng `terms[]` vào trong một collection `academic_years`, tuy nhiên `termId` (`ObjectId`) đang được tham chiếu trực tiếp ở 6 collection (`course_sections`, `syllabi`, `calculation_runs`, `student_results`, `aggregate_results`, `improvement_actions`) và mỗi học kỳ có vòng đời trạng thái (`OPEN`, `SCORE_LOCKED`, `CLOSED`) cùng audit log độc lập.
3. Trong mã nguồn cũ, `startDate` và `endDate` được dùng để sắp xếp danh sách/cột học kỳ (`findAllByOrderByStartDateDesc`), kiểm tra `effectiveFromTermId <= effectiveToTermId` trên đề cương và xác định học kỳ mới hơn khi sinh viên học lại ở động cơ tính PI/PLO (`ProgramOutcomeCalculationEngine`).

## 2. Quyết định

1. **Giữ `terms` là collection phẳng (25 collections):** Không nhúng mảng `terms[]` vào collection năm học; giữ nguyên tham chiếu `termId` từ các collection khác và bổ sung `GET /api/v1/terms/grouped` để trả về JSON phân cấp theo `academicYear` cho giao diện.
2. **Bỏ hẳn `startDate` và `endDate`, thay bằng `semester` và `sortOrder`:**
   - Thêm `semester` (`1 | 2 | 3`) và `sortOrder` (`startYear * 10 + semester`, ví dụ `20251`, `20252`, `20253`) vào `Term` và schema validator MongoDB.
   - Bổ sung partial unique index `{ academicYear: 1, semester: 1 }` (với `academicYear` kiểu string và `semester >= 1`) và index `{ sortOrder: -1 }`.
   - Gom mọi phép so sánh thứ tự học kỳ vào `TermOrderingUtils.compare(...)` (ưu tiên `sortOrder`, fallback `academicYear -> semester -> code -> id`) để thay thế hoàn toàn việc so sánh `startDate`/`endDate` tại `SyllabusServiceImpl`, `ProgramOutcomeCalculationEngine`, `ProgramAnalyticsMatrixBuilder` và `TermServiceImpl`.
3. **Chỉ tạo học kỳ theo Năm học:**
   - Thay `POST /api/v1/terms` và `PUT /api/v1/terms/{id}` (cùng `TermRequest`, `TermUpdateRequest`) bằng `POST /api/v1/terms/academic-years` (nhận `academicYear` hợp lệ `YYYY-(YYYY+1)`, tự sinh đồng thời `YYYY-(YYYY+1)-HK1`, `HK2`, `HK3` trong transaction).
   - Bổ sung `DELETE /api/v1/terms/academic-years/{academicYear}` (chặn xóa nếu bất kỳ học kỳ nào còn đề cương hoặc lớp học phần tham chiếu), giữ nguyên `PUT /api/v1/terms/{id}/status` và `DELETE /api/v1/terms/{id}`.
   - Bổ sung tham số lọc `academicYear` cho `GET /api/v1/terms` và `GET /api/v1/sections`.

## 3. Hệ quả

- Đã xóa sạch dữ liệu `terms` cũ trên MongoDB cục bộ và áp dụng lại `doc/database_import.js` để cập nhật validator + index mới (không ảnh hưởng dữ liệu các collection khác).
- Các chức năng phụ thuộc (`CourseSection`, `Syllabus`, `ScoreModificationGuard`, `Calculation`, `Analytics`, `Import`) giữ nguyên khóa tham chiếu `termId`, không cần viết truy vấn lồng mảng.
- Frontend (`LMS-UI`) cần chuyển form tạo học kỳ sang nhập `academicYear` qua `POST /api/v1/terms/academic-years`, dùng `GET /api/v1/terms/grouped` cho dropdown phân cấp và bỏ hiển thị `startDate`/`endDate`.
