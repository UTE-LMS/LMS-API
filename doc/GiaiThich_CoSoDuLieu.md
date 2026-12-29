**GIẢI THÍCH CƠ SỞ DỮ LIỆU MONGODB**

**Hệ thống quản lý, đo lường và phân tích chuẩn đầu ra chương trình đào tạo**

*(Learning Outcomes Management and Analytics System)*

Công nghệ: Spring Boot – Angular – MongoDB · v0.7 và ADR 0024–0025 (28 collection trong script) · File đi kèm: `database_import.js`

# 0. Thay đổi ở v0.7 (theo ADR 0014 & `dac-ta-thay-doi-nghiep-vu-va-phuong-an-tinh-clo.md`)

v0.7 tinh gọn cơ sở dữ liệu từ 29 xuống **25 collection** và loại bỏ toàn bộ các bảng/cột không phục vụ đo lường chuẩn đầu ra:

| **Nhóm thay đổi** | **Nội dung (v0.7 — ADR 0014)** |
|---|---|
| Khởi tạo CTĐT & Đề cương (`/import/preview` → `/import`) | Một vai trò Quản lý học thuật (`ADMIN` / `DEAN` / `VICE_DEAN`) xem trước tệp CSV/XLSX qua `/import/preview` (stateless, không ghi CSDL), sau đó bấm Import để lưu `plos`, `pis`, `clos` kèm ngưỡng đạt bắt buộc (`passThreshold` $\in (0, 1]$) và trọng số đóng góp ($W_{PI \to PLO} \in (0, 1]$ với tổng mỗi PLO $= 1.0$; $W_{CLO \to PI} \in (0, 1]$) trong một `@Transactional`, đồng thời tự động chuyển các phiên bản cũ sang `ARCHIVED` (đã bỏ `verification` và bước `confirm-import` theo ADR 0022) |
| Xóa 4 collection dư thừa (29 $\to$ 25 collection) | **Xóa hoàn toàn** 3 collection ngân hàng câu hỏi (`question_banks`, `question_categories`, `questions`) để bảo mật đề thi và **xóa hoàn toàn** collection `measurement_rules` (cùng cột `ruleId` trên các bảng kết quả/báo cáo) vì toàn bộ ngưỡng đạt và trọng số đã gắn trực tiếp trên `plos`, `pis`, `clos`, `clo_pi_links`, `assessments.cloWeights` |
| Bài đánh giá, `cloWeights` & Tự khóa ma trận | Giảng viên lớp học phần (`LECTURER`) thiết lập ma trận câu hỏi – CLO (`items[]`), khai báo tỷ lệ đóng góp của bài kiểm tra cho từng CLO xuất hiện trong bài (`cloWeights[]: { cloId, weight }` với $\sum_p W_{p,j} = 1.0$ khi tổng hợp học phần) và **tự khóa ma trận** (`DRAFT` $\to$ `LOCKED` $\to$ `SCORE_ENTERED`; bỏ `totalPoints`, `weightInCourse`, `dataGranularity`, `approval`, `exportedFiles`) |
| Xuất CSV mẫu & Nhập điểm trực tiếp (Vắng / Trống = `0.0`) | Hệ thống sinh tệp CSV mẫu từ ma trận đề đã khóa; giảng viên nhập điểm trực tiếp theo từng cặp `(itemId, cloId)`. Sinh viên vắng thi hoặc bỏ trống câu hỏi lưu trực tiếp `rawScore = 0.0` (xóa `scores.status`, `rubricLevel`, `emptyCellAs`, `reimportPolicy`, `columnMapping`) |
| Đo lường 4 cấp độ (`ASSESSMENT_CLO -> CLO -> PI -> PLO`) | Mở rộng `RESULT_LEVELS = ['ASSESSMENT_CLO', 'CLO', 'PI', 'PLO']` (bỏ `COURSE`). Cấp 1 (`ASSESSMENT_CLO`) gắn `assessmentId != null`; Cấp 2 (`CLO`) gắn `assessmentId = null`; Cấp 3 (`PI`) tính trung bình có trọng số chuẩn hóa trên tập CLO đã học (học lại lấy lần học gần nhất `LATEST`); Cấp 4 (`PLO`) tổng hợp từ các PI. Tách mẫu số $N_{\text{section}}$ (`ENROLLED`) và $N_{\text{cohort}}$ |

