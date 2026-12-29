# Kế hoạch kiểm thử và bảng truy vết AC ↔ test (dự thảo)

> **DỰ THẢO do AI soạn, chờ hai sinh viên đọc, sửa và viết lại bằng lời của mình.** Đối chiếu mã ngày **2026-12-26**.
> Tài liệu này **không chứa số coverage hay số test pass/fail**: chỗ cần số được ghi "chưa đo" và chỉ rõ cách đo. Tuyên bố
> về mã được kiểm bằng cách đọc `src/test/java`, `src/main/java`, `pom.xml`, `.github/workflows/ci.yml`; **chưa chạy**
> `./mvnw verify` trong phiên cập nhật này. Acceptance criteria (AC) lấy từ `doc/plan/`, là bản nháp chưa ký.

Liên quan: [`doc/plan/README.md`](plan/README.md) (§7 Definition of Done), [`.claude/rules/04-testing-and-cicd.md`](../.claude/rules/04-testing-and-cicd.md),
[`doc/srs/README.md`](srs/README.md) (mục lục US → AC), [`doc/srs/nfr-de-xuat.md`](srs/nfr-de-xuat.md) (NFR đề xuất),
[`doc/coding-convention.md`](coding-convention.md) §4.

## 1. Mục tiêu và phạm vi

- Mục tiêu: chứng minh các chức năng đã có mã đáp ứng AC; liệt kê rõ AC chưa có test (khoảng trống) để sinh viên xử lý.
- Trong phạm vi: nền tảng chung và F01–F07. Kiểm thử giao diện và E2E nằm ở `LMS-UI`.
- F08 (cải tiến) tạm hoãn, chưa có mã nên không có test.
- Ngoài phạm vi: nội dung đề thi, bài làm của sinh viên, ML (đều ngoài phạm vi đề tài, `CLAUDE.md` quy tắc 1).

## 2. Chỉ tiêu cần đạt (lấy từ rule 04; là **mục tiêu**, chưa phải kết quả)

| Chỉ số | Mục tiêu (Mức 5) | Hiện có |
|---|---|---|
| Số tầng kiểm thử | ≥ 4 trong 5 tầng (mục 3) | Có mã test cho unit, integration, API, E2E (`LMS-UI`); phi chức năng mới có một ca hiệu năng |
| Coverage dòng lệnh mô-đun lõi | ≥ 70%, có báo cáo | Cổng JaCoCo chặn build (mục 4); số đo đọc từ artifact `jacoco-report`, không ghi ở đây |
| Tỷ lệ test tự động hóa | ≥ 70% | Chưa có danh sách test thủ công để so, nên chưa tính được |
| Test pass ở lần chạy CI cuối | 100% | Đọc từ lần chạy CI, không ghi ở đây |
| Defect Critical/Blocker còn tồn | 0 | Chưa có danh sách defect (mục 7) |
| Chặng pipeline / build xanh / deploy / commit→staging | ≥ 6 / ≥ 90% / ≥ 10 lần / ≤ 15 phút | Workflow có 6 chặng; các chỉ số còn lại chưa đo, staging chưa bật |

## 3. Chiến lược 5 tầng

| Tầng | Mục đích | Công cụ | Hiện trạng (đã đọc mã) |
|---|---|---|---|
| 1. Unit | Kiểm một lớp/hàm, mock phụ thuộc | JUnit 5, Mockito | **Có**: service, engine đo lường (`CourseCloCalculationEngineTest`, `ProgramOutcomeCalculationEngineTest`), mapper, validator, util, filter, handler lỗi |
| 2. Integration | Kiểm nhiều thành phần với MongoDB thật chạy **replica set** | `@SpringBootTest` + MongoDB 8.0 `rs0` bằng Docker (ADR 0002 chọn cách này thay Testcontainers) | **Có**: `TransactionRollbackIntegrationTest`, `ImportConfirmRollbackIntegrationTest`, `TransactionRollbackOnDuplicateKeyIntegrationTest`… |
| 3. API | Kiểm hợp đồng HTTP: mã trạng thái, JSON lỗi, phân quyền, validation | `MockMvc` + `springSecurity()`, trên MongoDB thật | **Có**: các lớp `*IntegrationTest` trong `controller/` |
| 4. E2E / UI | Kiểm luồng người dùng qua giao diện | Vitest (unit/component), Playwright (E2E) | **Có** trong `LMS-UI`: `*.spec.ts` và `e2e/` (đăng nhập, thông báo, định tuyến) |
| 5. Phi chức năng | Hiệu năng, bảo mật, độ tin cậy theo NFR | Test Java, Trivy, gitleaks | **Một phần**: `ImportBatchPerformanceIntegrationTest` (5.000 dòng, ngưỡng 10 s là đề xuất); quét bảo mật trong CI. Chưa có k6/JMeter; mục tiêu ở [`doc/srs/nfr-de-xuat.md`](srs/nfr-de-xuat.md) |

Tầng 2 và 3 đều dùng Spring context và MongoDB thật, nên có thể gộp là "integration/API" khi viết báo cáo.

## 4. Công cụ (đối chiếu `pom.xml` và `.github/workflows/ci.yml`)

| Công cụ | Trạng thái |
|---|---|
| JUnit 5, Mockito, Spring Boot Test, Spring Security Test | Có, qua các starter `*-test` |
| Maven Surefire | Có; truyền `app.security.jwt.*` và `INITIAL_ADMIN_*` rỗng cho test |
| JaCoCo | Có; `check` ở pha `verify`, ngưỡng ≥ 70% dòng cho toàn bộ và từng package (`service/impl`, `controller`, `filter`, `config`, `validator`, `exporter`, `util`, `exception`, `mapper/impl`), `haltOnFailure=true` nên không đạt thì build lỗi |
| Spotless, SpotBugs, PMD CPD | Có, gắn vào `verify` và job `lint`; Sonar chỉ chạy khi có `SONAR_TOKEN` |
| gitleaks, Trivy (phụ thuộc và image) | Có trong CI |
| GitHub Actions | Có workflow CI 6 chặng, xem [`doc/sdd/05-deployment.md`](sdd/05-deployment.md); báo cáo coverage là artifact `jacoco-report` |
| MongoDB 8.0 replica set `rs0` cho test | CI khởi động `mongo:8.0` và nạp `doc/database_import.js`; máy dev dùng image `docker/mongo` |
| Testcontainers | Không dùng (ADR 0002) |
| k6/JMeter | Chưa có |

