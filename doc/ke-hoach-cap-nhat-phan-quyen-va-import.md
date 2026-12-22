# Kế hoạch cập nhật phân quyền và cải tiến luồng Import (`LMS-API`)

Tài liệu này là kế hoạch kỹ thuật chuẩn bị triển khai 3 hạng mục thay đổi trên backend `LMS-API`:
1. **Phần A:** Cập nhật toàn bộ hệ thống phân quyền theo đúng bảng [doc/phan-quyen.md](phan-quyen.md).
2. **Phần B:** Cải tiến Import phiên bản CTĐT — `.xlsx` 2 sheet (`PLOs` / `PIs`, hỗ trợ fallback 1 sheet) + `.csv` kiểu Phương án A (kế thừa PLO ở dòng sau, báo lỗi nếu lệch).
3. **Phần C:** Tách Đề cương & liên kết `CLO – PI` liên khoa (Cách 1) — **bỏ hẳn `programVersionId`** (và các cột PI) khi import đề cương + mở luồng **import CSV/XLSX** `clo-pi-links` theo `programVersionId` cho quản lý khoa sở hữu CTĐT (không gán tay).

---

## 1. Mục tiêu, quy ước vai trò và đính chính OCR

### 1.1. Quy ước vai trò mới theo `doc/phan-quyen.md`
Thay thế 4 vai trò hiện hành (`ADMIN`, `PROGRAM_MANAGER`, `LECTURER`, `QA`) trong `Role.java` và `doc/database_import.js` bằng 4 vai trò mới:

| Vai trò mới | Tên nghiệp vụ | Phạm vi quyền |
|---|---|---|
| `ADMIN` | Quản trị viên hệ thống | Toàn quyền (`READ` và `WRITE`) trên toàn hệ thống theo ma trận `doc/phan-quyen.md`. |
| `DEAN` | Trưởng khoa | Quản lý học thuật, CTĐT, học phần, đề cương, sinh viên, lớp học phần và xem báo cáo/kiểm toán trong phạm vi **Khoa** (`facultyId`) được phân công. |
| `VICE_DEAN` | Phó trưởng khoa | Có **cùng ma trận quyền và phạm vi Khoa (`facultyId`)** như `DEAN` theo `doc/phan-quyen.md`. |
| `LECTURER` | Giảng viên | Quyền thực thi theo **lớp học phần được phân công** (`course_sections.lecturerIds`) hoặc **học phần được phân công soạn đề cương**, kèm giới hạn xem sinh viên/báo cáo `SECTION_CLO`/phân tích trong phạm vi lớp phụ trách. |

> **Lưu ý:** Bỏ hoàn toàn `PROGRAM_MANAGER` và `QA`. Trên `Role` nên bổ sung helper `isFacultyManager()` trả về `true` cho `DEAN` và `VICE_DEAN` để gom chung logic kiểm tra quản lý cấp Khoa, tránh lặp điều kiện.

### 1.2. Đính chính lỗi OCR trong `doc/phan-quyen.md`
Khi cài đặt mã nguồn và enum phải dùng tên chuẩn (không dùng các ký tự bị nhận dạng nhầm trong bảng gốc):

| Ký tự OCR trong `doc/phan-quyen.md` | Tên chuẩn dùng trong mã nguồn |
|---|---|
| `LECTUXEX` | `LECTURER` |
| `AXCHIVED` | `ARCHIVED` |
| `CONFIXMED` | `CONFIRMED` |
| `CĐX` | `CĐR` (Chuẩn đầu ra) |
| `COUXSE_PI` | `COURSE_PI` |
| `PXOGXAM_PLO` | `PROGRAM_PLO` |

---

## 2. Đối chiếu khoảng cách (Gap Analysis) giữa `doc/phan-quyen.md` và mã nguồn hiện tại