# 1. Mục đích và phạm vi

Tài liệu mô tả cơ sở dữ liệu MongoDB theo `doc/database_import.js`; script hiện khai báo 28 collection, gồm `assessment_clo_results` theo ADR 0024 và `notifications` theo ADR 0025. 27 collection đã có lớp `@Document`; `improvement_actions` (F08) có trong script nhưng chưa có `@Document`/module, tạm hoãn.

**Phạm vi đã chốt:** hệ thống chỉ **tiếp nhận và đo lường chuẩn đầu ra 4 cấp độ (CLO từng bài kiểm tra, `CLO`, `PI`, `PLO`) từ kết quả đánh giá sau khi thi**. Hệ thống **không tổ chức thi**, **không lưu nội dung câu hỏi/đề thi/đáp án**, **không chấm điểm tổng kết bài kiểm tra** và **không xét điểm qua môn học phần (`COURSE`)**.

**Chuỗi nghiệp vụ được hỗ trợ:**

```
Điểm từng CLO của từng câu hỏi → assessment_clo_results (từng bài kiểm tra) → CLO (toàn học phần) → PI → PLO → Báo cáo → Hành động cải tiến
```

# 2. Tổng quan: 28 collection chia thành 8 nhóm

Gồm **28 collection** (đã loại bỏ `ml_experiments`, `question_banks`, `question_categories`, `questions`, `measurement_rules`).

| **Nhóm** | **Collection** |
|---|---|
| A. Người dùng và Khoa | `users`, `faculties` |
| B. Chương trình đào tạo | `programs`, `program_versions`, `plos`, `pis`, `courses`, `program_courses` |
| C. Học phần & CLO | `syllabi`, `syllabus_chapters`, `clos`, `clo_pi_links` |
| D. Bài đánh giá & Ma trận CLO | `assessments` |
| E. Học kỳ, lớp, sinh viên | `terms`, `course_sections`, `students`, `enrollments` |
| F. Nhập điểm CLO | `import_batches`, `import_row_errors`, `scores` |
| G. Đo lường chuẩn đầu ra (4 cấp) | `assessment_clo_results`, `calculation_runs`, `student_results`, `aggregate_results` |
| H. Báo cáo, cải tiến, hỗ trợ | `reports`, `improvement_actions` (F08, tạm hoãn), `audit_logs`, `notifications` |

## Sơ đồ quan hệ chính

```
programs ─< program_versions ─┬─< plos (passThreshold) ─< pis (weight, passThreshold)
                              ├─< program_courses >─ courses
                              └─< pis.courseIds >─ courses
```

```
courses ─< syllabi (đề cương) ─┬─< clos (measurement.defaultPassThreshold) ─< clo_pi_links (weight) >─ pis
                               └─< assessments (cloWeights[{cloId, weight}], items[{code, outcomeMappings[{cloId, maxScore}]}])
```

```
terms ─< course_sections ─< enrollments (ENROLLED / WITHDRAWN) >─ students
             ├─< import_batches ─< import_row_errors
             └─< scores (sectionId × assessmentId × itemId × cloId × studentId, rawScore >= 0)
```

```
scores ─> assessment_clo_results (CLO theo từng bài kiểm tra, tính khi xác nhận nhập điểm)
calculation_runs ─┬─< student_results   (level: CLO | PI | PLO)
                  └─< aggregate_results (level: CLO | PI | PLO)
                             └─< reports ─< improvement_actions (F08, tạm hoãn)
users, audit_logs: dùng chung cho toàn hệ thống
```

# 3. Chi tiết từng collection

## Nhóm A — Người dùng