Cách chạy cục bộ: bật MongoDB replica set bằng image `docker/mongo`, rồi `./mvnw verify`. Lưu ý
`src/test/resources/application.properties` mặc định trỏ cổng **27018** (ghi đè bằng biến `MONGODB_URI`), khác cổng
27017 mặc định của ứng dụng. Báo cáo JaCoCo sinh ra ở `target/site/jacoco/`.

## 5. Dữ liệu test

- Dữ liệu giả, **không dùng dữ liệu thật** của sinh viên/điểm/giảng viên (rule 02, 04). Fixture tạo bằng mã, dùng hậu tố
  ngẫu nhiên để tránh đụng nhau.
- Test tích hợp mặc định ghi vào CSDL tên `learning_outcomes` ở cổng 27018. `testsupport/MongoTestDataCleanupListener` xóa các bản ghi
  do từng phương thức test chèn vào. Vẫn nên dùng container MongoDB riêng cho test, không trỏ vào CSDL có dữ liệu cần giữ.
- `database_import.js` chỉ dựng schema, không nạp dữ liệu; test tự tạo mọi dữ liệu cần dùng.
- Số dùng trong tài liệu nghiệp vụ (40/60, 60%, 72%, 20/40/40, 45 ghi danh/40 đủ dữ liệu) **chỉ là ví dụ minh họa**; khi viết
  test đo lường, giá trị kỳ vọng phải tính tay độc lập và ghi cách tính.
- Ca âm và ca biên bắt buộc cho miền này: điểm > `maxScore` của `(itemId, cloId)`; ô trống/vắng = `0.0` (ADR 0014); trùng
  `(sectionId, assessmentId, itemId, cloId, studentId)`; trùng `cloId` trong cùng một câu hỏi; `maxScore <= 0`; tệp trống/sai
  cột/trùng checksum; thiếu `passThreshold`; sinh viên học lại (ADR 0021); người dùng ngoài phạm vi
  bị từ chối; mở khóa ma trận (`unlock`) khi đã có điểm bị chặn (409).

## 6. Tiêu chí vào / ra

### 6.1 Tiêu chí vào (bắt đầu kiểm thử một story)
1. AC của story đã viết và người còn lại đã đọc (plan README §7 mục 1).
2. Mã build được (`./mvnw -B verify` không lỗi biên dịch); MongoDB replica set sẵn sàng.
3. Dữ liệu test và biến môi trường cần thiết có sẵn (mục 5).

### 6.2 Tiêu chí ra (đóng một story / một PR)
1. Mỗi AC có ít nhất một test gắn mã AC; có ca thuận, ca âm, ca biên.
2. `./mvnw verify` xanh; báo đúng output (số test pass/fail/skip). Không `@Disabled`, không nới assertion.
3. Báo cáo coverage mô-đun lõi có thể xem được và ≥ 70% **khi đã đo** (chưa đo thì ghi "chưa đo").
4. 0 defect Critical/Blocker mở liên quan story.
5. Bảng truy vết (mục 8) cập nhật cùng PR.

### 6.3 Trạng thái lần chạy gần nhất
Tài liệu này không ghi kết quả chạy hiện tại; đọc từ lần chạy CI hoặc `./mvnw verify` mới nhất. Lần chạy CI đầu tiên
(2026-11-02) được ghi ở [ADR 0006](adr/0006-ci-cd-va-staging.md) §5.

Thống kê tĩnh ngày 2026-12-26 (đếm bằng `find`/`grep`, **không phải kết quả chạy**): 128 lớp `*Test.java`, 2 lớp `*IT.java`,
967 chú thích `@Test`/`@ParameterizedTest` (mỗi `@ParameterizedTest` nở thành nhiều ca khi chạy). Không thấy `@Disabled`.

## 7. Quản lý lỗi (defect)

- **Mỗi lỗi là một issue GitHub** (`UTE-LMS/LMS-API` hoặc `UTE-LMS/LMS-UI` tùy nơi lỗi), nhãn mức độ:
  - **Critical**: sai nghiệp vụ lõi (tính sai kết quả, nhập điểm sai, phân quyền hở, mất/lộ dữ liệu) hoặc hệ thống không dùng được.
  - **Major**: chức năng cam kết không chạy đúng AC nhưng có cách tránh, hoặc lỗi bảo mật mức trung bình.
  - **Minor**: lỗi giao diện/thông báo/định dạng, không ảnh hưởng kết quả nghiệp vụ.
- Nội dung issue: bước tái hiện, kết quả thực tế, kết quả mong đợi, môi trường (commit, nhánh), AC liên quan, trạng thái
  (Mở → Đang sửa → Đã sửa chờ kiểm lại → Đóng).
- **Mỗi lỗi sửa kèm một regression test** gắn mã AC (hoặc mã issue) và commit tham chiếu issue (`Fixes #n` hoặc `Refs #n`).
  Không đóng issue Critical khi chưa có test chứng minh.