| # | Nhóm chức năng | Yêu cầu trong `doc/phan-quyen.md` | Hiện trạng trong code | Điểm cần sửa |
|---|---|---|---|---|
| 1 | **Xác thực & Tài khoản** (`AuthController`, `SecurityConfig`) | Mọi vai trò (`ADMIN`, `DEAN`, `VICE_DEAN`, `LECTURER`) được đăng nhập, đăng xuất, xem/cập nhật hồ sơ và đổi mật khẩu. | Đã cho `isAuthenticated()`, dùng `MustChangePasswordFilter`. | Giữ nguyên; kiểm tra lại `GoogleIdTokenVerifier` / `AuthSessionService` không phụ thuộc vai trò cũ. |
| 2 | **Quản lý Người dùng** (`UserController`, `UserServiceImpl`) | Chỉ `ADMIN` xem/tạo/sửa/khóa và import người dùng (trừ sinh viên). | `@PreAuthorize("hasRole('ADMIN')")`. | Giữ nguyên quyền `ADMIN`; cập nhật validator vai trò và CSV mẫu (`DEAN` / `VICE_DEAN` thay `PROGRAM_MANAGER` / `QA`). |
| 3 | **Quản lý Khoa** (`FacultyController`, `FacultyServiceImpl`) | Xem khoa: cả 4 vai trò; Tạo/sửa/trạng thái/import khoa & phân công/gỡ/chuyển `DEAN`/`VICE_DEAN`: chỉ `ADMIN`; Xem danh sách `DEAN`/`VICE_DEAN` của khoa: `ADMIN` và `DEAN`/`VICE_DEAN` cùng khoa. | Đang dùng `PROGRAM_MANAGER` ở `@PreAuthorize` và service (`/program-managers`, `transfer-program-manager`). | Thay `PROGRAM_MANAGER` bằng `DEAN`/`VICE_DEAN`; đổi sang đường dẫn mới `/api/v1/faculties/{facultyId}/managers`, `/api/v1/faculties/{facultyId}/managers/{userId}`, `/api/v1/faculties/transfer-manager` (bỏ đường dẫn `/program-managers` cũ); kiểm tra lại rule gán `DEAN` & `VICE_DEAN` trong `FacultyServiceImpl`. |
| 4 | **CTĐT, Phiên bản, PLO & PI** (`ProgramController`, `ProgramVersionController`, `PloController`, `PiController`) | Xem: cả 4 vai trò. Tạo/sửa CTĐT, Import/xác nhận/khóa/đổi trạng thái Phiên bản CTĐT: `ADMIN` + `DEAN`/`VICE_DEAN` (theo khoa). | `ProgramController` & `ProgramVersionController` đang khóa cứng `hasRole('PROGRAM_MANAGER')` (thiếu `ADMIN`). `ScopeAuthorizationServiceImpl.checkProgramRole` trả `ADMIN -> READ only`! | Sửa `checkProgramRole`: `ADMIN` được cả `READ` & `WRITE`; mở `@PreAuthorize` cho `ADMIN`, `DEAN`, `VICE_DEAN`. |
| 5 | **Học phần & Khung CTĐT** (`CourseController`, `ProgramCourseController`) | Xem học phần & học phần trong CTĐT: cả 4 vai trò. Tạo/sửa/xóa/import học phần & import khung học phần vào CTĐT: `ADMIN` + `DEAN`/`VICE_DEAN` (theo khoa). | `ProgramCourseController` đang chỉ cho `PROGRAM_MANAGER`, chặn `ADMIN`. | Mở `ADMIN` + `DEAN`/`VICE_DEAN` (theo khoa). |
| 6 | **Đề cương, Chương & CLO–PI** (`SyllabusController`, `SyllabusChapterController`, `CloController`, `CloPiLinkController`) | Xem: cả 4 vai trò. **Import/cập nhật Đề cương & Chương**: `ADMIN` + `DEAN`/`VICE_DEAN` (theo khoa) + **`LECTURER` (được phân công)**. **Khóa/đổi trạng thái Đề cương**: `ADMIN` + `DEAN`/`VICE_DEAN` (theo khoa) — không cho `LECTURER`. **Thiết lập `CLO–PI` liên khoa**: `ADMIN` + `DEAN`/`VICE_DEAN` (CTĐT khoa mình). | `SyllabusController` & `SyllabusChapterController` hiện chỉ cho `ADMIN` hoặc `PROGRAM_MANAGER` (chặn `LECTURER`). `CloPiLinkController` mới chỉ có `GET`. | Bổ sung `Course.assignedLecturerIds` và API chỉ định giảng viên biên soạn đề cương (`ADMIN`/`DEAN`/`VICE_DEAN` cùng khoa); kiểm tra phân công `LECTURER` theo `Course.assignedLecturerIds`; tách quyền khóa/trạng thái khỏi `LECTURER`; bỏ `programVersionId` khi import đề cương; mở API **import CSV/XLSX** (`import-template`, `import/preview`, `import`) trên `CloPiLinkController` theo `programVersionId` (không tạo API CRUD gán tay). |
| 7 | **Quản lý Học kỳ** (`TermController`) | Xem: cả 4 vai trò. Tạo/sửa/xóa/đổi trạng thái: chỉ `ADMIN`. | Đã đúng (`isAuthenticated()` để đọc, `ADMIN` để ghi). | Không cần đổi logic, chỉ kiểm tra lại test. |
| 8 | **Quản lý Sinh viên** (`StudentController`, `StudentServiceImpl`) | Xem/lọc sinh viên: `ADMIN`, `DEAN`/`VICE_DEAN` (theo khoa), `LECTURER` (theo lớp phụ trách). Cập nhật trạng thái & Import sinh viên: `ADMIN`, `DEAN`/`VICE_DEAN` (theo khoa). | `StudentController` đang khóa cứng `@PreAuthorize("hasRole('ADMIN')")`; document `Student` chưa có `facultyId`. | Thêm `facultyId` vào `Student`; mở phân quyền đọc cho `DEAN`/`VICE_DEAN` (theo khoa) và `LECTURER` (lọc theo sinh viên đã ghi danh trong các lớp phụ trách); mở ghi cho `DEAN`/`VICE_DEAN` theo khoa. |
| 9 | **Lớp học phần & Bám sát CĐR** (`SectionController`, `SectionAlignmentController`) | Xem lớp & alignment: `ADMIN`, `DEAN`/`VICE_DEAN` (theo khoa), `LECTURER` (lớp phụ trách). Lấy DS giảng viên, tạo/sửa/đổi trạng thái/import lớp: `ADMIN`, `DEAN`/`VICE_DEAN` (theo khoa). | Hiện dùng `PROGRAM_MANAGER`; `SectionController.getSections` lọc theo quyền đọc section. | Đổi `PROGRAM_MANAGER` → `DEAN`/`VICE_DEAN`; bảo đảm `DEAN`/`VICE_DEAN` chỉ xem/quản lý lớp thuộc học phần của khoa mình (`course.facultyId == principal.facultyId`). |
| 10 | **Ghi danh Sinh viên** (`EnrollmentController`) | Xem ghi danh & cập nhật trạng thái/import ghi danh (đơn lẻ & hàng loạt): `ADMIN`, `DEAN`/`VICE_DEAN` (theo khoa), `LECTURER` (lớp phụ trách). | `ScopeAuthorizationServiceImpl.checkRoleForSection(..., WRITE)` đang trả `false` cho `PROGRAM_MANAGER`; bulk import chỉ kiểm tra role tổng quát. | Mở `checkRoleForSection(..., WRITE)` cho `DEAN`/`VICE_DEAN` cùng khoa của `course`; kiểm tra phạm vi từng lớp khi bulk import ghi danh. |
| 11 | **Bài đánh giá & Điểm** (`AssessmentController`) | **Template đề cương**: `ADMIN`, `DEAN`/`VICE_DEAN` (theo khoa), `LECTURER` (soạn đề cương). **Xem assessment, coverage, xem/xuất bảng điểm**: `ADMIN`, `DEAN`/`VICE_DEAN` (theo khoa), `LECTURER` (lớp phụ trách). **Tạo/sửa/xóa/import assessment lớp & sửa `items`**: `ADMIN`, `DEAN`/`VICE_DEAN` (theo khoa), `LECTURER` (lớp phụ trách). **Khóa/Mở khóa ma trận đề**: **chỉ `ADMIN` và `LECTURER` (lớp phụ trách)**. | Template chặn `ADMIN` (`hasAnyRole('LECTURER','PROGRAM_MANAGER')`). Assessment lớp & `items` chặn `ADMIN` và chặn `PM` ghi (`WRITE`). `lock`/`unlock` chỉ cho `LECTURER` (chặn `ADMIN`). | Sửa đúng từng nhóm `@PreAuthorize` và `ScopeAuthorizationServiceImpl`: `DEAN`/`VICE_DEAN` được thao tác template/assessment lớp/items thuộc khoa nhưng bị chặn `lock`/`unlock`; `ADMIN` có toàn quyền kể cả `lock`/`unlock`. |
| 12 | **Nhập điểm theo lô** (`ImportBatchController`) | **Xem DS lô & lỗi từng dòng**: `ADMIN`, `DEAN`/`VICE_DEAN` (theo khoa), `LECTURER` (lớp phụ trách). **Tạo lô, preview, validate, confirm, rollback**: **chỉ `ADMIN` và `LECTURER` (lớp phụ trách)**. | Hiện preview/tạo/validate/confirm/rollback đều `hasRole('LECTURER')` (chặn `ADMIN`). | Mở `ADMIN` + `LECTURER` (lớp phụ trách) cho thao tác ghi lô; `DEAN`/`VICE_DEAN` chỉ được `READ` danh sách lô và lỗi theo khoa. |
| 13 | **Tính toán CĐR 4 cấp độ** (`CalculationController`, `CalculationServiceImpl`) | Kích hoạt & xem kết quả chi tiết sinh viên / tổng hợp: `ADMIN`, `DEAN`/`VICE_DEAN` (theo khoa), `LECTURER` (theo lớp phụ trách). | Đang có `QA`, dùng `PROGRAM_MANAGER`. | Bỏ `QA`, thay `PROGRAM_MANAGER` bằng `DEAN`/`VICE_DEAN` (cùng khoa với `programVersionId` / `sectionIds` / `courseIds`). |
| 14 | **Truy vết ngược (Trace)** (`TraceController`, `TraceServiceImpl`) | Truy vết `student-results` & `scores`: `ADMIN`, `DEAN`/`VICE_DEAN` (theo khoa), `LECTURER` (theo lớp phụ trách). | `TraceServiceImpl` đang cho `QA` xem toàn hệ thống, `PROGRAM_MANAGER` theo phạm vi. | Bỏ `QA`, thay `PROGRAM_MANAGER` bằng `DEAN`/`VICE_DEAN`. |
| 15 | **Báo cáo & Phân tích 7 chiều** (`ReportController`, `ReportServiceImpl`, `AnalyticsController`, `AnalyticsServiceImpl`) | Sinh, xem & xuất báo cáo CĐR: `ADMIN`, `DEAN`/`VICE_DEAN` (theo khoa), `LECTURER` (chỉ `SECTION_CLO` lớp phụ trách). Phân tích 7 chiều: `ADMIN`, `DEAN`/`VICE_DEAN` (theo khoa), `LECTURER` (phạm vi lớp). | Đang có `QA`, dùng `PROGRAM_MANAGER`. | Bỏ `QA`, thay `PROGRAM_MANAGER` bằng `DEAN`/`VICE_DEAN`; giữ chặt ràng buộc phạm vi khoa và phạm vi lớp của `LECTURER`. |
| 16 | **Nhật ký kiểm toán** (`AuditLogController`, `AuditLogQueryServiceImpl`, `AuditServiceImpl`) | Tra cứu Audit Logs: `ADMIN` + **`DEAN`/`VICE_DEAN` (theo khoa)**. | `AuditLogController` đang khóa `@PreAuthorize("hasRole('ADMIN')")`; `AuditLog` chưa lưu `facultyId`. | Thêm `facultyId` vào `AuditLog`; `DEAN`/`VICE_DEAN` tự động lọc theo `principal.facultyId` (không cho ghi đè lọc khoa khác). |