### 3.1 `users` — người dùng và phân quyền
- Các trường: `username`, `email`, `passwordHash`, `fullName`, `facultyId`, `status` (`ACTIVE` / `LOCKED`), `tokenVersion`, `roles[]` (`role` $\in$ `ADMIN | DEAN | VICE_DEAN | LECTURER`).
- Ràng buộc `facultyId`: **bắt buộc** ngay khi tạo/cập nhật/import người dùng có vai trò `DEAN`, `VICE_DEAN` hoặc `LECTURER` (không bắt buộc nếu chỉ có `ADMIN`), giúp lọc danh sách giảng viên theo Khoa khi phân công biên soạn đề cương qua `GET /api/v1/sections/lecturers?facultyId=...`. Khi đổi `facultyId` qua `PUT /api/v1/users/{id}`, hệ thống tăng `tokenVersion` để thu hồi ngay các JWT cũ. Đã bỏ nhóm endpoint phân công cán sự riêng trên `/api/v1/faculties` (`/managers`, `/transfer-manager`) để tránh trùng lặp chức năng.
- 4 vai trò chuẩn hóa hệ thống (theo `doc/phan-quyen.md` & ADR 0017):
  - `ADMIN`: Quản trị toàn hệ thống (toàn quyền hệ thống và thao tác trên tất cả Khoa).
  - `DEAN` / `VICE_DEAN`: Trưởng khoa / Phó trưởng khoa (dùng chung quyền quản lý học thuật trong phạm vi `facultyId`: quản lý CTĐT, phiên bản CTĐT, học phần thuộc Khoa, chỉ định giảng viên biên soạn đề cương, quản lý đề cương/CLO/PI, lớp học phần thuộc Khoa, sinh viên thuộc Khoa, tính toán/báo cáo/nhật ký Khoa).
  - `LECTURER`: Giảng viên (biên soạn đề cương/CLO/chương/bài đánh giá mẫu khi được chỉ định trong `courses.assignedLecturerIds`; quản lý bài đánh giá, khóa/mở khóa ma trận câu hỏi – CLO, nhập điểm, tính toán & xem báo cáo cho lớp học phần mình phụ trách).
  *(Lưu ý: Không còn các vai trò `PROGRAM_MANAGER`, `QA`, `DEPARTMENT_HEAD`; `STUDENT` là thực thể dữ liệu học vụ trong `students`/`enrollments`, không đăng nhập hệ thống)*.
- Chỉ mục: `username` (unique), `email` (unique).

## Nhóm B — Chương trình đào tạo

### 3.2 `programs` & 3.3 `program_versions`
- `programs`: `facultyId`, `code` (unique), `name`, `level`, `degree`, `extra`.
- `program_versions`: `programId`, `version` (unique cùng `programId`), `applicableCohort`, `totalCredits`, `durationYears`, `status` (`ACTIVE | ARCHIVED`).

### 3.4 `plos` — chuẩn đầu ra chương trình
- Các trường bắt buộc: `programVersionId`, `code` (`^PLO[1-9][0-9]*$`), **`passThreshold` $\in (0, 1]$ (ngưỡng đạt bắt buộc của PLO, không được để trống)**.
- Các trường tùy chọn: `category`, `contentOriginal`, `contentSummary`, `capabilityLevelRaw` (1–6), `reviewNote`.
- Chỉ mục: `{ programVersionId: 1, code: 1 }` (unique).

### 3.5 `pis` — chỉ số thực hiện
- Các trường bắt buộc: `programVersionId`, `ploId`, `code` (`^PI[1-9][0-9]*\.[1-9][0-9]*$`), **`weight` $\in (0, 1]$ (trọng số đóng góp $W_{PI \to PLO}$, tổng các PI thuộc cùng PLO $= 1.0$)**, **`passThreshold` $\in (0, 1]$ (ngưỡng đạt bắt buộc của PI, không được để trống)**.
- Đã bỏ cột `targetPassRate` (thay bằng `passThreshold` bắt buộc).
- Chỉ mục: `{ programVersionId: 1, code: 1 }` (unique), `{ ploId: 1 }`.

