# Sơ đồ thành phần (component) theo package thật

> **Cập nhật đối chiếu mã thực tế ngày 2026-12-26.** Gốc package: `com.hcmute.lms.lmsapi`. Kiến trúc theo **Layered Monolith (Package-by-Layer)** thống nhất với [`doc/coding-convention.md`](../coding-convention.md).

## 1. Sơ đồ phân tầng

```mermaid
flowchart TB
    client["Client (LMS-UI / HTTP)"]

    subgraph web["Tầng web (26 controllers)"]
        filter["filter<br/>CorrelationIdFilter, MustChangePasswordFilter"]
        config["config<br/>SecurityConfig, JwtConfig, MongoConfig,<br/>JacksonConfig, InitialAdminSeeder, ..."]
        controller["controller (26)<br/>tiền tố /api/v1"]
        exception["exception<br/>GlobalExceptionHandler, ErrorCode,<br/>AppException..."]
    end

    subgraph logic["Tầng nghiệp vụ"]
        service["service (34 interfaces)"]
        serviceimpl["service.impl<br/>Services, Helpers, Assemblers,<br/>Pure Engines (CourseClo, ProgramOutcome)"]
        exporter["exporter<br/>MatrixCsvExporter, MatrixExcelExporter,<br/>ReportExcelExporter, ExcelExportSupport"]
        validator["validator<br/>PasswordPolicyValidator, Utf8ByteLength"]
        util["util<br/>CsvUtils, XlsxCsvConverter, ScoreCsvParser,<br/>ObjectIdUtils, TermOrderingUtils, ..."]
    end

    subgraph data["Tầng dữ liệu"]
        repository["repository (32 interfaces)"]
        repositoryimpl["repository.impl (5)<br/>MongoTemplate custom queries"]
        document["document (38)<br/>27 collections + 11 embedded models"]
    end

    mapper["mapper (16 interfaces)"]
    mapperimpl["mapper.impl (16)"]
    dto["dto (10 sub-packages, 118 files)<br/>(0 phụ thuộc vào document)"]
    enums["enums (30)"]
    mongo[("MongoDB rs0")]

    client --> filter --> config --> controller
    controller --> service
    controller --> dto
    controller --> util
    serviceimpl -. "implements" .-> service
    serviceimpl --> repository
    serviceimpl --> mapper
    serviceimpl --> exporter
    serviceimpl --> validator
    serviceimpl --> util
    serviceimpl --> exception
    mapperimpl -. "implements" .-> mapper
    repositoryimpl -. "implements (custom)" .-> repository
    repository --> document
    repositoryimpl --> mongo
    repository --> mongo
    mapper --> dto
    mapper --> document
    config --> service
    config --> repository
    exception --> dto
    document --> enums
```

## 2. Tổng hợp package & lớp chính trong mã nguồn

| Package | Số file | Thành phần tiêu biểu |
|---|---|---|
| `controller` | 26 | `AuthController`, `UserController`, `FacultyController`, `ProgramController`, `ProgramVersionController`, `PloController`, `PiController`, `ProgramCourseController`, `CourseController`, `SyllabusController`, `SyllabusChapterController`, `CloController`, `CloPiLinkController`, `TermController`, `SectionController`, `SectionAlignmentController`, `EnrollmentController`, `StudentController`, `AssessmentController`, `ImportBatchController`, `CalculationController`, `ReportController`, `AnalyticsController`, `TraceController`, `CoverageNotificationController`, `AuditLogController` |
| `service` / `service.impl` | 34 / 79 | `CourseCloCalculationEngine`, `ProgramOutcomeCalculationEngine`, `PloCalculationEngine` & `LatestAttemptSelector` (động cơ thuần, không truy cập DB/HTTP), `CalculationPersistenceHelper`, `CalculationQueryHelper`, `CalculationScopeResolver`, `CalculationResponseAssembler`, `SyllabusDetailAssembler`, `AssessmentQueryAssembler`, `SectionQueryAssembler`, `ScopeAuthorizationServiceImpl` (Facade) + `CatalogScopeChecker` + `TeachingScopeChecker`, `AnalyticsDimensionBuilder` (4 Strategy builders + `AnalyticsMatrixSupport`), `ImportBatchConfirmProcessor`, `ScoreRowValidator`, các `*ImportParser` (`AssessmentImportParser`, `SyllabusImportParser`, `ProgramImportParser`) & `*ImportHelper` |
| `exporter` | 4 | `MatrixCsvExporter` (RFC 4180 + BOM + chống CWE-1236), `MatrixExcelExporter` (Apache POI 6.0.0 kèm biểu đồ gốc), `ReportExcelExporter`, `ExcelExportSupport` |
| `repository` / `repository.impl` | 32 / 5 | Spring Data `MongoRepository` + 5 hiện thực dùng `MongoTemplate` (audit log, thông báo thiếu liên kết CLO–PI, tham chiếu CTĐT, sinh viên, người dùng) |
| `document` | 38 | `@Document` cho các collection chính (`users`, `faculties`, `programs`, `program_versions`, `plos`, `pis`, `courses`, `program_courses`, `syllabi`, `syllabus_chapters`, `clos`, `clo_pi_links`, `assessments`, `terms`, `course_sections`, `students`, `enrollments`, `import_batches`, `import_row_errors`, `scores`, `assessment_clo_results`, `calculation_runs`, `student_results`, `aggregate_results`, `reports`, `notifications`, `audit_logs`) và các lớp nhúng |
| `mapper` / `mapper.impl` | 16 / 16 | Chuyển đổi Document ↔ DTO, làm sạch trường nhạy cảm trong `AuditLogMapperImpl` |
| `dto.*` (10 sub-packages) | 118 | `common` (6), `auth` (15), `program` (15), `syllabus` (21), `section` (19), `assessment` (15), `score` (10), `calculation` (10), `analytics` (4), `notification` (3) — tách biệt hoàn toàn khỏi `document` (0 DTO import `document.*`) |
| `enums`, `exception`, `validator`, `util`, `config`, `filter` | 30 / 7 / 3 / 13 / 7 / 2 | `Role` (`ADMIN`, `DEAN`, `VICE_DEAN`, `LECTURER`), `GlobalExceptionHandler` (`@RestControllerAdvice`), `CorrelationIdFilter`, `SecurityConfig`, `JwtConfig`, `MongoConfig` |

## 3. Ranh giới kiến trúc đã chuẩn hóa

- **Controller mỏng**: 100% controller chỉ nhận/trả DTO (`@Valid`) và gọi `service`; không trả `@Document`, không gọi `repository`, không chứa logic nghiệp vụ/kiểm tra khoa.
- **DTO độc lập**: 0 DTO import `com.hcmute.lms.lmsapi.document.*`.
- **Engine đo lường thuần**: Cả `CourseCloCalculationEngine` (Cấp 1–2) và `ProgramOutcomeCalculationEngine` (Cấp 3–4) đều thuần in-memory, không phụ thuộc HTTP, `Repository` hay `MongoTemplate`.
- **Phân quyền & Phạm vi (ADR 0017)**: 4 vai trò `ADMIN`, `DEAN`, `VICE_DEAN`, `LECTURER` kiểm tra tại `@PreAuthorize` và `ScopeAuthorizationServiceImpl` dựa trên `facultyId`, `courses.assignedLecturerIds`, `course_sections.lecturerIds`.
- **Phạm vi tạm hoãn**: F08 (`improvement_actions`) có trong `doc/database_import.js`, chưa có `@Document`/module.