---

## 3. Thay đổi CSDL, Schema Validator & Migration (`doc/database_import.js`)

1. **Collection `users` (`User.java`, `doc/database_import.js`)**
   - Cập nhật `$jsonSchema`: `roles: arr(en('ADMIN', 'DEAN', 'VICE_DEAN', 'LECTURER'))`.
   - Script migration dữ liệu cũ (chạy trước khi bật validator mới):
     - Chuyển toàn bộ tài khoản mang vai trò `PROGRAM_MANAGER` sang `DEAN`.
     - **Xóa hẳn** các tài khoản mang vai trò `QA` khỏi collection `users` (và thu hồi phiên trước khi áp validator mới).

2. **Collection `students` (`Student.java`, `doc/database_import.js`)**
   - Thêm trường `facultyId` (`OID_N`, trỏ `faculties._id`) và index `{ facultyId: 1 }` để phân quyền theo khoa cho `DEAN`/`VICE_DEAN` mà không phải suy gián tiếp qua `programVersionId` (vốn đang optional).
   - Cập nhật import sinh viên (`StudentServiceImpl`):
     - File mẫu bổ sung cột `facultyCode` (tùy chọn với `ADMIN`, hoặc mặc định lấy theo `principal.facultyId` khi người gọi là `DEAN`/`VICE_DEAN`).
     - `DEAN`/`VICE_DEAN` chỉ được xem, import và cập nhật trạng thái sinh viên thuộc đúng `principal.facultyId` (nếu dòng CSV/request chứa `facultyCode` khác khoa hoặc ID sinh viên ngoài khoa → báo lỗi/403).