### 3.6 `courses`, 3.7 `program_courses` và quan hệ học phần–PI
- `courses`: `code` (unique), `name`, `credits`, `facultyId`, `assignedLecturerIds[]` (danh sách giảng viên **cùng Khoa** được Khoa/Admin chỉ định biên soạn đề cương và bài đánh giá mẫu; backend từ chối `422 LECTURER_FACULTY_MISMATCH` nếu khác Khoa), `isActive`, `extra`.
- `program_courses`: `{ programVersionId, courseId }` (unique), `semester`, `credits`, `type` (`COMPULSORY | ELECTIVE`), `category`, `prerequisiteCourseIds[]`, `previousCourseIds[]`.
- Quan hệ học phần–PI được lưu tại `pis.courseIds`, tự động điền từ các liên kết `clo_pi_links` khi import ánh xạ CLO–PI (ADR 0030, thay thế ADR 0026; tệp import phiên bản CTĐT không còn cột `courseCodes`). Đây không phải trọng số; không lưu mức I/R/M.

## Nhóm C — Học phần & CLO

### 3.9 `syllabi` — phiên bản đề cương học phần
- `courseId`, `version` (unique cùng `courseId`), `effectiveFromTermId`, `effectiveToTermId`, `status` (`CONFIRMED | ARCHIVED`).

### 3.10 `clos` — chuẩn đầu ra học phần
- Các trường bắt buộc: `syllabusId`, `courseId`, `code` (`^CLO[0-9]+$`), `contentOriginal`, **`measurement: { defaultPassThreshold }` với `defaultPassThreshold` $\in (0, 1]$ bắt buộc không được để trống** (đã xóa `defaultWeight`).
- Chỉ mục: `{ syllabusId: 1, code: 1 }` (unique).

### 3.11 `clo_pi_links` — liên kết CLO ↔ PI
- Các trường bắt buộc: `programVersionId`, `syllabusId`, `cloId`, `piId`, **`weight` $\in (0, 1]$ (trọng số đóng góp $W_{CLO_{c,j} \to PI_m}$, bắt buộc không để trống; không ép tổng qua các học phần $= 1.0$)**.
- Chỉ mục: `{ cloId: 1, piId: 1 }` (unique), `{ piId: 1 }`, `{ programVersionId: 1 }`.

## Nhóm D — Bài đánh giá & Ma trận Câu hỏi – CLO

### 3.12 `assessments` — bài đánh giá và ma trận câu hỏi – CLO
- Các trường chính:
  - `syllabusId`, `code`, `name`, `scope` (`SYLLABUS_TEMPLATE | SECTION`), `sectionId`, `templateId`, `type`, `phase`, `scheduledAt`.
  - `status` (`DRAFT | LOCKED | SCORE_ENTERED`); bài coi là đã khóa khi `status` khác `DRAFT`.
  - **`cloWeights[]`:** Danh sách `{ cloId, weight }` ($0 < weight \le 1.0$) biểu diễn tỷ lệ đóng góp $W_{p,j}$ của bài kiểm tra cho từng CLO xuất hiện trong bài (khi khóa bài lẻ: $\sum_p W_{p,j} \le 1.0$; khi chạy tổng hợp học phần Cấp độ 2: $\sum_{p \in P(CLO_j)} W_{p,j} = 1.0$).
  - `items[]`: Danh sách câu hỏi ẩn danh `{ _id, code, bloomLevel, outcomeMappings: [{ cloId, maxScore }] }` ($maxScore > 0$).
  - `coverageSummary`: `{ totalItemsSum, byClo[], byBloom[] }`; `attainmentSummary`: tóm tắt mức đạt CLO của bài (ADR 0024).
- Đã loại bỏ hoàn toàn: `totalPoints`, `weightInCourse`, `dataGranularity`, `approval`, `exportedFiles`, và các trường nội dung câu hỏi (`title`, `kind`, `maxScore` cấp câu hỏi, `topic`, `questionId`, `questionVersion`, `externalRef`, `rubric`).

## Nhóm E — Học kỳ, lớp học phần, sinh viên

