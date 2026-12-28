# Sơ đồ tuần tự (sequence) của các luồng chính trong mã nguồn

> **Cập nhật đối chiếu mã thực tế ngày 2026-12-26.** Các luồng dưới đây phản ánh đúng các lớp đang chạy trong `src/main/java`.

Quy ước mã lỗi (`ErrorCode`, `GlobalExceptionHandler`): `400 VALIDATION_ERROR`, `401 UNAUTHORIZED`, `403 FORBIDDEN`, `404 NOT_FOUND`, `409 CONFLICT`, `422 BUSINESS_RULE_VIOLATION`, `500 INTERNAL_ERROR`; thân lỗi là `ErrorResponse`.

## 1. Đăng nhập (Password / Google OAuth2) & Xác thực JWT (ADR 0003, 0016)

Căn cứ: `AuthController`, `AuthServiceImpl`, `GoogleIdTokenVerifierImpl`, `AuthSessionServiceImpl`, `JwtConfig`, `AuditServiceImpl`.

```mermaid
sequenceDiagram
    autonumber
    actor C as Client
    participant F as CorrelationIdFilter
    participant S as SecurityConfig
    participant AC as AuthController
    participant SVC as AuthServiceImpl
    participant G as GoogleIdTokenVerifierImpl
    participant UR as UserRepository
    participant JE as JwtEncoder (HS256)
    participant AU as AuditServiceImpl
    participant DB as MongoDB

    C->>F: POST /api/v1/auth/login hoặc /auth/google
    F->>S: gắn X-Correlation-Id vào MDC & header
    S->>AC: permitAll
    AC->>SVC: login(...) / loginWithGoogle(...)
    alt Google OAuth2
        SVC->>G: verify(idToken) bằng Google JWK công khai
        G-->>SVC: email đã xác thực
        SVC->>UR: findByEmail(...)
    else Username/Password
        SVC->>UR: findByUsername(...) + BCrypt.matches (có DUMMY_HASH chống timing attack)
    end
    SVC->>SVC: kiểm tra tài khoản ACTIVE
    SVC->>AU: record(LOGIN, users/userId, userId, ip)
    AU->>DB: insert audit_logs
    SVC->>JE: encode JWT (sub=userId, tokenVersion)
    SVC-->>C: 200 OK { accessToken, user: UserProfileResponse }
```

## 2. Import CTĐT / Đề cương không qua bước Verification (ADR 0022)

Căn cứ: `ProgramController`, `ProgramImportServiceImpl`, `SyllabusController`, `SyllabusImportServiceImpl`.

```mermaid
sequenceDiagram
    autonumber
    actor U as ADMIN / DEAN / VICE_DEAN
    participant CT as Controller
    participant SV as ProgramImportServiceImpl / SyllabusImportServiceImpl
    participant DB as MongoDB replica set rs0

    U->>CT: POST .../import/preview (CSV/XLSX)
    CT->>SV: preview(...) (stateless, không ghi DB)
    SV-->>U: 200 PreviewResponse (lỗi từng dòng nếu có)
    U->>CT: POST .../import (CSV/XLSX)
    CT->>SV: import(...) (@Transactional)
    SV->>SV: Kiểm tra passThreshold in (0, 1], tổng trọng số PI->PLO = 1.0
    SV->>DB: Lưu dữ liệu ACTIVE / CONFIRMED trong 1 transaction
    SV-->>U: 200 ImportResultResponse
```

## 3. Giảng viên tự khóa / mở khóa ma trận & Nhập điểm CLO (F04 & F05b, ADR 0014)

Căn cứ: `AssessmentController`, `AssessmentServiceImpl`, `ImportBatchController`, `ImportBatchServiceImpl`, `ImportBatchConfirmProcessor`, `ScoreRowValidator`.

