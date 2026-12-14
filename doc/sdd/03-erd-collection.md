# Sơ đồ ERD / collection theo mã nguồn hiện tại

> **Cập nhật đối chiếu mã thực tế ngày 2026-12-14.** Phản ánh đầy đủ các collection đang có `@Document` trong `src/main/java/com/hcmute/lms/lmsapi/document/` và `doc/database_import.js` (CSDL v0.7 + `faculties` + `syllabus_chapters`, đã bỏ `verification` theo ADR 0022 và dùng 4 vai trò theo ADR 0017). MongoDB không có khóa ngoại: tầng service kiểm tra toàn vẹn tham chiếu trước khi ghi.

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
    program_versions ||--o{ course_pi_contributions : "programVersionId"
    courses ||--o{ course_pi_contributions : "courseId"
    pis ||--o{ course_pi_contributions : "piId"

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

    calculation_runs ||--o{ student_results : "runId"
    calculation_runs ||--o{ aggregate_results : "runId"
    calculation_runs ||--o{ reports : "runId"
    users ||--o{ audit_logs : "userId"
```

## 2. Danh mục collection đang có `@Document` trong `src/main`

| Nhóm | Collection (`@Document`) | Ghi chú thiết kế |
|---|---|---|
| Hệ thống & Phân quyền | `users`, `faculties`, `audit_logs` | `users` lưu `roles` (`ADMIN`, `DEAN`, `VICE_DEAN`, `LECTURER`), `facultyId`, `tokenVersion`; bỏ `roleAssignments` & `DEPARTMENT_HEAD`/`PROGRAM_MANAGER`/`QA` (ADR 0017). `audit_logs` ghi trước/sau với `AuditEntity`. |
| CTĐT & Chuẩn đầu ra | `programs`, `program_versions`, `plos`, `pis`, `courses`, `program_courses`, `course_pi_contributions` | `ProgramVersionStatus`: `ACTIVE`, `ARCHIVED`. `plos`/`pis` có `passThreshold` $\in (0, 1]$, `pis` có `weight` (tổng mỗi PLO = 1.0). Đã bỏ trường `verification` (ADR 0022). |
| Đề cương & CLO | `syllabi`, `syllabus_chapters`, `clos`, `clo_pi_links` | `SyllabusStatus`: `CONFIRMED`, `ARCHIVED`. `clos` gắn `measurement.defaultPassThreshold` $\in (0, 1]$. `clo_pi_links` gắn `(programVersionId, syllabusId, cloId, piId, weight)`. |
| Lớp & Sinh viên | `terms`, `course_sections`, `students`, `enrollments` | `enrollments` duy nhất `(sectionId, studentId)`; `students` gắn `programVersionId`, `cohort`, `facultyId`. |
| Đánh giá & Nhập điểm | `assessments`, `import_batches`, `import_row_errors`, `scores` | `AssessmentStatus`: `DRAFT -> LOCKED -> SCORE_ENTERED`, có `cloWeights[]` và `items[].outcomeMappings[] { cloId, maxScore }`, khóa lạc quan `@Version`. `scores` có chỉ mục duy nhất `{ sectionId, assessmentId, itemId, cloId, studentId }`, `rawScore >= 0.0` (vắng/trống = `0.0`, bỏ `scores.status`). |
| Đo lường & Báo cáo | `calculation_runs`, `student_results`, `aggregate_results`, `reports` | `ResultLevel`: `ASSESSMENT_CLO`, `CLO`, `PI`, `PLO`. Truy vết `StudentResult.inputs[]` → `scores` → `import_batches` + `sourceRow`. |
| Tạm hoãn | `improvement_actions` | Có trong `doc/database_import.js`, chưa tạo `@Document`/module (F08 tạm hoãn). |