### 3.13 `terms`, 3.14 `course_sections`, 3.15 `students`, 3.16 `enrollments`
- `terms`: `code` (unique, dạng `YYYY-(YYYY+1)-HK1|HK2|HK3`), `academicYear`, `semester` (`1 | 2 | 3`), `sortOrder` (`startYear * 10 + semester`), `status` (`OPEN | CLOSED`) — đã bỏ `startDate`/`endDate` theo ADR 0018.
- `course_sections`: `code` (unique), `courseId`, `syllabusId`, `termId`, `lecturerIds[]`, `enrolledCount`, `status` (`OPEN | CLOSED | LOCKED`).
- `students`: `studentCode` (unique), `facultyId` (liên kết Khoa quản lý sinh viên), `cohort`, `programVersionId` (nullable; phiên bản CTĐT của sinh viên — nguồn để đo cấp PI/PLO đúng cho khóa/khoa của sinh viên khi nhiều khóa khác nhau học chung một lớp; `null` với dữ liệu cũ thì chỉ tính tới cấp CLO. Khi import, ghi theo mã nghiệp vụ `programCode` + `programVersion` mà người dùng thấy trên giao diện, hệ thống tự tra sang ObjectId lưu ở đây; bỏ trống cả hai thì suy từ `applicableCohort` của khóa), `fullName`, `status`.
- `enrollments`: `{ sectionId, studentId }` (unique), `status` (`ENROLLED | WITHDRAWN`), `enrolledAt`. Tập sinh viên có `status = ENROLLED` của lớp là mẫu số $N_{\text{section}}$.

### Thông báo thiếu liên kết CLO–PI (ADR 0025)

`notifications` lưu mỗi người nhận một bản ghi, gồm `recipientId`, `facultyId`, `sectionId`, `syllabusId`, `programVersionId`, `type`, `affectedStudentCount`, `readAt`, `resolvedAt`, `createdAt`, `updatedAt` và phiên bản cập nhật. `openKey` có chỉ mục unique sparse để hạn chế trùng cảnh báo đang mở. Danh sách sinh viên bị ảnh hưởng được truy vấn từ ghi danh hiện tại, không lưu lặp trong thông báo.

## Nhóm F — Nhập điểm CLO

### 3.17 `import_batches` & 3.18 `import_row_errors`
- `import_batches`: `sectionId`, `assessmentId`, `fileName`, `fileChecksum`, `fileRef`, `status` (`UPLOADED | VALIDATED | HAS_ERRORS | CONFIRMED | ROLLED_BACK`), `sourceSystem`, `columnMapping`, `reimportPolicy` (`REJECT_ON_CONFLICT | OVERWRITE`), `reason` (bắt buộc khi ghi đè), `stats` (`totalRows`, `validRows`, `errorRows`, `scoreCount`; sau khi xác nhận có thêm `insertedCount`, `overwrittenCount` — ADR 0027), `uploadedBy`, `confirmedBy`, `confirmedAt` (đã bỏ `emptyCellAs`).
- `import_row_errors`: `batchId`, `rowNumber`, `column`, `errorType`, `rawValue`, `message`.

### 3.19 `scores` — điểm theo từng cặp (câu hỏi, CLO) của sinh viên
- Các trường bắt buộc: `sectionId`, `assessmentId`, `itemId`, `cloId`, `studentId`, **`rawScore` ($\ge 0.0$)**, **`maxScore` ($> 0.0$)**, thỏa mãn $0 \le \text{rawScore} \le \text{maxScore}$.
- Sinh viên vắng thi hoặc bỏ trống câu hỏi được ghi nhận trực tiếp `rawScore = 0.0`.
- `previousVersions[]` (tùy chọn, ADR 0027): giá trị ngay trước mỗi lần nhập `OVERWRITE`, mới nhất ở cuối, gồm `rawScore`, `maxScore`, `importBatchId`, `sourceRow`, `updatedBy`, `updatedAt`; dùng để khôi phục khi gỡ lô đã xác nhận.
- Đã loại bỏ hoàn toàn: `status` (`SCORE_STATUS_VALUES`), `rubricLevel`, `revision`.
- Chỉ mục: `{ sectionId: 1, assessmentId: 1, itemId: 1, cloId: 1, studentId: 1 }` (unique).

## Nhóm G — Đo lường chuẩn đầu ra 4 cấp độ

Cấp 1 (CLO theo từng bài kiểm tra) lưu ở `assessment_clo_results`: `sectionId`, `assessmentId`, `cloId`, `studentId`, `status`, `value`, `passThreshold`, `passed`, `inputs[]` (trỏ về `scores`). Tính tự động khi xác nhận nhập điểm (ADR 0024). Ba cấp còn lại (`CLO`, `PI`, `PLO`) do lượt tính ghi vào hai collection kết quả dưới đây.