3. **Collection `audit_logs` (`AuditLog.java`, `doc/database_import.js`)**
   - Thêm trường `facultyId` (`OID_N`) và compound index `{ facultyId: 1, at: -1 }` để hỗ trợ `DEAN`/`VICE_DEAN` tra cứu log theo khoa mà vẫn phân trang chính xác (`PageResponse`).
   - Trong `AuditServiceImpl`: tự động gán `facultyId` từ ngữ cảnh thực thể (`Course`, `Program`, `CourseSection`, `Syllabus`, `Student`, `User`...) hoặc từ `UserPrincipal.getFacultyId()` của người thực hiện nếu thực thể gắn trực tiếp với khoa.

4. **Cơ chế xác định `LECTURER (Được phân công / Soạn đề cương)` cho `Course` / `Syllabus` (`[ĐÃ CHỐT]`)**
   - Trong `Course.java` hiện chưa có danh sách giảng viên được phân công biên soạn đề cương (chỉ có `CourseSection.lecturerIds` cho giảng viên dạy lớp).
   - **Thiết kế đã chốt:** thêm trường `assignedLecturerIds: List<String>` (`arr(OID)`, mặc định `[]`) và index `{ assignedLecturerIds: 1 }` vào `Course.java` và `doc/database_import.js` để `ADMIN`, `DEAN` hoặc `VICE_DEAN` cùng khoa học phần chỉ định trực tiếp danh sách giảng viên biên soạn đề cương và khung bài đánh giá (`SYLLABUS_TEMPLATE`) cho học phần đó (không suy rộng từ `course_sections.lecturerIds`).

---

## 4. Kế hoạch chi tiết Phần A — Sửa phân quyền theo `doc/phan-quyen.md`

### A1. Lõi vai trò, người dùng và khoa
- **`Role.java`:** Đổi enum thành `ADMIN`, `DEAN`, `VICE_DEAN`, `LECTURER`; thêm `public boolean isFacultyManager() { return this == DEAN || this == VICE_DEAN; }`.
- **`User.java`, `UserPrincipal.java`, `UserResponse.java`, `UserServiceImpl.java`:**
  - Cập nhật kiểm tra bắt buộc `facultyId` cho `DEAN` và `VICE_DEAN` (tương tự `PROGRAM_MANAGER` trước đây).
  - Cập nhật template CSV mẫu người dùng trong `UserServiceImpl`.
- **`FacultyController.java` & `FacultyServiceImpl.java`:**
  - Đổi hoàn toàn sang các đường dẫn mới (bỏ hẳn đường dẫn `/program-managers` cũ; lưu ý đồng bộ sang `LMS-UI`):
    - `GET /api/v1/faculties/{facultyId}/managers`
    - `POST /api/v1/faculties/{facultyId}/managers`
    - `DELETE /api/v1/faculties/{facultyId}/managers/{userId}`
    - `POST /api/v1/faculties/transfer-manager`
  - Cho phép `ADMIN`, `DEAN`, `VICE_DEAN` (cùng khoa) gọi API xem danh sách nhân sự quản lý của khoa.
  - Chỉ `ADMIN` được phân công, gỡ phân công và điều chuyển `DEAN`/`VICE_DEAN` giữa các khoa.
  - Sửa logic kiểm tra vai trò từ `Role.PROGRAM_MANAGER` sang `role.isFacultyManager()` (cho phép gán `DEAN` hoặc `VICE_DEAN`).
