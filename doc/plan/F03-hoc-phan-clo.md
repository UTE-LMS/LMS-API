# F03 — Học phần, đề cương, CLO và liên kết CLO–PI

Story: **US-09** học phần + vị trí trong CTĐT (C), **US-10** đề cương theo phiên bản (C), **US-11** CLO thuộc một đề cương (C),
**US-12** liên kết CLO–PI và xác nhận (C). Giai đoạn P2. Chủ trì đề xuất: IBS (IT hỗ trợ). Package: `course`.
Phụ thuộc: `00`, `F01`, `F02` (cần `program_versions`, `pis`), `F05a` (`terms`).

> **Cập nhật 2026-12-26 (trạng thái đề cương và khóa CLO):** `SyllabusStatus` chỉ còn `CONFIRMED | ARCHIVED` (ADR 0022, Bối cảnh); đề cương được tạo
> bằng import và ở ngay `CONFIRMED`. CLO chỉ khóa khi `ARCHIVED` (§4 quy tắc 7). API hiện chỉ có `GET` cho `clos`; CLO thay đổi qua import lại đề cương
> (ADR 0019). Liên kết CLO–PI chỉ ghi qua import (ADR 0017 §2 khoản 3). Vai trò theo ADR 0017; các dòng còn nhắc vai trò cũ là lịch sử.

## 1. Mục tiêu

Khai báo học phần, đề cương theo phiên bản, các CLO của từng đề cương, và **liên kết CLO–PI chính thức** — khung mà mọi câu hỏi
sau này phải bám vào (câu hỏi chỉ được đo cặp (CLO, PI) có trong liên kết này).

## 2. Đọc trước

- `GiaiThich_CoSoDuLieu.md` §2 (nguyên tắc 2, 12), §4.6–4.7, §4.9–4.11, §7.
- `database_import.js`: khối `courses`, `program_courses`, `syllabi`, `clos`, `clo_pi_links`; seed học phần OOP (`OOPR230279`).

## 3. Collection và trường chính

| Collection | Trường chính |
|---|---|
| `courses` | `code` (duy nhất), `name`, `credits` (int), `extra`. *(Q17 đã chốt: không tạo collection `departments`, bỏ `departmentId`)* |
| `program_courses` | `programVersionId`, `courseId`, `semester`, `credits`, `type` (`COMPULSORY`/`ELECTIVE`), `category` (`FOUNDATION`, `MAJOR_FOUNDATION`, `SPECIALIZED`, `CAPSTONE_PROJECT`, `THESIS`), `prerequisiteCourseIds[]`, `previousCourseIds[]` |
| `syllabi` | `courseId`, `version`, `effectiveFromTermId`, `effectiveToTermId` (null được), `status` (`CONFIRMED`/`ARCHIVED`). Duy nhất `(courseId, version)` |
| `clos` | `syllabusId`, `courseId`, `code` (`^CLO[0-9]+$`), `contentOriginal`, `bloomLevel` (1–6), `bloomNote`, `measurement` (`{ defaultPassThreshold }`, null cho tới khi Khoa xác nhận; đã bỏ `defaultWeight` theo ADR 0013), `verification`. Duy nhất `(syllabusId, code)` |
| `clo_pi_links` | `cloId`, `piId`, `syllabusId`, `programVersionId`, `weight` (0 < x ≤ 1, null cho tới khi quy tắc xác nhận), `verification`. Duy nhất `(cloId, piId)` |

## 4. Quy tắc nghiệp vụ

1. **Mã CLO chỉ có nghĩa trong một đề cương** (`CLO1` của OOP khác `CLO1` của Cơ sở dữ liệu). Nhận diện CLO bằng `_id`; `code` chỉ duy nhất trong một `syllabusId`.
2. `clos.courseId` phải bằng `syllabi.courseId` của `syllabusId` đó.
3. `bloomLevel` ∈ 1–6 và **không phải điểm số** — không có trường quy đổi.
4. `clos.measurement.defaultPassThreshold` **để `null`** tới khi Khoa xác nhận (Q12). Nếu có giá trị, nằm trong [0, 1]. Đã loại bỏ `defaultWeight` theo ADR 0013 vì mức đạt CLO tính theo tỷ lệ điểm thực tế (`POINTS_RATIO`) và hệ thống không xét điểm tổng kết học phần.
5. **Liên kết CLO–PI:** `clo_pi_links.syllabusId` và `programVersionId` phải khớp CLO và PI. Chỉ liên kết `verification.status = VERIFIED`
   mới được dùng cho tính chính thức (F06). `weight` dùng cho phương pháp `FROM_CLOS`, được phép `null`.