### 3.20 `calculation_runs`
- Các trường: `scope` (`SECTION | PROGRAM`), `scopeRef`, `lockKey`, `programVersionId`, `syllabusIds[]`, `isOfficial`, `dataSnapshot`, `eligibilitySummary` (`{ eligibleGraduatedCount, excludedActiveCount, excludedSuspendedCount, excludedDroppedOutCount }`), `excludedStudents[]` (`{ studentId, programVersionId, statusAtRun }`, lưu vết sinh viên chưa tốt nghiệp bị loại khỏi PI/PLO tại thời điểm chạy theo ADR 0029), `isStale`, `staleReason`, `status` (`PENDING | PROCESSING | SUCCESS | FAILED`), `errorMessage`, `triggeredBy`, `startedAt`, `finishedAt`.
- Đã loại bỏ cột `ruleId`.

### 3.21 `student_results` — kết quả chuẩn đầu ra của từng sinh viên
- `runId`, **`level` $\in$ `['CLO', 'PI', 'PLO']`** (đã bỏ `'COURSE'`), `subjectId`, `sectionId`, `assessmentId` (bằng `null` ở cả ba cấp), `studentId`, `termId`.
- `status` (`COMPUTED | INSUFFICIENT_DATA | NOT_APPLICABLE`), `value` $\in [0, 1]$, `passThreshold` $\in (0, 1]$, `passed` (`true | false`), `completeness`, `inputs[]`, `programVersionId`, `syllabusId` (đã loại bỏ `ruleId`, `evidenceCount`).
- Chỉ mục duy nhất: `{ runId: 1, level: 1, subjectId: 1, sectionId: 1, assessmentId: 1, studentId: 1 }`.

### 3.22 `aggregate_results` — kết quả thống kê tổng hợp
- `runId`, **`level` $\in$ `['CLO', 'PI', 'PLO']`**, `subjectId`, `sectionId`, `assessmentId`, `scope` (`type` $\in$ `SECTION | PROGRAM`, `refId`, `cohort`, `termId`).
- `counts: { enrolled, passed, failed }` (trong đó `enrolled` là $N_{\text{section}}$ ở cấp CLO và $N_{\text{cohort}}$ ở cấp PI, PLO; đã bỏ `evaluable`, `insufficientData`), `mean`, `passRate`, `passThreshold`, `dataCompleteness`, `programVersionId` (đã bỏ `passRateOfEnrolled`, `targetPassRate`, `targetMet`, `ruleId`).
- Chỉ mục duy nhất: `{ runId: 1, level: 1, subjectId: 1, sectionId: 1, assessmentId: 1, 'scope.type': 1, 'scope.refId': 1, 'scope.cohort': 1, 'scope.termId': 1 }`.

## Nhóm H — Báo cáo, cải tiến, hỗ trợ

### 3.23 `reports`, 3.24 `improvement_actions`, 3.25 `audit_logs`
- `reports`: `type` (`SECTION_CLO | COURSE_PI | PROGRAM_PLO`), `title`, `params`, `runId`, `programVersionId`, `summary`, `limitations`, `exports[]`, `generatedBy`, `createdAt` (đã bỏ `ruleId`).
- `improvement_actions` (F08 tạm hoãn; có trong `database_import.js`, chưa có `@Document`/module): `programVersionId`, `courseId`, `issue`, `actionPlan`, `expectedTarget`, `ownerId`, `targetTermId`, `dueDate`, `priority`, `status`, `evaluation`, `history[]`.
- `audit_logs`: `at`, `userId`, `facultyId` (liên kết Khoa để `DEAN`/`VICE_DEAN` tra cứu nhật ký thao tác thuộc phạm vi Khoa), `action` (`CREATE | UPDATE | DELETE | STATUS_CHANGE | IMPORT | SCORE_UPDATE | IMPORT_CONFIRM | ASSESSMENT_LOCK | ASSESSMENT_UNLOCK | RUN_CALCULATION | LOGIN`), `entity`, `before`, `after`, `reason`, `ip` (đã bỏ `RULE_CONFIRM`).