- **`CourseController.java` & `CourseServiceImpl.java`:**
  - Bổ sung API chỉ định danh sách giảng viên biên soạn đề cương cho học phần: `PUT /api/v1/courses/{id}/syllabus-lecturers` (nhận `{ lecturerIds: [...] }`).
  - Phân quyền: `hasRole('ADMIN') or (hasAnyRole('DEAN', 'VICE_DEAN') and @scopeAuthorizationService.canManageCourse(authentication.principal, #id))`.
  - Kiểm tra mọi ID trong `lecturerIds` đều tồn tại, đang `ACTIVE` và có vai trò `LECTURER`; lưu vào `Course.assignedLecturerIds`, ghi `AuditLog`, và trả `assignedLecturerIds` trong `CourseResponse`.
- **`DemoDataSeeder.java`:** Cập nhật dữ liệu thử nghiệm thay `PROGRAM_MANAGER` / `QA` bằng `DEAN`, `VICE_DEAN`, `LECTURER` (và `ADMIN`).

### A2. Dịch vụ phân quyền phạm vi (`ScopeAuthorizationService` & `ScopeAuthorizationServiceImpl`)
Cập nhật các phương thức hiện có và bổ sung các phương thức còn thiếu theo bảng `doc/phan-quyen.md`:

- **Sửa lại cho đúng ma trận:**
  - `checkProgramRole`: `ADMIN` có cả `READ` & `WRITE`; `DEAN`/`VICE_DEAN` có `READ` & `WRITE` nếu `program.facultyId == principal.facultyId`; `LECTURER` chỉ `READ` (nhưng học thuật GET đã công khai).
  - `checkCourseRole`: `ADMIN` toàn quyền; `DEAN`/`VICE_DEAN` có quyền trên `course.facultyId == principal.facultyId`; `LECTURER` có `READ` nếu dạy lớp của môn đó, `WRITE` chỉ qua method chuyên biệt sửa đề cương/khung đề cương (xem dưới).
  - `checkRoleForSection(..., WRITE)`: mở cho `DEAN`/`VICE_DEAN` khi `course.facultyId == principal.facultyId` (phục vụ ghi danh, quản lý assessment lớp, không áp dụng cho `lock/unlock` và `import-batches`).
  - `canManageSection` / `canManageCourseSections`: `ADMIN` hoặc `DEAN`/`VICE_DEAN` cùng khoa của học phần.
  - `canAccessCalculationRun` / `canAccessReport`: bỏ `QA`; thay `PROGRAM_MANAGER` bằng `DEAN`/`VICE_DEAN` (kiểm tra đúng khoa của `programVersionId` / `sectionIds` / `courseIds`).
- **Bổ sung mới (tách bạch quyền tế nhị theo `doc/phan-quyen.md`):**
  - `canEditCourseSyllabus(UserPrincipal principal, String courseId)` và `canEditSyllabus(UserPrincipal principal, String syllabusId)`: cho phép `ADMIN`, `DEAN`/`VICE_DEAN` (cùng khoa học phần), và `LECTURER` nằm trong `course.assignedLecturerIds` của học phần đó (không suy từ `course_sections.lecturerIds`; dùng cho Import/cập nhật Đề cương, Chương, và quản lý `SYLLABUS_TEMPLATE` assessments).
  - `canManageSyllabusStatus(UserPrincipal principal, String syllabusId)`: chỉ `ADMIN` và `DEAN`/`VICE_DEAN` (cùng khoa học phần) — dùng cho `lock` và `status` (`CONFIRMED`/`ARCHIVED`), **chặn `LECTURER`**.
  - `canLockAssessment(UserPrincipal principal, String assessmentId)`: chỉ `ADMIN` và `LECTURER` phụ trách lớp của assessment đó — **chặn `DEAN`/`VICE_DEAN`**.
  - `canManageImportBatch(UserPrincipal principal, String sectionId)` / `canManageBatchById(UserPrincipal principal, String batchId)`: chỉ `ADMIN` và `LECTURER` phụ trách lớp đó — **chặn `DEAN`/`VICE_DEAN`**.
  - `canAccessStudent(UserPrincipal principal, String studentId)` / `canManageStudent(UserPrincipal principal, String studentId)`: `ADMIN` toàn quyền; `DEAN`/`VICE_DEAN` cùng `student.facultyId`; `LECTURER` chỉ `READ` nếu sinh viên đang có `Enrollment` trong ít nhất 1 lớp giảng viên phụ trách.

### A3. Cập nhật Controller & Service theo 16 nhóm
- Thay toàn bộ `@PreAuthorize` chứa `PROGRAM_MANAGER` / `QA` ở `AnalyticsController`, `AssessmentController`, `CalculationController`, `CourseController`, `EnrollmentController`, `FacultyController`, `ProgramController`, `ProgramCourseController`, `ProgramVersionController`, `ReportController`, `SectionController`, `SyllabusChapterController`, `SyllabusController` bằng biểu thức mới khớp bảng mục 2.
- Cập nhật logic kiểm tra vai trò trong `AnalyticsServiceImpl`, `CalculationServiceImpl`, `ReportServiceImpl`, `TraceServiceImpl`, `StudentServiceImpl`, `AuditLogQueryServiceImpl` (lọc theo khoa hoặc theo lớp phụ trách khi trả danh sách).