- Danh sách defect khi nộp hồ sơ lấy từ issue tracker (Rubric mục 8 #8). **Hiện chưa có danh sách defect nào được
  tổng hợp trong tài liệu này.** Lỗi/ảo giác của chính AI ghi riêng ở `logsAI/ai-usage-log.md`.

## 8. Bảng truy vết AC ↔ test

### 8.1 Cách đọc

- Cột "Test" ghi `Lớp#phương thức` trong `src/test/java/com/hcmute/lms/lmsapi/…`; phương thức có thể nằm trong lớp `@Nested`.
- Trạng thái: **Có** = có test kiểm đúng ý AC; **Một phần** = thiếu một vế của AC (ghi rõ vế nào); **Khoảng trống** = không
  thấy test nào; **Đã bỏ** = AC không còn áp dụng do quyết định thiết kế (kèm số ADR). Đây là đánh giá khi đọc tên và nội dung
  test, **không phải** kết quả chạy.
- Quy ước gắn mã AC (`@DisplayName("US-xx/AC-y: …")`) mới áp dụng ở một phần lớp test; các dòng còn lại ghép tay nên có thể sai.

### 8.2 Nền tảng chung (`doc/plan/00-nen-tang-chung.md`)

| AC | Test | Trạng thái | Ghi chú |
|---|---|---|---|
| US-40/AC-1 (400, `VALIDATION_ERROR`, `fieldErrors`) | `GlobalExceptionHandlerTest#shouldHandleMethodArgumentNotValid`, `#shouldHandleMalformedJsonBody`, `#shouldHandleInvalidObjectIdPathVariable`; `ErrorCodeAndResponseChallengerTest#testErrorResponseSerializationWithPopulatedFieldErrors`; `UserIntegrationTest#pageNegative_Returns400` | Có | Cả mức handler (unit) và HTTP thật |
| US-40/AC-2 (422, `BUSINESS_RULE_VIOLATION`) | `GlobalExceptionHandlerTest#shouldHandleBusinessRuleViolationException`, `#shouldHandleMongoWriteExceptionCode121`; `UserIntegrationTest#adminSelfLock_Returns422` | Có | |
| US-40/AC-3 (409, `CONFLICT`) | `GlobalExceptionHandlerTest#shouldHandleDuplicateKeyException`, `#shouldHandleOptimisticLockingFailure`; `UserIntegrationTest#createUser_DuplicateUsername_Returns409`; `ProgramIntegrationTest#programAndVersionFlow` (trùng mã CTĐT) | Có | |
| US-40/AC-4 (500, không lộ stack trace) | `GlobalExceptionHandlerTest#shouldHandleNullPointerExceptionSecurely`, `#shouldHandleRuntimeExceptionSecurely`, `#shouldFallbackDataIntegrityUnknownTo500` | Một phần | G-09 |
| US-39/AC-1 (`/actuator/health`: `UP` khi Mongo nối được, `DOWN` khi không) | `ActuatorHealthTest#healthEndpointShouldBePermittedWithoutAuthentication` | Một phần | G-07 |
| US-39/AC-2 (rollback cùng `audit_logs`) | `ImportConfirmRollbackIntegrationTest#us24_ac2_failureAtTheLastStepRollsEverythingBack`; `TransactionRollbackOnDuplicateKeyIntegrationTest#duplicateKeyRollsBackEarlierWritesAndAudit`; `TransactionRollbackIntegrationTest#testTransactionalRollbackWhenExceptionThrown` | Có | Lớp đầu kiểm trên nghiệp vụ thật (xác nhận nhập điểm) |
| _(không có AC)_ correlationId / MDC | `CorrelationIdFilterTest` | Có test, thiếu AC | |
| _(không có AC)_ che dữ liệu nhạy cảm trong audit | `AuditLogMapperUnitTest`, `AuditServiceUnitTest` | Có test, thiếu AC | |

### 8.3 F01 — Người dùng và phân quyền (`doc/plan/F01-nguoi-dung-phan-quyen.md`)

Các AC gốc viết theo mô hình vai trò cũ; mã hiện dùng 4 vai trò và phạm vi theo khoa (ADR 0017).

| AC | Test | Trạng thái | Ghi chú |
|---|---|---|---|
| US-01/AC-1 (đăng nhập → JWT, audit `LOGIN`) | `AuthIntegrationTest#login_Success`; `TimingAttackDefenseTest#login_Success_GeneratesJwtAndRecordsAudit` | Có | |
| US-01/AC-2 (sai mật khẩu/không tồn tại → 401 chung; hash giả) | `AuthIntegrationTest#login_NonExistentUser_Returns401`, `#login_WrongPassword_Returns401`; `TimingAttackDefenseTest#login_NonExistentUser_MustCallPasswordEncoderWithDummyHash`; `AuthTimingAndRevocationEmpiricalChallengeTest#challengeTimingAttack_ResponseParityAcrossAllFailureModes` | Có | Có ca đo độ trễ thực, xem mục 9 |
| US-01/AC-3 (tài khoản `LOCKED` → 401 chung) | `AuthIntegrationTest#login_LockedUser_Returns401WithGenericMessage`; `TimingAttackDefenseTest#login_LockedUser_ThrowsBadCredentialsWithGenericMessage` | Có | |
| US-01/AC-4 (`passwordHash` không lộ ở phản hồi, log) | `ApiContractIntegrationTest#f01ResponsesDoNotLeakSecrets`; `UserApiBoundaryIntegrationTest#logsNeverContainPasswordOrHash`; `AuditLogMapperUnitTest` | Có | |
| US-01/AC-5 (logout/khóa → tăng `tokenVersion`, token cũ 401 vĩnh viễn) | `AuthIntegrationTest#logout_Success_IncrementsTokenVersion_AndInvalidatesToken`; `UserIntegrationTest#lockAccount_InvalidatesTokenImmediately_AndPermanently`; `UserRepositoryCustomConcurrencyChallengerTest`; `AuthSessionServiceImplTest#validateUserSession_TokenVersionMismatch_ThrowsException` | Có | |
| US-01/AC-6 (`BearerTokenResolver` bỏ qua endpoint permitAll) | `BearerTokenResolverAndSecurityChallengerTest`; `AuthIntegrationTest#login_WithExpiredOrInvalidBearerTokenInHeader_ShouldSucceed`, `#permitAllEndpoints_AccessibleWithoutToken`, `#protectedActuatorEndpoint_RequiresAuthentication` | Có | |
| US-02/AC-1 (ADMIN tạo user, ≥ 1 vai trò, BCrypt, 8–72 byte, chuẩn hóa) | `UserIntegrationTest#createUser_Success`; `UserServiceImplTest#shouldCreateUserSuccessfully`; `UserApiBoundaryIntegrationTest#createUserValidation`, `#passwordByteBoundaries`, `#usernameAndEmailAreLowercased`; `PasswordPolicyValidatorTest` | Có | |
| US-02/AC-2 (trùng username/email → 409) | `UserIntegrationTest#createUser_DuplicateUsername_Returns409`, `#createUser_DuplicateEmail_Returns409`; `UserServiceImplTest#shouldRejectDuplicateUsername`, `#shouldRejectDuplicateEmail` | Có | |
| US-02/AC-3 (phạm vi tham chiếu không tồn tại → 422) | `UserServiceImplTest#shouldRejectInvalidMissingOrInactiveFaculty`, `#shouldRejectFacultyScopedRoleWithoutFacultyId` | Có | Phạm vi nay là `facultyId` (ADR 0017) |
| US-02/AC-4 (không phải ADMIN → 403) | `UserApiBoundaryIntegrationTest#nonAdminRolesAreForbiddenOnUserManagement`; `UserIntegrationTest#nonAdmin_GetUsers_Returns403`, `#nonAdmin_CreateUser_Returns403` | Có | |
| US-02/AC-5 (chặn tự khóa/tự hạ quyền/ADMIN cuối → 422) | `UserIntegrationTest#adminSelfLock_Returns422`, `#adminSelfDemotion_Returns422`; `AdminGuardsEmpiricalChallengeTest`; `UserServiceImplTest#shouldRejectLockingLastActiveAdmin`, `#shouldRejectDemotingLastActiveAdmin` | Có | Test tuần tự; rủi ro đồng thời được chấp nhận (ADR 0003, TD-13) |
| US-02/AC-6 (phân trang, 400 khi sai biên) | `UserIntegrationTest#pageNegative_Returns400`, `#sizeZero_Returns400`, `#sizeExceeding100_Returns400`, `#validPagination_Returns200WithEnvelope`; `PageableValidationUtilsTest` | Có | |
| US-03/AC-1 (LECTURER chỉ thao tác lớp phụ trách, lớp khác 403) | `SectionIntegrationTest#us19_ac4_lecturerSeesOnlyOwnSections`; `EnrollmentIntegrationTest#readAccessIsScopedToTheSection`; `ScopeAuthorizationServiceImplTest#sectionWriteAssessmentLockAndImportBatchPermissions` | Có | |
| US-03/AC-2 (mọi endpoint trừ permitAll → 401 khi chưa xác thực) | `UserApiBoundaryIntegrationTest#everyProtectedEndpointRejectsAnonymous`; `PublicHomepageCatalogIntegrationTest#protectedEndpointsStillRequireAuthentication`; `ProgramApiIntegrationTest#anonymousIsUnauthorized` | Một phần | Kiểm theo nhóm endpoint, G-12. Danh mục CTĐT cho phép đọc công khai |
| US-03/AC-3, AC-4 (ma trận vai trò × phạm vi × READ/WRITE) | `ScopeAuthorizationServiceImplTest`; `AssessmentScopeAuthorizationTest`; `ImportBatchScopeAuthorizationTest`; `FacultyAndDecentralizedRbacIntegrationTest` | Có | Theo 4 vai trò của ADR 0017 |
| US-03/AC-5 (đổi vai trò/phạm vi có hiệu lực ngay với token cũ) | `UserServiceImplTest#shouldRevokeTokensWhenFacultyChanges`; `FacultyAndDecentralizedRbacIntegrationTest#adminManagesFacultiesAndEnforcesOnePmPerFacultyAndTokenInvalidation` | Có | Đổi khoa thì thu hồi token cũ |
| US-04/AC-1..5 (API xem nhật ký: phân trang, lọc, phân quyền, không lộ secret, 400) | `AuditLogApiIntegrationTest` (mã AC trong `@DisplayName`); `AuditLogQueryServiceImplTest`; `AuditLogMapperUnitTest#testToResponseSanitizesOnRead` | Có | |

### 8.4 F02 — CTĐT, PLO, PI (`doc/plan/F02-ctdt-plo-pi.md`)

PLO/PI chỉ đọc qua API; dữ liệu vào bằng import tệp (ADR 0014), nên các AC tạo/sửa/xóa từng PLO/PI được kiểm ở bước import.

| AC | Test | Trạng thái | Ghi chú |
|---|---|---|---|
| US-05/AC-1 (tạo phiên bản mới) | `ProgramAndSyllabusImportIntegrationTest#fullImportConfirmAndReadOnlyFlow`; `ProgramVersionServiceImplTest#create_success_defaultsActive` | Có | Trạng thái ban đầu là `ACTIVE`, không còn `DRAFT` (ADR 0022) |
| US-05/AC-2 (trùng `(programId, version)` → 409) | `ProgramVersionServiceImplTest#create_duplicateVersion_conflict` | Một phần | Chỉ unit, G-03 |
| US-05/AC-3 (`programId` không tồn tại → 422) | `ProgramVersionServiceImplTest#create_programMissing_businessRule` | Một phần | Chỉ unit, G-03 |
| US-05/AC-4 (chỉ `ACTIVE → ARCHIVED`, ngược → 422) | `ProgramVersionServiceImplTest#updateStatus_activeToArchived_success`, `#updateStatus_archivedToActive_businessRule`; `ProgramIntegrationTest#programAndVersionFlow` | Có | |
| US-06/AC-1 (mã PLO/PI đúng mẫu) | `F02ValidationTest#ploCode_valid`, `#ploCode_invalid`, `#piCode_valid`, `#piCode_invalid` | Một phần | Kiểm trên DTO |
| US-06/AC-2 (PI phải thuộc PLO của phiên bản) | `ProgramImportServiceImplTest#importProgramValidationErrors` | Có | Kiểm khi import |
| US-06/AC-3 (`capabilityLevelRaw` ngoài 1–6) | `F02ValidationTest#capabilityLevel_valid`, `#capabilityLevel_invalid` | Một phần | Kiểm trên DTO, G-04 |
| US-06/AC-4 (sắp theo `displayOrder`) | — | Đã bỏ | Trường `displayOrder` không còn trong mã |
| US-06/AC-5 (không `contentOriginal` vẫn hợp lệ) | — | Khoảng trống | Vế `verification` đã bỏ (ADR 0022) |
| US-07/AC-1..4 (ma trận I/R/M) | — | Đã bỏ | ADR 0012; liên kết PI – học phần nay là `pis.courseIds` tự điền khi import CLO–PI (ADR 0030, thay thế ADR 0026), kiểm ở `PiServiceImplTest#getPis_enrichesCourseIdsAndCourseSummaries`, `CloPiLinkServiceImplTest#previewAndImportLinks_ReplacesOnlySelectedProgramVersion` |
| US-08/AC-1..3 (xác nhận nội dung) | — | Đã bỏ | ADR 0022 |
| (ngoài AC) PLO/PI không sửa được qua service | `PloServiceImplTest#create_activeOrArchived_locked`, `#update_activeOrArchived_locked`, `#delete_activeOrArchived_locked`; `PiServiceImplTest#create_activeOrArchived_locked` | Có test, thiếu AC | |
| (ngoài AC) quyền đọc/ghi `programs` và import theo vai trò, khoa | `ProgramApiIntegrationTest#readAllWriteOnlyAdminAndFacultyManagers`; `ProgramIntegrationTest#programAndVersionFlow`; `ProgramAndSyllabusImportIntegrationTest`; `ScopeAuthorizationServiceImplTest#programManagementPermissions` | Có test, thiếu AC | ADR 0017 |

### 8.5 F03–F08

| Feature | Story | Trạng thái kiểm thử |
|---|---|---|
| F03 Học phần, đề cương, CLO | US-09…12 | Có mã và test, xem §8.5d |
| F04 Bài đánh giá, khóa ma trận | US-15, NEW-01 | Có mã và test, xem §8.5b |
| F05a Học kỳ, lớp, sinh viên | US-18…20 | Có mã và test, xem §8.5a |
| F05b Nhập điểm | US-21…25 | Có mã và test, xem §8.5c |
| F06 Đo lường CLO → PI → PLO | US-26…30 | Có mã và test, xem §8.5e |
| F07 Báo cáo, truy vết | US-31…36 | Có mã và test, xem §8.5e |
| F08 Cải tiến | US-37, 38, NEW-02 | Tạm hoãn: `improvement_actions` có trong `database_import.js`, chưa có `@Document`/module, chưa có test |

#### 8.5a F05a (học kỳ, lớp học phần, sinh viên, ghi danh): AC ↔ test

Viết tắt: `SIT` = `SectionIntegrationTest`, `EIT` = `EnrollmentIntegrationTest`, `IIT` = `EnrollmentImportIntegrationTest`,
`SSIT` = `SectionServiceImplTest`, `ESIT` = `EnrollmentServiceImplTest`, `CSV` = `EnrollmentCsvParserTest`.

| AC | Test | Mức |
|---|---|---|
| US-18 (học kỳ: tạo năm học 3 học kỳ, đóng/mở, xóa; ADR 0018) | `TermIntegrationTest`; `TermServiceImplTest`; `TermValidationTest` | Có |
| US-19/AC-1 (tạo lớp thành công, OPEN, sĩ số 0) | `SIT#us19_ac1_createSection`, `#us19_ac1_duplicateLecturersAreDeduplicated`; `SSIT#createSection_success` | Có |
| US-19/AC-2 (đề cương sai học phần/chưa CONFIRMED, học kỳ/giảng viên/học phần không tồn tại → 422) | `SIT#us19_ac2_syllabusMustMatchCourseAndBeConfirmed`, `#us19_ac2_unknownReferences`, `#us19_ac2_lecturerMustBeActiveLecturer`, `#us19_ac2_termMustBeOpen`; `SSIT#createSection_syllabusRules`, `#createSection_termRules`, `#createSection_lecturerRules`, `#createSection_unknownCourse` | Có |
| US-19/AC-3 (trùng mã → 409; sai định dạng → 400) | `SIT#us19_ac3_duplicateCodeAndValidation`; `SSIT#createSection_duplicateCode`, `#createSection_duplicateKeyRace` | Có |
| US-19/AC-4 (giảng viên chỉ thấy lớp mình) | `SIT#us19_ac4_lecturerSeesOnlyOwnSections`, `#us19_updateLecturers`, `#rbac_writeScope`; `SSIT#getSections_filtersByAuthorization` | Có |
| (ngoài AC) khóa lớp và mở lại có lý do | `SIT#us19_statusTransitions`; `SSIT#updateStatus_reopenLockedNeedsReason`, `#updateStatus_sameStatusNoOp` | Có test, thiếu AC |
| US-20/AC-1 (nhập tệp → ghi danh sinh viên đã có trong hệ thống) | `IIT#us20_ac1_importEnrollsExistingStudents`, `#us20_ac1_existingStudentIsReusedAcrossSections`, `#us20_personalColumnsAreNotStored`; `ESIT#importEnrollments_enrollsExistingStudentsWithoutCreatingNew`; `CSV#parsesAllColumnsWithLineNumbers` | Có. Ghi danh không tự tạo sinh viên; sinh viên nhập riêng (`StudentImportIntegrationTest`) |
| US-20/AC-2 (dòng lỗi/trùng/đã ghi danh → lỗi theo dòng, không ghi nửa chừng; nhập lại cùng tệp không nhân đôi) | `IIT#us20_ac2_unknownStudentCodeIsRejectedAndNotCreated`, `#us20_ac2_rowErrorsMeanNothingIsWritten`, `#us20_ac2_reimportingTheSameFileIsRejectedWithoutDuplicates`, `#us20_ac2_withdrawnStudentMustBeReEnrolledViaStatusApi`; `ESIT#importEnrollments_collectsAllRowErrorsAndWritesNothing` | Có |
| US-20/AC-3 (tệp rỗng, sai cột, không có dòng dữ liệu, thiếu phần tệp, vượt dung lượng → 400) | `IIT#us20_ac3_malformedFilesAreRejected`; `CSV#emptyFileIsRejected`, `#headerProblemsAreRejected`, `#headerOnlyIsRejected`, `#rowLimitBoundary`; `integration/UploadSizeLimitIntegrationTest` (HTTP thật qua Tomcat), `config/UploadLimitConfigTest` | Có |
| US-20/AC-4 (sĩ số = số ENROLLED; rút khỏi lớp làm mẫu số giảm) | `IIT#us20_ac4_denominatorFollowsWithdrawals`; `EIT#withdrawAndReEnrollRecountsTheDenominator`, `#enrolledIsTheDenominatorWithdrawnIsExcluded`; `ESIT#withdraw_recountsEnrolled`, `#reEnroll_setsEnrolledAt`, `#getEnrollments_countsAndFilters` | Có |
| (ngoài AC) ghi danh đóng băng khi lớp/học kỳ không OPEN | `EIT#frozenSectionOrTermRejectsStatusChange`; `IIT#us20_frozenSectionOrTermRejectsImport`; `ESIT#frozen_rejected` | Có test, thiếu AC |
| (ngoài AC) phân quyền ghi danh theo lớp | `EIT#readAccessIsScopedToTheSection`, `#statusChangeAuthorizationAndValidation`; `IIT#us20_rbac` | Có test, thiếu AC |

#### 8.5b F04 (bài đánh giá, khóa ma trận): AC ↔ test

Viết tắt: `AIT` = `AssessmentIntegrationTest`, `AVT` = `AssessmentItemValidatorTest`, `ACT` = `AssessmentCoverageCalculatorTest`,
`ASA` = `AssessmentScopeAuthorizationTest`. Giảng viên phụ trách lớp tự khóa ma trận, không có bước duyệt (ADR 0014).

| AC | Test | Mức |
|---|---|---|
| US-15/AC-1 (giảng viên tạo bài lớp mình → DRAFT, chưa khóa; sao chép từ khung) | `AIT#us15_ac1_lecturerCreatesSectionAssessment`, `#us15_ac1_copyFromTemplateIsASnapshot` | Có |
| US-15/AC-2 (`maxScore ≤ 0`, CLO trùng, CLO khác đề cương/không tồn tại; `cloWeights` không khớp) | `AIT#us15_ac2_outcomeMappingRules`, `#cumulativeCloWeightValidation`; `AVT#nonPositiveMaxScoreIsRejected`, `#duplicateCloIsRejected`, `#cloMustExistAndBelongToTheSyllabus`, `#duplicateCodeOrIdIsRejected`, `#cloWeightsMustMatchItems` | Có |
| US-15/AC-3 (bản lớp thiếu `sectionId` → 400) | Không áp dụng: `sectionId` lấy từ đường dẫn (plan F04 §11 D12) | Không phát sinh |
| US-15/AC-4 (giảng viên lớp khác → 403) | `AIT#us15_ac4_onlySectionLecturerOrAdminCreates`, `#templateAuthorizationFollowsAdr0010`; `ASA#sectionAssessmentFollowsSectionAccess`, `#templateFollowsSyllabusAccess`, `#accessFailClosed` | Có |
| US-15/AC-5 (đã khóa → thêm/sửa/xóa phần tử bị từ chối, vẫn đọc được) | `AIT#us15_ac5_lockedAssessmentRejectsStructureChanges`, `#deleteAssessmentFlow` | Có |
| NEW-01/AC-1..AC-4 (giảng viên phụ trách khóa/mở khóa ma trận; người ngoài lớp → 403) | `AIT#lockAndUnlockFlow`, `#templatesCannotBeLocked`; `ASA#lockAssessmentAllowsAdminAndAssignedLecturerOnly` | Có. ADMIN cũng được khóa/mở khóa; mở khóa khi đã có điểm trả 409, khác AC (422) |
| NEW-01/AC-5 (`byClo`, `byBloom` khớp tính tay) | `AIT#new01_ac6_coverageMatchesHandComputation`; `ACT#handComputedExample`, `#cloPointsSumToTotal` | Có |
| ADR 0028/AC-8, AC-9 (gợi ý trọng số = phần còn lại; chỉ áp dụng khi giảng viên bấm) | `CloWeightSuggesterTest`; `AssessmentCloEnrichmentTest#getCoverage_cloWeightSuggestionsOnlyForDraft`; UI `clo-weight-suggestion.component.spec.ts`, `detail-assessment.component.spec.ts` | Có |

#### 8.5c F05b (nhập điểm từ tệp CSV/XLSX): AC ↔ test

Viết tắt: `UIT`/`VIT`/`CIT` = `ImportBatchUpload/Validate/ConfirmIntegrationTest`; `OIT` = `ImportBatchOverwriteIntegrationTest`;
`RIT` = `ImportConfirmRollbackIntegrationTest`; `PIT` = `ImportBatchPerformanceIntegrationTest`; `SRV` = `ScoreRowValidatorTest`;
`SVC` = `ImportBatchServiceImplTest`; `LFS` = `LocalImportFileStorageTest`; `CHK` = `ChecksumUtilsTest`;
`SCA` = `ImportBatchScopeAuthorizationTest`. Giá trị kỳ vọng tính tay từ tệp nhỏ ngay trong từng test ("DỮ LIỆU THỬ NGHIỆM").

| AC | Test | Ghi chú |
|---|---|---|
| US-21/AC-1 (tải → lô `UPLOADED`, checksum, tệp gốc đã lưu) | `UIT#us21_ac1_uploadCreatesUploadedBatch`; `LFS`; `CHK` | Có |
| US-21/AC-2 (ánh xạ cột lưu và dùng lại) | `UIT#us21_ac2_columnMappingIsStoredAndReused`, `#us21_ac2_customColumnNames`, `#us21_autoDetectMappingFromTemplateCsvHeaders` | Có |
| US-21/AC-3 (nhập trùng checksum đã `CONFIRMED` → 409) | `UIT#us21_ac3_…` (3 ca) | Có |
| US-21/AC-4 (bài chưa khóa ma trận, lớp khóa → 422, không tạo lô) | `UIT#us21_ac4_assessmentNotOpenForScores`, `#us21_ac4_scoreEnteredAllowed`, `#us21_ac4_sectionLockedBlocksImport`, `#us21_ac4_termClosedStillAllowsImport` | Có. Học kỳ `CLOSED` vẫn cho nhập, khác AC gốc |
| US-22/AC-1…AC-3 (lỗi đúng dòng/cột/loại/giá trị gốc, không báo nhầm) | `SRV#scoreJustAboveMaxIsReported`, `#studentCodeErrors`, `#oneErrorInAThousandRows`; `VIT#us22_errorsAreReportedAtTheExactRowAndColumn` | Có; **chưa đo KPI K2 trên tệp thật** |
| US-22/AC-4 (tệp rỗng, sai cột, sai định dạng → 400, không tạo lô) | `UIT#us22_ac4_fileLevelErrorsCreateNoBatch`; `ScoreCsvParserTest`; `SVC#validateDetectsTamperedStoredFile` | Có |
| US-23/AC-1 (ô trống/vắng = `0.0`, ADR 0014) | `VIT#us23_ac1_emptyCellAssignedZero`, `#us23_ac1_explicitZeroAndBlankBothZero`; `SRV#emptyCellFollowsChosenPolicy` | Có. Lựa chọn `BLANK`/`MISSING` của AC gốc đã bỏ |
| US-23/AC-2 (`REJECT_ON_CONFLICT`, điểm cũ giữ nguyên) | `UIT#us23_ac2_reimportPolicyIsMandatory`; `SRV#existingScoreIsRejectedByPolicy`; `VIT#us23_ac2_conflictIsRejectedAndOldScoresStay`; `CIT#us24_secondBatchWithSameKeysIsRejectedAfterFirstConfirm` | Có |
| US-24/AC-1 (điểm + lô + bài + audit cùng ghi) | `CIT#us24_ac1_…`, `#studentsAbsentFromFileHaveNoScores`, `#us24_confirmRechecksEnrollment`, `#us24_confirmRechecksSectionLock`; `PIT` | Có |
| US-24/AC-2 (rollback khi lỗi giữa chừng, replica set) | `RIT` (3 ca); `CIT#us24_concurrentConfirmOnlyOneWins` | Có |
| US-24/AC-3 (HAS_ERRORS/CONFIRMED không xác nhận) | `CIT#us24_ac3_onlyValidatedBatchCanBeConfirmed` | Có |
| US-24/AC-4 (hủy lô chưa xác nhận; gỡ lô đã xác nhận — ADR 0027) | `CIT#us24_ac4_unconfirmedBatchesRollBackWithoutReason`; `ImportBatchUndoConfirmedIntegrationTest` (17 ca, replica set); UI: `import-batches.component.spec.ts` | Có. So toàn bộ document `scores` trước/sau khi gỡ lô `OVERWRITE`; mức đạt CLO tính tay |
| US-25 (sửa điểm) | `OIT#overwrite_happyPath_updatesScoresLogsAuditAndMarksRunStale`, `#overwrite_missingOrTooLongReason_returns400`, `#overwrite_sectionLocked_returns422`, `#overwrite_unauthorizedUsers_return403` | **Một phần**: sửa bằng nhập lại tệp `OVERWRITE` có lý do; chưa có API sửa từng điểm với `revision` |
| ADR 0028/AC-1…AC-7 (xem trước mức đạt CLO, không ghi, bằng kết quả sau xác nhận) | `ImportBatchAttainmentPreviewIntegrationTest` (6 ca); UI `import-attainment-preview.component.spec.ts`, `score-import.component.spec.ts` | Có |
| Chung (403 ngoài lớp, 401, truy vết `sourceRow`/`importBatchId`) | `UIT#authorizationOnUpload`; `VIT#authorizationOnBatchEndpoints`; `CIT#authorizationOnConfirmAndRollback`; `SCA` | Có |

#### 8.5d F03 (học phần, đề cương, CLO, CLO–PI): story ↔ test

| Story | Test | Ghi chú |
|---|---|---|
| US-09 (học phần, khung CTĐT) | `CourseIntegrationTest`; `CourseServiceImplTest`; `CourseValidationTest`; `ProgramCourseServiceImplTest` | Có |
| US-10 (đề cương) | `SyllabusServiceImplTest`; `SyllabusImportServiceImplTest`; `SyllabusChapterImportIntegrationTest`; `ProgramAndSyllabusImportIntegrationTest` | Có |
| US-11 (CLO) | `CloServiceImplTest`; `CloValidationTest`; `SyllabusImportServiceImplTest` | Có |
| US-12 (liên kết CLO–PI) | `CloPiLinkServiceImplTest` | Có; AC-3 (`verification`) đã bỏ (ADR 0022) |
| Phân quyền đề cương và CLO–PI (ADR 0017) | `ScopeAuthorizationServiceImplTest#syllabusEditAndStatusPermissions`; `CourseIntegrationTest#rbacAndScopeAuthorization` | Có |

#### 8.5e F06, F07 (đo lường, báo cáo, truy vết): nội dung ↔ test

`doc/plan/F06-do-luong.md` chưa có dòng AC và test F06/F07 chưa gắn mã AC, nên bảng ghép theo nội dung (G-14).

| Nội dung | Test |
|---|---|
| CLO theo bài và theo lớp, ngưỡng đạt | `CourseCloCalculationEngineTest`; `ThresholdComparisonTest` |
| PI theo lần học gần nhất, PLO chuẩn hóa (ADR 0021) | `ProgramOutcomeCalculationEngineTest` |
| Chạy nền, trùng `lockKey`, chuyển `FAILED`, phục hồi lượt treo | `CalculationServiceImplTest`; `CalculationStaleRunRecoveryTest`; `CalculationControllerTest` |
| Luồng đầy đủ tính → báo cáo → truy vết ngược, phân quyền | `CalculationAndReportIntegrationTest#fullCalculationReportAndTraceabilityFlow`, `#strictScopeAuthorizationForLecturerAndProgramManager`, `#mixedProgramVersionsInOneSection_eachStudentMeasuredAgainstOwnVersion` |
| Phân tích ma trận, xuất CSV/XLSX | `AnalyticsServiceImplTest`; `AnalyticsControllerIntegrationTest`; `AnalyticsResultFilterTest`; `ExcelExportersTest` |
| Dashboard | `DashboardSummaryTest` |

### 8.6 Khoảng trống (cần sinh viên xử lý)

Mã G-01…G-17 giữ nguyên để truy vết với TD-19 trong `doc/tech-debt.md`.

| # | Nội dung | Trạng thái ngày 2026-12-26 |
|---|---|---|
| G-01 | US-06/AC-4: thứ tự `displayOrder` | Không còn áp dụng (trường đã bỏ) |
| G-02, G-05 | US-07: ma trận I/R/M | Không còn áp dụng (ADR 0012) |
| G-03 | US-05/AC-2, AC-3 chỉ có test unit | **Còn mở** (vế `ACTIVE → ARCHIVED` đã có test) |
| G-04 | US-06/AC-3 chỉ kiểm DTO, chưa kiểm qua đường import | **Còn mở** |
| G-06 | US-08: `verification` | Không còn áp dụng (ADR 0022) |
| G-07 | US-39/AC-1: không có test `DOWN`; assertion `anyOf(UP, DOWN)` quá lỏng | **Còn mở** |
| G-08 | US-39/AC-2 trên nghiệp vụ thật | Đã có test (`ImportConfirmRollbackIntegrationTest`) |
| G-09 | US-40/AC-4: chưa kiểm log phía server; chưa có test 500 qua MockMvc | **Còn mở** |
| G-10 | US-01/AC-4: `passwordHash` ở phản hồi và log | Đã có test |
| G-11 | US-02/AC-1: danh sách vai trò rỗng → 400 | Đã có test (`UserApiBoundaryIntegrationTest#createUserValidation`) |
| G-12 | US-03/AC-2: không có test duyệt toàn bộ endpoint | **Còn mở**; vế `canAccessSection` đã kiểm qua endpoint thật |
| G-13 | `AuditAction` chưa có nơi gọi | Đã xử lý trong mã; NEW-03 (sinh viên xem kết quả) vẫn hoãn |
| G-14 | Nhiều test chưa gắn mã AC trong `@DisplayName` | **Còn mở**: 32 tệp test có mã AC |
| G-15 | Chưa có bảng test thủ công/UAT, chưa có k6/JMeter | **Còn mở**; E2E đã có ở `LMS-UI` |
| G-16 | Coverage không chặn build, không công bố | Đã xử lý (mục 4) |
| G-17 | Ghi F02 bị 403 theo vai trò | Đã có test (`ProgramApiIntegrationTest`, `ProgramAndSyllabusImportIntegrationTest`) |
| G-18 | `CoverageNotificationFlowIT` và `CoverageNotificationRepositoryIT` có tên `*IT`, `pom.xml` không khai báo Failsafe hay `includes` cho Surefire, nên nhiều khả năng `verify` không chạy hai lớp này | **Mới**: xác nhận bằng báo cáo Surefire, rồi đổi tên hoặc khai báo Failsafe |

## 9. Rủi ro về chất lượng bộ test hiện có (người soạn quan sát, cần sinh viên xác nhận)

- **Test phụ thuộc thời gian thực / đồng thời:** `AuthTimingAndRevocationEmpiricalChallengeTest` (ngưỡng độ trễ, đăng xuất đồng thời),
  `UserRepositoryCustomConcurrencyChallengerTest`, `ImportBatchPerformanceIntegrationTest`. Rule 04 yêu cầu test không phụ thuộc
  thời gian thực; cần theo dõi tần suất đỏ ngẫu nhiên trên CI.
- **Test lớn gom nhiều bước:** ví dụ `ProgramIntegrationTest`, `CalculationAndReportIntegrationTest`. Khó biết AC nào hỏng; nên tách.
- **Tên lớp `*EmpiricalChallengeTest`/`*ChallengerTest`** không nói rõ tầng/AC; một số `@DisplayName` còn nhắc vai trò cũ
  (`PROGRAM_MANAGER`). Nên đổi khi gắn mã AC.

## 10. Kiểm thử thủ công và nghiệm thu người dùng

Chưa có kịch bản kiểm thử thủ công hay UAT. **Kế hoạch:** soạn kịch bản theo AC cho các luồng trên giao diện khi UI có màn
hình tương ứng (đăng nhập; quản lý CTĐT/PLO/PI; nhập điểm; xem báo cáo), ghi kết quả có ngày, người thực hiện, phiên bản.
Thực nghiệm người dùng (SUS, tỷ lệ hoàn thành) thuộc `doc/thuc-nghiem-nguoi-dung/`, do người thật thực hiện; AI không tạo
kết quả (rule 05).

## 11. Việc cần sinh viên quyết định

1. Giao người xử lý các khoảng trống còn mở ở mục 8.6.
2. Gắn mã AC vào `@DisplayName` của test hiện có (nên một PR riêng, chỉ đổi tên hiển thị, không đổi logic).
3. Cập nhật các AC trong `doc/plan/` đã khác mã (ghi chú ở mục 8), sau khi hai sinh viên thống nhất.
4. Chốt các NFR trong [`doc/srs/nfr-de-xuat.md`](srs/nfr-de-xuat.md) để làm căn cứ test phi chức năng.
5. Quyết định cách xử lý các test nhạy thời gian ở mục 9.