```mermaid
sequenceDiagram
    autonumber
    actor GV as LECTURER (phụ trách lớp)
    participant AC as AssessmentController / ImportBatchController
    participant AS as AssessmentServiceImpl
    participant IB as ImportBatchServiceImpl
    participant CP as ImportBatchConfirmProcessor
    participant AU as AuditServiceImpl
    participant DB as MongoDB replica set rs0

    GV->>AC: POST /api/v1/assessments/{id}/lock
    AC->>AS: lock(id, actorId)
    AS->>AS: kiểm tra DRAFT, có items[], tổng cloWeights hợp lệ
    AS->>DB: save(status = LOCKED)
    AS->>AU: record(ASSESSMENT_LOCK, before={status:DRAFT}, after=saved)

    GV->>AC: POST /sections/{s}/assessments/{a}/import-batches (CSV/XLSX)
    AC->>IB: createBatch(...) (lý do bắt buộc nếu OVERWRITE)
    IB->>DB: lưu tệp gốc và import_batches (UPLOADED)

    GV->>AC: POST /import-batches/{id}/validate
    AC->>IB: validateBatch(id)
    IB->>IB: ScoreRowValidator (ô trống/vắng = 0.0, score <= maxScore)
    IB->>DB: import_batches (VALIDATED / HAS_ERRORS) & import_row_errors

    GV->>AC: GET /import-batches/{id}/attainment-preview
    AC->>IB: previewAttainment(id)
    IB->>DB: đọc điểm đang lưu, ghi danh, CLO (không ghi)
    IB-->>GV: mức đạt CLO dự kiến, chưa lưu (ADR 0028)

    GV->>AC: POST /import-batches/{id}/confirm
    AC->>IB: confirmBatch(id) (@Transactional)
    IB->>IB: kiểm tra lại trạng thái và toàn bộ dòng
    IB->>CP: confirm(...)
    CP->>DB: batch -> CONFIRMED, ghi scores (unique section+assessment+item+clo+student)
    CP->>DB: assessment -> SCORE_ENTERED, tính lại assessment_clo_results (ADR 0024)
    CP->>AU: record(IMPORT_CONFIRM, thêm SCORE_UPDATE khi ghi đè)
    CP->>DB: đánh dấu isStale cho các lượt tính bị ảnh hưởng
    CP-->>GV: 200 Batch CONFIRMED
```

## 4. Chạy đo lường 4 cấp độ (F06 — Pure Engines + Persistence Helper, ADR 0021)

Căn cứ: `CalculationController`, `CalculationServiceImpl`, `CourseCloCalculationEngine`, `ProgramOutcomeCalculationEngine`, `CalculationPersistenceHelper`.

```mermaid
sequenceDiagram
    autonumber
    actor U as ADMIN / DEAN / VICE_DEAN / LECTURER
    participant CC as CalculationController
    participant CS as CalculationServiceImpl
    participant E12 as CourseCloCalculationEngine (Pure)
    participant PH as CalculationPersistenceHelper
    participant E34 as ProgramOutcomeCalculationEngine (Pure)
    participant AU as AuditServiceImpl
    participant DB as MongoDB

    U->>CC: POST /api/v1/calculation-runs
    CC->>CS: triggerCalculation(request, actorId)
    CS->>DB: Tạo calculation_runs (PROCESSING), từ chối 422 nếu lockKey đang chạy
    Note over CS: Phần tính chạy ở luồng nền
    CS->>DB: Tải sections, enrollments, assessments, assessment_clo_results, clos, terms
    CS->>E12: computeLevel2CourseClo(...)
    E12-->>CS: Kết quả cấp CLO
    loop Theo từng programVersionId
        CS->>PH: loadProgramCalculationInputs(pvId, sectionCloResults)
        PH->>DB: Tải pis, plos, clo_pi_links, clo->courseId
        CS->>E34: computeProgramLevels(...) (PI theo lần học gần nhất + PLO chuẩn hóa §4.5)
    end
    CS->>PH: bulkInsertInBatches(studentResults, aggregateResults)
    PH->>DB: Bulk insert vào student_results & aggregate_results
    CS->>AU: record(RUN_CALCULATION)
    alt Xong trong app.calculation.sync-wait-ms
        CS-->>U: 201 CalculationRunResponse (SUCCESS / FAILED)
    else Chưa xong
        CS-->>U: 202 CalculationRunResponse (PROCESSING)
    end
```

Lỗi trong lúc tính (ví dụ thiếu `passThreshold`) không trả 422: lượt tính chuyển sang `FAILED` kèm `errorMessage`.