---

## 5. Kế hoạch chi tiết Phần B — Import phiên bản CTĐT (`.xlsx` 2 sheet + `.csv` Phương án A)

### 5.1. Quy ước định dạng dữ liệu

1. **Tệp Excel `.xlsx` (Phương án B — 2 sheet):**
   - Sheet `PLOs`: `ploCode`, `ploName`, `ploPassThreshold`, `ploCapabilityLevel`, `ploCategory`
   - Sheet `PIs`: `ploCode`, `piCode`, `piName`, `piWeight`, `piPassThreshold`, `piCapabilityLevel`, `courseCodes`
   - Nút tải mẫu `GET /api/v1/program-versions/import-template?format=xlsx` sinh workbook gồm đúng 2 sheet mẫu trên.

2. **Tệp `.csv` (Phương án A — 1 bảng không cần lặp thông tin PLO):**
   - Giữ 11 cột như hiện tại: `ploCode, ploName, ploPassThreshold, ploCapabilityLevel, ploCategory, piCode, piName, piWeight, piPassThreshold, piCapabilityLevel, courseCodes`.
   - Dòng đầu tiên của một `ploCode` cung cấp thông tin PLO (`ploPassThreshold` bắt buộc).
   - Các dòng PI tiếp theo của cùng `ploCode` **được phép để trống** các cột `ploName`, `ploPassThreshold`, `ploCapabilityLevel`, `ploCategory` (tự kế thừa từ dòng đầu).
   - **Kiểm tra nhất quán:** nếu dòng PI sau có điền giá trị ở bất kỳ cột PLO nào mà **khác** với giá trị đã khai báo ở dòng đầu của `ploCode` đó → ném `BusinessRuleViolationException` kèm số dòng và tên cột bị lệch.

3. **Tương thích ngược cho `.xlsx` 1 sheet:**
   - Khi upload `.xlsx` ở `POST /api/v1/program-versions/import` (và `/import/preview`):
     - Nếu workbook có đủ 2 sheet tên `PLOs` và `PIs` (không phân biệt hoa thường) → đọc theo **luồng 2 sheet**: parse sheet `PLOs` trước (bắt buộc không trùng `ploCode`, đủ `ploPassThreshold`), rồi parse sheet `PIs` (kiểm tra `ploCode` phải tồn tại trong sheet `PLOs`, không trùng `piCode`), kiểm tra tổng `piWeight == 1.0` cho từng PLO. Thông báo lỗi ghi rõ tên sheet và số dòng (ví dụ: `"Sheet 'PIs', dòng 4: không tìm thấy ploCode 'PLO9' trong sheet 'PLOs'"`).
     - Nếu workbook **chỉ có 1 sheet** → chuyển sheet 1 sang CSV và đi qua **luồng Phương án A** để không làm hỏng tệp mẫu cũ.
     - Nếu workbook có nhiều sheet nhưng thiếu `PLOs` hoặc `PIs` → báo lỗi `400/422` nêu rõ cần đúng 2 sheet `PLOs` và `PIs` (hoặc 1 sheet theo cấu trúc CSV).

### 5.2. Tệp cần sửa
- `XlsxCsvConverter.java`: bổ sung:
  - `toCsvBySheetName(byte[] xlsx, String sheetName)` (và `getSheetNames(byte[] xlsx)`), giữ nguyên toàn bộ quy tắc chuẩn hóa ô/dòng/giới hạn 20.000 dòng & 200 cột của ADR 0015.
  - `fromMultiSheetCsv(Map<String, byte[]> sheets)`: tạo workbook `.xlsx` nhiều sheet (in đậm header, ô dạng `STRING`, tự căn độ rộng cột).
- `ProgramImportService.java` & `ProgramImportServiceImpl.java`:
  - Thêm `generateTemplateXlsx()` (hoặc `AssessmentScoreTemplate` hỗ trợ `format`) để `ProgramVersionController.getImportTemplateCsv` trả file 2 sheet khi `format=xlsx` và file CSV Phương án A khi `format=csv`.
  - Tách logic parse 2 sheet (`parseTwoSheetProgramWorkbook`) và parse 1 bảng phẳng kiểu Phương án A (`parseProgramRows` cập nhật quy tắc kế thừa/báo lệch), dùng chung bước `validatePloWeightSums`, lưu `ProgramVersion`, `Plo`, `Pi`, `ProgramCourse` trong cùng `@Transactional`.
- `doc/adr/0015-nhap-tep-excel-xlsx.md`: bổ sung ghi chú ngoại lệ 2 sheet cho riêng luồng Import Phiên bản CTĐT.

---

## 6. Kế hoạch chi tiết Phần C — Đề cương & Liên kết `CLO – PI` liên khoa (Cách 1)

