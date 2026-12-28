# Sơ đồ ERD / collection theo mã nguồn hiện tại

> **Cập nhật đối chiếu mã thực tế ngày 2026-12-26.** Phản ánh 27 collection có `@Document` trong `src/main/java/com/hcmute/lms/lmsapi/document/`; `doc/database_import.js` có thêm `improvement_actions` (F08 tạm hoãn), tổng 28. MongoDB không có khóa ngoại: tầng service kiểm tra toàn vẹn tham chiếu trước khi ghi.

## 1. Sơ đồ quan hệ cốt lõi

```mermaid
erDiagram
    faculties ||--o{ users : "facultyId"
    faculties ||--o{ programs : "facultyId"
    faculties ||--o{ courses : "facultyId"
    faculties ||--o{ students : "facultyId"

    programs ||--o{ program_versions : "programId"
    program_versions ||--o{ plos : "programVersionId"
    program_versions ||--o{ pis : "programVersionId"
    plos ||--o{ pis : "ploId"
    program_versions ||--o{ program_courses : "programVersionId"
    courses ||--o{ program_courses : "courseId"
    courses }o--o{ pis : "pis.courseIds"

    courses ||--o{ syllabi : "courseId"
    syllabi ||--o{ clos : "syllabusId"
    syllabi ||--o{ syllabus_chapters : "syllabusId"
    program_versions ||--o{ clo_pi_links : "programVersionId"
    clos ||--o{ clo_pi_links : "cloId"
    pis ||--o{ clo_pi_links : "piId"

    courses ||--o{ course_sections : "courseId"
    syllabi ||--o{ course_sections : "syllabusId"
    terms ||--o{ course_sections : "termId"
    course_sections ||--o{ enrollments : "sectionId"
    students ||--o{ enrollments : "studentId"

    syllabi ||--o{ assessments : "syllabusId (TEMPLATE/SECTION)"
    course_sections ||--o{ assessments : "sectionId"
    course_sections ||--o{ import_batches : "sectionId"
    assessments ||--o{ import_batches : "assessmentId"
    import_batches ||--o{ import_row_errors : "batchId"
    import_batches ||--o{ scores : "importBatchId"
    course_sections ||--o{ scores : "sectionId"
    assessments ||--o{ scores : "assessmentId"
    students ||--o{ scores : "studentId"
    assessments ||--o{ assessment_clo_results : "assessmentId"
    clos ||--o{ assessment_clo_results : "cloId"
    students ||--o{ assessment_clo_results : "studentId"

    calculation_runs ||--o{ student_results : "runId"
    calculation_runs ||--o{ aggregate_results : "runId"
    calculation_runs ||--o{ reports : "runId"
    users ||--o{ audit_logs : "userId"
    users ||--o{ notifications : "recipientId"
    course_sections ||--o{ notifications : "sectionId"
```

## 2. Danh mục collection đang có `@Document` trong `src/main`

| Nhóm | Collection (`@Document`) | Ghi chú thiết kế |
|---|---|---|
| Hệ thống & Phân quyền | `users`, `faculties`, `audit_logs`, `notifications` | `users` lưu `roles` (`ADMIN`, `DEAN`, `VICE_DEAN`, `LECTURER`), `facultyId`, `tokenVersion`; bỏ `roleAssignments` & `DEPARTMENT_HEAD`/`PROGRAM_MANAGER`/`QA` (ADR 0017). `audit_logs` ghi trước/sau với `AuditEntity`. `notifications` báo thiếu liên kết CLO–PI cho quản lý khoa (ADR 0025). |
| CTĐT & Chuẩn đầu ra | `programs`, `program_versions`, `plos`, `pis`, `courses`, `program_courses` | `ProgramVersionStatus`: `ACTIVE`, `ARCHIVED`. `plos`/`pis` có `passThreshold` $\in (0, 1]$, `pis` có `weight` (tổng mỗi PLO = 1.0) và `courseIds` (học phần được liên kết, ADR 0026). Đã bỏ trường `verification` (ADR 0022). |
| Đề cương & CLO | `syllabi`, `syllabus_chapters`, `clos`, `clo_pi_links` | `SyllabusStatus`: `CONFIRMED`, `ARCHIVED`. `clos` gắn `measurement.defaultPassThreshold` $\in (0, 1]$. `clo_pi_links` gắn `(programVersionId, syllabusId, cloId, piId, weight)`. |
| Lớp & Sinh viên | `terms`, `course_sections`, `students`, `enrollments` | `enrollments` duy nhất `(sectionId, studentId)`; `students` gắn `programVersionId`, `cohort`, `facultyId`. |
| Đánh giá & Nhập điểm | `assessments`, `import_batches`, `import_row_errors`, `scores`, `assessment_clo_results` | `AssessmentStatus`: `DRAFT -> LOCKED -> SCORE_ENTERED`, có `cloWeights[]` và `items[].outcomeMappings[] { cloId, maxScore }`, khóa lạc quan `@Version`. `scores` có chỉ mục duy nhất `{ sectionId, assessmentId, itemId, cloId, studentId }`, `rawScore >= 0.0` (vắng/trống = `0.0`, bỏ `scores.status`). `assessment_clo_results` lưu mức đạt CLO theo từng bài, tính khi xác nhận nhập điểm (ADR 0024). |
| Đo lường & Báo cáo | `calculation_runs`, `student_results`, `aggregate_results`, `reports` | `ResultLevel`: `CLO`, `PI`, `PLO` (cấp bài kiểm tra nằm ở `assessment_clo_results`). Truy vết `StudentResult.inputs[]` → `assessment_clo_results.inputs[]` → `scores` → `import_batches` + `sourceRow`. |
| Tạm hoãn | `improvement_actions` | Có trong `doc/database_import.js`, chưa tạo `@Document`/module (F08 tạm hoãn). |