6. Không xóa/sửa CLO, liên kết đã được `outcomeMappings` hoặc `student_results` tham chiếu; thay vào đó đổi trạng thái hoặc sinh đề cương mới.
7. **Khóa theo trạng thái (TD-27):**
   - *CLO:* đề cương `ARCHIVED` không cho thêm/sửa/xóa CLO và không cho import lại (422), phải tạo `syllabi.version` mới. Đề cương `CONFIRMED` vẫn cho sửa CLO; CLO đã có liên kết PI thì không xóa được. Việc CLO đã được bài đánh giá hoặc điểm tham chiếu (quy tắc 6) hiện **chưa** được mã kiểm tra.
   - *Liên kết CLO–PI:* đề cương hoặc phiên bản CTĐT `ARCHIVED` → 422. Đề cương `CONFIRMED` (hoặc phiên bản CTĐT `ACTIVE`) chỉ cho import **lần đầu** cho cặp (đề cương, phiên bản CTĐT); import đè, thêm tay, xóa tay → 422 `CLO_PI_LINK_LOCKED`.
8. Học phần thử nghiệm: Đã tiếp nhận 2 đề cương chi tiết chính thức từ CTĐT Fintech (`APCM220307`, `ABDA433708`) bên cạnh học phần mẫu `OOPR230279` của CNTT.
9. `contentOriginal` của CLO trích xuất trực tiếp từ đề cương chính thức đã duyệt; không điền từ trí nhớ.
10. **Phân quyền và Import Đề cương (ADR 0010 & Phương án R1 — ADR 0013):**
    - Hỗ trợ **Import Đề cương chi tiết học phần** (`POST /api/v1/courses/{courseId}/syllabi/import`) bởi `PROGRAM_MANAGER` / `ADMIN` (Phương án R1, ADR 0013) để khởi tạo đồng bộ `syllabi`, `clos`, `clo_pi_links` và khung `assessments` (`SYLLABUS_TEMPLATE`).
    - Ngoài luồng Import đồng bộ, hệ thống vẫn hỗ trợ quản lý chi tiết theo ADR 0010 (`ADMIN` quản lý `courses`; `LECTURER` / `DEPARTMENT_HEAD` biên soạn/duyệt đề cương theo `scope.courseIds`; `PROGRAM_MANAGER` quản lý `program_courses` và `clo_pi_links` theo `scope.programIds`).

## 5. Stories và acceptance criteria (nháp)