### 6.1. Bỏ hẳn `programVersionId` khi import Đề cương
- **`SyllabusController.java`:**
  - Ở `POST /api/v1/courses/{courseId}/syllabi/import/preview` và `/import`: **bỏ hẳn `@RequestParam("programVersionId")`** khỏi chữ ký endpoint.
  - `@PreAuthorize`: `hasRole('ADMIN') or @scopeAuthorizationService.canEditCourseSyllabus(authentication.principal, #courseId)` (cho phép `DEAN`/`VICE_DEAN` cùng khoa học phần và `LECTURER` được phân công).
- **`SyllabusImportServiceImpl.java`:**
  - Rút gọn tệp mẫu CSV/XLSX đề cương (`generateTemplateCsv`) chỉ còn **4 cột CLO**: `cloCode, cloDescription, bloomLevel, defaultPassThreshold` (bỏ `piCode` và `linkWeight`).
  - Luồng import chỉ đọc thông tin CLO để tạo/cập nhật `Syllabus` và danh sách `Clo`, **không tạo và không xóa `clo_pi_links`**.
  - **Bảo vệ liên kết liên khoa khi re-import cùng `version` đề cương:**
    - Bỏ lệnh `cloPiLinkRepository.deleteBySyllabusId(syl.getId())` (hiện đang làm mất sạch liên kết `CLO–PI` của các CTĐT/khoa khác).
    - Chụp map `oldCloId -> cloCode` trước khi cập nhật `clos` (tận dụng `captureExistingCloCodeMap`), sau đó **remap `cloId` theo `cloCode`** cho toàn bộ `clo_pi_links` hiện có gắn vào `syllabusId` này của mọi CTĐT (tương tự `remapChapterClosAfterReimport`).
    - Nếu một CLO cũ bị gỡ khỏi bản re-import mà đang có `clo_pi_links` từ CTĐT khác → chặn hoặc cảnh báo rõ ràng (ưu tiên chặn nếu CLO đã có liên kết liên khoa hoặc đã phát sinh kết quả đo lường).

### 6.2. Gán `clo-pi-links` qua luồng Import CSV/XLSX (không gán tay)
- **`CloPiLinkController.java` & `CloPiLinkService` / `CloPiLinkServiceImpl`:**
  - `GET /api/v1/syllabi/{syllabusId}/clo-pi-links`: thêm `@RequestParam(value = "programVersionId", required = false)` để lọc liên kết theo đúng CTĐT khi cần.
  - `GET /api/v1/syllabi/{syllabusId}/clo-pi-links/import-template?programVersionId={id}&format=csv|xlsx`: tải mẫu đã điền các `cloCode`; người dùng điền `piCode`, `linkWeight` và thêm dòng nếu CLO nối nhiều PI. Excel có sheet `PI tham khao - khong sua` được khóa chống sửa nhầm; CSV có cột `PI_hop_le_tham_khao`. Danh sách lấy từ học phần của đề cương và PI đã khai báo trong phiên bản CTĐT (ADR 0026), không dùng dữ liệu trong cột tham khảo để kiểm tra import.
  - `POST /api/v1/syllabi/{syllabusId}/clo-pi-links/import/preview?programVersionId=...`: kiểm tra hợp lệ và xem trước kết quả ánh xạ mà chưa ghi xuống CSDL.
  - `POST /api/v1/syllabi/{syllabusId}/clo-pi-links/import?programVersionId=...`: nhập hàng loạt ánh xạ `CLO – PI` cho riêng cặp `(syllabusId, programVersionId)`, chỉ thay thế các `clo_pi_links` thuộc đúng `programVersionId` đó (không ảnh hưởng CTĐT/khoa khác).
- **Phân quyền & kiểm tra nghiệp vụ:**
  - `@PreAuthorize` cho luồng import/preview: `hasRole('ADMIN') or (hasAnyRole('DEAN', 'VICE_DEAN') and @scopeAuthorizationService.canAccessProgramVersion(authentication.principal, #programVersionId, T(com.hcmute.lms.lmsapi.enums.AccessType).WRITE))`.
  - Kiểm tra: `syllabus.status != ARCHIVED`; học phần `syllabus.courseId` đã nằm trong `program_courses` của `programVersionId` (TD-28); mọi `cloCode` tồn tại trong `syllabus`; mọi `piCode` tồn tại trong `programVersionId`; không trùng cặp `(cloCode, piCode)` trong tệp; `linkWeight` thuộc `(0, 1]`; lưu trong `@Transactional` và ghi `AuditLog`.
  - **Không mở API CRUD gán tay** (`POST`/`PUT`/`DELETE` từng liên kết) trên `CloPiLinkController` (dọn hoặc không expose `createLink` ra controller).

---

## 7. Lộ trình triển khai & Kế hoạch kiểm thử

### 7.1. Thứ tự triển khai theo đợt
1. **Đợt 1 — Lõi vai trò, Schema CSDL & Migration:**
   - Đổi `Role` (`ADMIN`, `DEAN`, `VICE_DEAN`, `LECTURER`), cập nhật `User`, `Student` (`facultyId`), `AuditLog` (`facultyId`), `Course` (`assignedLecturerIds` + API `PUT /api/v1/courses/{id}/syllabus-lecturers`), `doc/database_import.js`, `UserServiceImpl`, `FacultyController`/`ServiceImpl` (đổi đường dẫn `/managers`), `DemoDataSeeder`, script migration DB (`PROGRAM_MANAGER -> DEAN`, xóa hẳn tài khoản `QA`), và ban hành **ADR 0017**.
2. **Đợt 2 — Đồng bộ phân quyền 16 nhóm chức năng:**
   - Cập nhật `ScopeAuthorizationServiceImpl` và toàn bộ Controller/Service mục 2–16; cập nhật toàn bộ 31 file test hiện có đang dùng `PROGRAM_MANAGER` / `QA` và bổ sung test cho `DEAN`, `VICE_DEAN`, `LECTURER`, `ADMIN`.
3. **Đợt 3 — Import phiên bản CTĐT (`.xlsx` 2 sheet + `.csv` Phương án A):**
   - Cập nhật `XlsxCsvConverter`, `ProgramImportServiceImpl`, `ProgramVersionController`, cập nhật ADR 0015, bổ sung unit + integration test cho 2 sheet, fallback 1 sheet, và CSV kế thừa/báo lệch.
4. **Đợt 4 — Đề cương độc lập & `CLO – PI` liên khoa (Cách 1):**
   - Cập nhật `SyllabusController`, `SyllabusImportServiceImpl` (bỏ `programVersionId`, bỏ cột PI ở mẫu đề cương, remap `cloId` khi re-import), `CloPiLinkController`, `CloPiLinkServiceImpl` (luồng import CSV/XLSX `clo-pi-links`), bổ sung test kịch bản liên khoa (Khoa A tạo môn + đề cương; Khoa B đưa môn vào `program_courses` và import `CLO → PI` sang CTĐT Khoa B; kiểm tra Khoa B bị chặn sửa đề cương Khoa A và Khoa A không làm mất link của Khoa B khi re-import).
5. **Đợt 5 — Đồng bộ tài liệu & danh sách đầu mục `LMS-UI`:**
   - Cập nhật `doc/GiaiThich_CoSoDuLieu.md`, sơ đồ phân quyền liên quan, và rà soát các thay đổi API cần đồng bộ sang repo `LMS-UI` (role `DEAN`/`VICE_DEAN`, đường dẫn `/managers` trên `FacultyController`, API chỉ định giảng viên biên soạn đề cương, bỏ `programVersionId` ở import đề cương, import `clo-pi-links`).

### 7.2. Kiểm chứng bắt buộc mỗi đợt
- Build, format, static analysis và unit test:
  `.\mvnw.cmd -B -ntp test-compile spotless:check spotbugs:check pmd:cpd-check test`
- Integration test (trên MongoDB replica set `rs0` + `doc/database_import.js` đã cập nhật schema):
  `.\mvnw.cmd -B -ntp verify` (hoặc chạy đầy đủ `*IntegrationTest`).
- Với mọi thay đổi phân quyền: bắt buộc có cả **ca dương** (`200/201`) và **ca âm** (`403 Forbidden`, `422 BusinessRuleViolationException`) cho đủ 4 vai trò `ADMIN`, `DEAN`, `VICE_DEAN`, `LECTURER`.

---

## 8. Tổng hợp các quyết định đã chốt

1. **`[ĐÃ CHỐT]` Cách phân công `LECTURER` soạn đề cương (Mục 6 & Mục 11 trong `doc/phan-quyen.md`):**
   - Thêm trường `Course.assignedLecturerIds` và API `PUT /api/v1/courses/{id}/syllabus-lecturers` để **`ADMIN`** hoặc **`DEAN`/`VICE_DEAN` cùng khoa** chỉ định giảng viên biên soạn đề cương và khung bài đánh giá (`SYLLABUS_TEMPLATE`) cho học phần (tách bạch với `CourseSection.lecturerIds`).
2. **`[ĐÃ CHỐT]` Đường dẫn API nhân sự khoa trên `FacultyController`:**
   - Thay hoàn toàn sang các đường dẫn mới: `/api/v1/faculties/{facultyId}/managers`, `/api/v1/faculties/{facultyId}/managers/{userId}`, `/api/v1/faculties/transfer-manager` (bỏ đường dẫn `/program-managers` cũ; đồng bộ tương ứng ở `LMS-UI`).
3. **`[ĐÃ CHỐT]` Chuyển đổi dữ liệu tài khoản cũ trong DB hiện tại:**
   - Chuyển toàn bộ tài khoản có role `PROGRAM_MANAGER` sang **`DEAN`**; **xóa hẳn** các tài khoản có role `QA` khỏi DB trước khi áp validator schema mới.
4. **`[ĐÃ CHỐT]` Hình thức API cho Phần C (Đề cương & `CloPiLinkController`):**
   - Bỏ hẳn `programVersionId` khi import đề cương; gán `clo-pi-links` hoàn toàn qua luồng **Import CSV/XLSX** (`import-template`, `import/preview`, `import`) theo `programVersionId`, không mở API gán tay từng liên kết.
5. **`[ĐÃ CHỐT]` Thay đổi thiết kế theo Quy tắc 9 (`CLAUDE.md`):**
   - Lập **ADR 0017** ghi nhận việc đổi 4 vai trò từ `ADMIN / PROGRAM_MANAGER / LECTURER / QA` (ADR 0014) sang `ADMIN / DEAN / VICE_DEAN / LECTURER` theo `doc/phan-quyen.md`.