| ID | AC | Trạng thái |
|---|---|---|
| US-09/AC-1 | Tạo `courses` với `code` mới → thành công; trùng `code` → 409 | **ĐÃ HOÀN THÀNH (PR #67)** |
| US-09/AC-2 | Gán học phần vào một `programVersionId` (`program_courses`); trùng `(programVersionId, courseId)` → 409 | **ĐÃ HOÀN THÀNH (PR #67)** |
| US-09/AC-3 | `prerequisiteCourseIds` / `previousCourseIds` chứa học phần không tồn tại hoặc chính nó → 422 | **ĐÃ HOÀN THÀNH (PR #67, #68)** |
| US-09/AC-4 | Nhập danh mục học phần hàng loạt từ tệp CSV (RFC 4180) theo cơ chế Best-effort, trả về báo cáo chi tiết thành công và danh sách lỗi từng dòng; chỉ ADMIN có quyền | **ĐÃ HOÀN THÀNH** |
| US-10/AC-1 | Tạo `syllabi` mới với `(courseId, version)` chưa có, `status = CONFIRMED` *(AC gốc: `DRAFT`)*; trùng → 409 | **ĐÃ HOÀN THÀNH (Issue #21)** |
| US-10/AC-2 | `effectiveToTermId` không trước `effectiveFromTermId` (nếu có thông tin học kỳ) → 422 | **ĐÃ HOÀN THÀNH (Issue #21)** *(Đã làm trước module `terms` của F05a)* |
| US-10/AC-3 | Đề cương `ARCHIVED` không cho sửa CLO của nó (422); phải tạo phiên bản mới. Đề cương `CONFIRMED` vẫn sửa được *(AC gốc khóa từ `CONFIRMED`; đổi vì trạng thái `DRAFT` đã bỏ, xem quy tắc 7)* | **ĐÃ HOÀN THÀNH theo quy tắc hiện hành; chờ nhóm xác nhận AC đã đổi** |
| US-11/AC-1 | Tạo CLO với `code` đúng mẫu, `bloomLevel` 1–6 → thành công | **ĐÃ HOÀN THÀNH (Issue #22)** |
| US-11/AC-2 | Hai CLO cùng `code` trong **cùng** đề cương → 409; cùng `code` ở **hai** đề cương khác nhau → hợp lệ | **ĐÃ HOÀN THÀNH (Issue #22)** |
| US-11/AC-3 | `bloomLevel` = 0 hoặc 7 → 400 | **ĐÃ HOÀN THÀNH (Issue #22)** |
| US-11/AC-4 | `measurement` rỗng/`null` vẫn hợp lệ; giá trị ngoài [0,1] → 400 | **ĐÃ HOÀN THÀNH (Issue #22)** |
| US-12/AC-1 | Tạo liên kết `(cloId, piId)` khi `piId` thuộc `programVersionId` của liên kết → thành công | **ĐÃ HOÀN THÀNH (Issue #23)** |
| US-12/AC-2 | Trùng `(cloId, piId)` → 409; PI khác `programVersionId` → 422 | **ĐÃ HOÀN THÀNH (Issue #23)** |
| US-12/AC-3 | Đổi `verification.status` sang `VERIFIED` ghi người xác nhận và thời điểm | **ĐÃ HOÀN THÀNH (Issue #23)** |
| US-12/AC-4 | API ma trận trả CLO × PI kèm trạng thái xác nhận từng ô | **ĐÃ HOÀN THÀNH (Issue #23)** |
| US-12/AC-5 | `weight` ngoài (0, 1] → 400; `null` hợp lệ | **ĐÃ HOÀN THÀNH (Issue #23)** |
| US-10/AC-4 *(bổ sung theo ADR 0010)* | Biên soạn đề cương (POST /courses/{courseId}/syllabi, PUT /syllabi/{id}): LECTURER hoặc DEPARTMENT_HEAD có courseId trong scope.courseIds → 2xx; ngoài scope hoặc PM → 403; ADMIN → 2xx. Duyệt trạng thái CONFIRMED: chỉ DEPARTMENT_HEAD có môn trong scope hoặc ADMIN → 2xx; GV/PM → 403 | **THIẾT KẾ MỚI (ADR 0010 thay thế ADR 0009)** |
| US-11/AC-5 *(bổ sung theo ADR 0010)* | Biên soạn CLO (POST /syllabi/{syllabusId}/clos, PUT/DELETE /clos/{id}): LECTURER hoặc DEPARTMENT_HEAD có môn trong scope → 2xx; ngoài scope hoặc PM → 403; ADMIN → 2xx; đề cương CONFIRMED/ARCHIVED → 422 *(không còn áp dụng: API ghi CLO đã gỡ, tầng service chỉ chặn ARCHIVED — quy tắc 7)* | **THIẾT KẾ MỚI (ADR 0010 thay thế ADR 0009)** |
| US-12/AC-6 *(bổ sung theo ADR 0010)* | Ghi liên kết CLO-PI (POST /syllabi/{syllabusId}/clo-pi-links, DELETE /clo-pi-links/{id}): PROGRAM_MANAGER có programVersionId trong scope → 2xx; ngoài scope → 403; ADMIN → 2xx | **THIẾT KẾ MỚI (ADR 0010 thay thế ADR 0009)** |

Ghi chú: Mô hình phân quyền mới theo ADR 0010 (thay thế ADR 0009) đã hoàn thiện tài liệu thiết kế; chuẩn bị triển khai mã nguồn và bộ test tương ứng. Quy tắc nghiệp vụ **6** (không
xóa/sửa CLO, liên kết đã được `outcomeMappings` hoặc `student_results` tham chiếu) và ca test "xóa CLO đang được dùng" (mục 8) **CHỜ F06**:
các collection `outcomeMappings` (trong `questions`/`assessments`) và `student_results` chưa có nghiệp vụ, nên chưa thể kiểm tham chiếu.
Quy tắc **7** (đề cương `ARCHIVED` không sửa CLO) đã có qua US-10/AC-3.

## 6. API đề xuất **[ĐÃ HIỆN THỰC]**

| Phương thức | Đường dẫn |
|---|---|
| GET/POST/PUT | `/api/v1/courses`, `/api/v1/courses/{id}` |
| POST | `/api/v1/courses/import` (`multipart/form-data`, chỉ `ADMIN`) |
| GET/POST/PUT/DELETE | `/api/v1/program-versions/{pvId}/courses` (`program_courses`) |
| GET/POST/PUT | `/api/v1/courses/{courseId}/syllabi`, `/api/v1/syllabi/{id}`, `/api/v1/syllabi/{id}/status` |
| GET/POST/PUT/DELETE | `/api/v1/syllabi/{syllabusId}/clos`, `/api/v1/clos/{id}` |
| GET/POST/DELETE | `/api/v1/syllabi/{syllabusId}/clo-pi-links`, `/api/v1/clo-pi-links/{id}`; `GET .../clo-pi-matrix` |
| PUT | `/api/v1/clo-pi-links/{id}/verification` |

Quyền (Kiến trúc chuẩn theo ADR 0014 & OBE Schema v0.7): Môn học (`courses`) do `ADMIN` quản trị; Đề cương (`syllabi`), CLO và liên kết CLO–PI (`clo_pi_links`) do Quản lý học thuật (`PROGRAM_MANAGER`) quản lý theo `scope.programIds` (hoặc `ADMIN`); Thẩm định chất lượng: Cán bộ `QA` theo `scope.programIds` (ADR 0004 & ADR 0014); Đọc: mọi vai trò đã xác thực (`isAuthenticated()`).

**Phân quyền chuẩn theo 4 vai trò cốt lõi (ADR 0014):**

| Endpoint ghi | Vai trò | Điều kiện kiểm tra Scope |
|---|---|---|
| `POST /api/v1/courses/**` | ADMIN | — (Chỉ Admin tạo/sửa/xóa Master Catalog) |
| `POST /courses/{courseId}/syllabi` | ADMIN, PROGRAM_MANAGER | `courseId` trong CTĐT thuộc `scope.programIds` (tạo đề cương; nay chỉ qua `/syllabi/import`, ở `CONFIRMED`) |
| `PUT /syllabi/{id}/status` | ADMIN, PROGRAM_MANAGER | `courseId` trong CTĐT thuộc `scope.programIds` (chuyển trạng thái đề cương) |
| `POST /syllabi/{syllabusId}/clos` | ADMIN, PROGRAM_MANAGER | *(đã gỡ khỏi API; CLO thay đổi qua import lại đề cương)* |
| `PUT`, `DELETE /clos/{id}` | ADMIN, PROGRAM_MANAGER | *(đã gỡ khỏi API; CLO thay đổi qua import lại đề cương)* |
| `POST /syllabi/{syllabusId}/clo-pi-links` | ADMIN, PROGRAM_MANAGER | `programVersionId` ∈ `scope.programIds` (nối CLO vào PI của ngành mình) |
| `DELETE /clo-pi-links/{id}` | ADMIN, PROGRAM_MANAGER | `programVersionId` ∈ `scope.programIds` (xóa liên kết của ngành mình) |
| `PUT /clo-pi-links/{id}/verification` | QA | `programVersionId` ∈ `scope.programIds` (thẩm định liên kết CLO-PI) |

`ADMIN` có toàn quyền hệ thống. Quản lý học thuật (`PROGRAM_MANAGER`) thao tác trên đề cương, CLO và liên kết CLO-PI thuộc ngành mình (`scope.programIds`). Cán bộ `QA` thẩm định chất lượng CTĐT, PLO, PI, đề cương và liên kết CLO-PI. Giảng viên (`LECTURER`) có quyền đọc để nắm bắt CĐR và thiết lập ma trận đề thi cho lớp học phần mình phụ trách. Các API `GET` giữ `isAuthenticated()`.


## 7. Kiểm tra tham chiếu ở service

`courseId`, `syllabusId`, `programVersionId`, `piId` tồn tại; `clos.courseId` = `syllabi.courseId`; liên kết khớp
`syllabusId`/`programVersionId` của CLO và PI; `effective*TermId` trỏ `terms` (F05a) khi có giá trị; kiểm tra `effectiveToTermId` không được trước `effectiveFromTermId`.

## 8. Test bắt buộc

Mã CLO trùng trong/ngoài đề cương; `bloomLevel` biên (0,1,6,7); liên kết trùng; PI sai phiên bản; thêm/sửa/xóa CLO của đề cương `ARCHIVED` (422) và `CONFIRMED` (được phép);
phân quyền scope theo ADR 0010 (ADMIN quản trị Master Catalog courses; GV ngoài scope courseIds → 403; GV trong scope tạo đề cương → 2xx; GV duyệt CONFIRMED → 403; TBM trong scope duyệt CONFIRMED → 2xx; PM can thiệp đề cương → 403; PM tạo liên kết CLO-PI theo programIds → 2xx).

## 9. Không làm / chưa quyết (Các nội dung CHƯA ĐƯỢC XÁC NHẬN)

1. **Q02 (Đề cương chính thức):** Chưa có tệp đề cương gốc được duyệt từ Khoa $\to$ Không seed nội dung câu chữ CLO từ trí nhớ, `contentOriginal` để trống hoặc nhập trực tiếp từ người dùng.
2. **Q12 (Tỷ trọng và ngưỡng đạt CLO):** Chưa có tỷ trọng (`defaultWeight`), ngưỡng đạt (`defaultPassThreshold`) và quy tắc `requireAllCloPass` $\to$ `measurement` mặc định để `null`, không tự đặt số liệu giả (như 20/40/40 hay 60%).
3. **Q14 (Ánh xạ CLO-PI từ Khoa):** Chưa có bảng ma trận CLO–PI được Khoa ký duyệt $\to$ Không tự suy diễn hay tự seed dữ liệu ánh xạ CLO–PI vào hệ thống.
4. **Q22 (Công thức trọng số weight CLO-PI):** Chưa có công thức tính trọng số $\to$ Cho phép `weight` để `null`, không bắt buộc tính toán số học.
5. **F05a - US-19 & US-20:** Lớp học phần (`course_sections`) và nhập danh sách sinh viên/ghi danh (`students`, `enrollments`) chưa làm trong phạm vi này; US-20 còn chờ Q09 (quy ước mã sinh viên).

## 10. Để vấn đáp

Vì sao CLO nhận diện bằng `_id` chứ không bằng `code`; vì sao có `clo_pi_links` riêng (khung đã duyệt để chặn gán PI tùy ý cho
câu hỏi); vì sao đề cương phiên bản hóa (đổi CLO không làm sai báo cáo cũ); bỏ kiểm tra "cặp CLO–PI nằm trong liên kết" thì
một câu hỏi có thể đo PI không liên quan CLO của nó; vì sao phải triển khai trước quản lý 	erms của F05a để kiểm tra tính hợp lệ về thời gian của đề cương. Vì sao bãi bỏ ADR 0009 (suy quyền PM qua CTĐT) và áp dụng kiến trúc ADR 0010 (Admin cấp môn, Trưởng bộ môn gán môn cho Giảng viên biên soạn và TBM duyệt, Trưởng ngành quản lý liên kết CLO–PI). Xem chi tiết tại doc/de-van-dap/f03-hoc-phan-clo.md.
