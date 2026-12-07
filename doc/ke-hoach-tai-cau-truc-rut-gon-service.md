# Kế hoạch tái cấu trúc rút gọn các Service (`*ServiceImpl`)

- **Dự án:** `LMS-API` (Java / Spring Boot / MongoDB)
- **Ngày lập:** 2026-12-07
- **Phạm vi:** Tái cấu trúc nội bộ tầng `service/impl` nhằm giảm độ dài class, tách rõ trách nhiệm và loại bỏ boilerplate lặp lại — **không thay đổi hợp đồng REST API, nghiệp vụ, phân quyền hay cấu trúc dữ liệu MongoDB**.

---

## 1. Bối cảnh & Mục tiêu

### 1.1. Bối cảnh
Sau nhiều giai đoạn bổ sung tính năng (đo lường 4 cấp độ, phân tích 7 chiều, import CSV/XLSX kèm tệp mẫu, phân quyền theo khoa), nhiều class `*ServiceImpl` trong `src/main/java/com/hcmute/lms/lmsapi/service/impl/` đang bị phình to (**496–1.853 dòng**, inject **12–21 dependency**). Nguyên nhân phổ biến là gộp nhiều trách nhiệm khác nhau trong cùng một class:
- CRUD nghiệp vụ + luồng Import CSV/XLSX + tạo tệp mẫu CSV.
- Xử lý tính toán lõi + truy vấn phân trang + kiểm tra quyền phạm vi + dựng DTO ngữ cảnh.
- Điều phối luồng nhập điểm + thuật toán tự động nhận diện cột + xử lý xác nhận ghi điểm.

Tình trạng này làm mã khó đọc, khó viết unit test cô lập, khó giải thích nhanh từng file khi bảo vệ đồ án và dễ phát sinh cảnh báo trùng lặp mã (PMD-CPD).

### 1.2. Mục tiêu định lượng
- Đưa đa số class trong `service/impl` về ngưỡng đọc hiểu tốt **~200–450 dòng**.
- Giảm số lượng dependency inject trong các service điều phối chính.
- Giữ nguyên **100% hành vi API, chữ ký public interface `*Service`, quy tắc phân quyền và toàn bộ 993 test hiện có**.

### 1.3. Nguyên tắc ràng buộc
1. **Giữ nguyên kiến trúc 3 lớp `controller -> service -> repository`:** Chỉ tách các `@Component` hỗ trợ (helper / resolver / builder / calculator) đặt ở mức **package-private** trong `com.hcmute.lms.lmsapi.service.impl`, đúng theo phong cách sẵn có của dự án (`ScoreRowValidator`, `AssessmentItemValidator`, `AuditLogHelper`, `CsvTextParser`).
2. **Đơn giản, dễ giải thích khi vấn đáp:** Không đưa vào các design pattern phức tạp hoặc trừu tượng hóa quá mức chỉ để "cho đẹp mã"; không chia quá vụn thành hàng chục file nhỏ 30–50 dòng.
3. **Không đổi giao diện công khai:** Controller tiếp tục gọi đúng `*Service`; mỗi `*ServiceImpl` đóng vai trò *Facade / Coordinator* gọn nhẹ, ủy quyền xuống các helper chuyên trách.
4. **An toàn theo từng pha trên nhánh riêng:** Không sửa trực tiếp trên `main`. Mỗi pha tách nhánh riêng từ `main` và chỉ coi là xong khi chạy qua đầy đủ cổng kiểm chứng chất lượng:
   ```powershell
   .\mvnw.cmd -B -ntp spotless:check spotbugs:check pmd:cpd-check test
   ```

---

## 2. Hiện trạng các Service dài nhất (đo trên nhánh `main`)

| STT | File hiện tại | Số dòng | Số field inject (`private final`) | Nguyên nhân chính gây dài | Mục tiêu sau tách |
|---:|---|---:|---:|---|---|
| 1 | `CalculationServiceImpl.java` | 1.853 | 21 | Gộp 4 cấp tính toán (`ASSESSMENT_CLO` → `CLO` → `PI` → `PLO`) + truy vấn kết quả + dựng DTO ngữ cảnh + kiểm tra scope | ~220 dòng (+ 4 helper) |
| 2 | `AnalyticsServiceImpl.java` | 1.809 | 18 | Gộp xác thực scope + tìm lượt tính + 7 chiều phân tích + lọc/phân trang/helper ma trận | ~180 dòng (+ 4 helper) |
| 3 | `ImportBatchServiceImpl.java` | 964 | 17 | Gộp preview/tự nhận diện ánh xạ cột + validate + confirm ghi điểm & đánh dấu stale + rollback | ~380 dòng (+ 2 helper) |
| 4 | `AssessmentServiceImpl.java` | 742 | 12 | Gộp CRUD/lock đề đánh giá + tạo tệp mẫu điểm CSV + truy vấn/xuất bảng điểm | ~440 dòng (+ 1 helper) |
| 5 | `CourseServiceImpl.java` | 655 | 6 | Gộp CRUD học phần + gán GV biên soạn đề cương + Import/Template CSV | ~370 dòng (+ 1 helper) |
| 6 | `ProgramCourseServiceImpl.java` | 598 | 4 | Gộp CRUD học phần trong phiên bản CTĐT + Import/Template CSV | ~360 dòng (+ 1 helper) |
| 7 | `StudentServiceImpl.java` | 579 | 4 | Gộp CRUD/cập nhật trạng thái + 2 luồng Import & 2 Template CSV (>300 dòng) | ~260 dòng (+ 1 helper) |
| 8 | `SectionServiceImpl.java` | 579 | 9 | Gộp CRUD/trạng thái lớp học phần + Import/Template CSV | ~410 dòng (+ 1 helper) |
| 9 | `EnrollmentServiceImpl.java` | 527 | 5 | Gộp CRUD đăng ký học + 2 luồng Import & 2 Template CSV | ~280 dòng (+ 1 helper) |
| 10 | `UserServiceImpl.java` | 496 | 5 | Gộp CRUD người dùng + Import/Template CSV | ~330 dòng (+ 1 helper) |

### Các file tạm giữ nguyên (ngoài phạm vi đợt này)
- `ScopeAuthorizationServiceImpl.java` (**605 dòng**): chỉ đảm nhận 1 trách nhiệm duy nhất là tập hợp 26 hàm kiểm tra quyền theo phạm vi, cấu trúc hàm ngắn và mạch lạc.
- `ProgramImportServiceImpl.java` (**663 dòng**), `AssessmentImportServiceImpl.java` (**634 dòng**), `SyllabusImportServiceImpl.java` (**361 dòng**): đã được tách thành service import chuyên biệt ngay từ đầu.

---

## 3. Lộ trình tái cấu trúc theo 5 pha (rủi ro thấp → phức tạp cao)

### Pha 0 — Nền tảng & Helper dùng chung (Shared Helpers)
**Mục tiêu:** Gom các tiện ích nhỏ bị viết lặp lại ở nhiều nơi trước khi tách các luồng import và service lớn.

1. **Bổ sung tiện ích CSV vào `util/CsvUtils.java`:**
   - Đưa `escapeCsv(String)` và `sanitizeFileName(String)` (hiện đang viết cục bộ trong `AssessmentServiceImpl` và rải rác ở các chỗ xuất template) về dùng chung trong `CsvUtils`.
2. **Tạo `service/impl/CsvBestEffortImportSupport.java` (hoặc mở rộng `CsvTextParser.java`):**
   - Chuẩn hóa bộ khung import best-effort dùng chung cho 6 luồng import danh mục ở Pha 1: đọc tệp qua `CsvTextParser`, đếm `totalRows` / `created` / `updated` / `skipped`, tích lũy danh sách lỗi theo số thứ tự dòng, trả về `CsvImportResultResponse`.
   - Giúp mỗi helper import danh mục ở Pha 1 giảm ~40–70 dòng boilerplate và tránh cảnh báo trùng lặp PMD-CPD.
3. **Gom logic lấy `UserPrincipal` hiện tại (nếu lặp lại):**
   - Rà soát các hàm đọc `SecurityContextHolder` lấy `UserPrincipal` (như `getCurrentUserPrincipal()` trong `CalculationServiceImpl` và các service khác) để gom về 1 helper nhỏ dùng chung nếu có trùng lặp.

**Test ảnh hưởng:** Bổ sung unit test cho các phương thức tiện ích mới nếu cần; chạy lại toàn bộ bộ test hiện có để xác nhận không hồi quy.

---

### Pha 1 — Tách luồng Import CSV/XLSX & Template khỏi 6 CRUD Service
**Mục tiêu:** Đưa toàn bộ logic sinh tệp mẫu CSV và xử lý import của 6 module danh mục ra `@Component` package-private riêng trong `service/impl`; các `*ServiceImpl` chỉ giữ phương thức ủy quyền (delegate) 1–2 dòng.

| STT | Service gốc | Helper mới (`@Component`, package-private) | Các hàm / luồng chuyển sang Helper | File test bị ảnh hưởng |
|---:|---|---|---|---|
| 1 | `StudentServiceImpl` (579 → ~260 dòng) | `StudentImportHelper` | `generateTemplateCsv`, `importStudents`, `generateStatusTemplateCsv`, `importStudentStatuses` và các hàm phụ trợ parse/cập nhật theo dòng | `StudentServiceImplTest` (khởi tạo `new StudentServiceImpl(...)` tại 2 vị trí) |
| 2 | `CourseServiceImpl` (655 → ~370 dòng) | `CourseImportHelper` | `generateTemplateCsv`, `importCourses` và các hàm phụ trợ import học phần | `CourseServiceImplTest` (`@InjectMocks`), `ProgramCourseServiceImplTest` (`@InjectMocks`) |
| 3 | `ProgramCourseServiceImpl` (598 → ~360 dòng) | `ProgramCourseImportHelper` | `generateTemplateCsv`, `importProgramCoursesCsv` và các hàm phụ trợ import | `ProgramCourseServiceImplTest` (`@InjectMocks`) |
| 4 | `SectionServiceImpl` (579 → ~410 dòng) | `SectionImportHelper` | `generateTemplateCsv`, `importSections` và các hàm phụ trợ import lớp học phần | `SectionServiceImplTest` (`new SectionServiceImpl(...)` tại 1 vị trí) |
| 5 | `EnrollmentServiceImpl` (527 → ~280 dòng) | `EnrollmentImportHelper` | `generateTemplateCsv`, `generateBulkTemplateCsv`, `importEnrollments`, `importEnrollmentsBulk` và phần đọc dòng CSV | `EnrollmentServiceImplTest` (`new EnrollmentServiceImpl(...)` tại 1 vị trí) |
| 6 | `UserServiceImpl` (496 → ~330 dòng) | `UserImportHelper` | `generateTemplateCsv`, `importUsers` và các hàm kiểm tra dữ liệu dòng user | `UserServiceImplTest` (`new UserServiceImpl(...)` tại 1 vị trí), `AdminGuardsEmpiricalChallengeTest` (`new UserServiceImpl(...)` tại 1 vị trí) |

**Lưu ý kỹ thuật cho test ở Pha 1:**
- Với các unit test dùng `@InjectMocks` hoặc `new XxxServiceImpl(...)` mà đang kiểm thử luôn luồng import thông qua `*ServiceImpl`, cần khởi tạo instance **helper thật** trong `@BeforeEach` (truyền các `@Mock` repository hiện có) rồi inject vào `*ServiceImpl`. Cách này giữ nguyên 100% test case hiện tại mà không cần viết lại toàn bộ stub.

---

### Pha 2 — Tách `AssessmentServiceImpl` (742 dòng) và `ImportBatchServiceImpl` (964 dòng)
**Mục tiêu:** Tách phần truy vấn/xuất bảng điểm khỏi nghiệp vụ đề đánh giá, và tách phần nhận diện cột + xác nhận ghi điểm khỏi vòng đời lô import.

#### 2.1. `AssessmentServiceImpl` (742 dòng → ~440 dòng)
- **Tạo `AssessmentScoreQueryHelper` (~290 dòng, `@Component` package-private):**
  - Chuyển sang các phương thức: `generateScoreTemplateCsv`, `getAssessmentScores`, `getSectionAssessmentScores`, `exportAssessmentScores`, `exportSectionAssessmentScores`, `paginateScoresByStudent`, `buildScoreExportTemplate`, `filterScores`, `containsIgnoreCase`, `groupScoresByStudent`, `buildScoreColumns`, `appendCsvHeader`, `loadScoresForAssessment`, `formatScore`.
  - Dùng lại `CsvUtils.escapeCsv` và `CsvUtils.sanitizeFileName` từ Pha 0.
- **`AssessmentServiceImpl` giữ lại (~440 dòng):**
  - Tập trung hoàn toàn vào CRUD đề mẫu / đề lớp học phần, `replaceItems`, `getCoverage`, `lock`, `unlock`, `deleteAssessment`, cùng 5 method ủy quyền ngắn sang `AssessmentScoreQueryHelper`.
- **Test ảnh hưởng:** Hiện không có unit test nào gọi `new AssessmentServiceImpl(...)` trực tiếp; kiểm chứng qua toàn bộ integration/controller test của bài đánh giá và bảng điểm.

#### 2.2. `ImportBatchServiceImpl` (964 dòng → ~380 dòng)
- **Tạo `ImportColumnMappingResolver` (~310 dòng, `@Component` package-private):**
  - Chuyển sang toàn bộ logic preview và nhận diện/ánh xạ cột: `previewFile`, `resolveSource`, `cleanFileName`, `resolveMapping`, `autoDetectMapping`, `detectStudentColumn`, `isNonScoreColumn`, `findMatchingTarget`, `previousMapping`, `resolveRequested`, `findItem`.
- **Tạo `ImportBatchConfirmProcessor` (~240 dòng, `@Component` package-private):**
  - Chuyển sang logic xác nhận ghi điểm vào collection `scores` và đánh dấu `isStale` cho các lượt tính bị ảnh hưởng: `confirmBatch`, `scoreChangeEntry`, `markAffectedCalculationRunsStale`, `toScore`, `confirmedState`, `cannotConfirmMessage`.
- **`ImportBatchServiceImpl` giữ lại (~380 dòng):**
  - Điều phối vòng đời batch (`createBatch`, `validateBatch`, `confirmBatch` delegate, `rollbackBatch`, `getBatch`, `listBatches`, `getErrors`) và các hàm kiểm tra điều kiện tiên quyết (`requireScoreEntryAllowed`, `requireBatch`, `requireSection`, `requireSectionAssessment`).
- **Test ảnh hưởng:** `ImportBatchServiceImplTest` (`new ImportBatchServiceImpl(...)` tại 1 vị trí) — khởi tạo 2 helper thật từ các `@Mock` hiện có trong `@BeforeEach`.

---

### Pha 3 — Tách `CalculationServiceImpl` (1.853 dòng)
**Mục tiêu:** Tách rõ động cơ tính toán 4 cấp độ, phần truy vấn kết quả và phần lắp ghép DTO ngữ cảnh; dễ đọc và dễ kiểm chứng công thức khi vấn đáp.

Tách `CalculationServiceImpl` thành **5 class** trong `service/impl`:

1. **`CalculationServiceImpl` (~220 dòng):**
   - Điểm vào public: `triggerCalculation` (xác thực quyền phạm vi, lock chống chạy trùng theo `buildLockKey`, khởi tạo/cập nhật trạng thái `CalculationRun`), và ủy quyền các API đọc (`getCalculationRuns`, `getCalculationRun`, `getStudentResults`, `getAggregateResults`) sang `CalculationQueryHelper`.
2. **`CourseCloCalculationEngine` (~320 dòng, `@Component` package-private):**
   - Đảm nhận **Cấp 1 (`ASSESSMENT_CLO`)** (`computeLevel1AssessmentClo`) và **Cấp 2 (`CLO` toàn học phần)** (`computeLevel2CourseClo`), cùng các hàm tính ngưỡng/chuẩn hóa (`extractCloThreshold`, `clamp01`).
3. **`ProgramOutcomeCalculationEngine` (~360 dòng, `@Component` package-private):**
   - Đảm nhận **Cấp 3 (`PI`)** (`computeLevel3Pi`, chính sách chọn lần học gần nhất `LATEST` / `isLaterTerm`) và **Cấp 4 (`PLO`)** (`computeLevel4Plo`), cùng `buildAggregate`, `insufficientResult`, `bulkInsertInBatches`.
4. **`CalculationQueryHelper` (~300 dòng, `@Component` package-private):**
   - Đảm nhận truy vấn & phân trang: `getCalculationRuns`, `getCalculationRun`, `getStudentResults`, `getAggregateResults`, `validateResultsAccess`, `countByRunIds`, `ensureRunExists`.
5. **`CalculationResponseAssembler` (~320 dòng, `@Component` package-private):**
   - Đảm nhận nạp ngữ cảnh và dựng DTO trả về: `loadResultContext`, `toRunResponses`, `toStudentResultResponses`, `toAggregateResponses`, `toAggregateResponse`, `loadStudentRefs`, `loadSubjectCodes`, và các hàm `resolve*`.

**Lưu ý quan trọng:**
- Bảo toàn tuyệt đối các bất biến đo lường (`CLAUDE.md` quy tắc 8): thiếu dữ liệu $\neq 0$, giữ nguyên logic trọng số, thứ tự tính 4 cấp độ (`ASSESSMENT_CLO` → `CLO` → `PI` → `PLO`), chỉ `bulkInsertInBatches` sau khi toàn bộ 4 cấp độ hợp lệ.
- **Test ảnh hưởng:** Hiện không có unit test gọi `new CalculationServiceImpl(...)` trực tiếp; kiểm chứng bằng toàn bộ integration test đo lường và cân nhắc bổ sung unit test trực tiếp cho `CourseCloCalculationEngine` và `ProgramOutcomeCalculationEngine`.

---

### Pha 4 — Tách `AnalyticsServiceImpl` (1.809 dòng)
**Mục tiêu:** Tách lớp điều phối, lớp phân quyền/nguồn dữ liệu, helper ma trận chung và 2 builder phụ trách 7 chiều phân tích.

Tách `AnalyticsServiceImpl` thành **5 class** trong `service/impl`:

1. **`AnalyticsServiceImpl` (~180 dòng):**
   - Điểm vào public: `getAnalyticsMatrix`, `exportAnalyticsMatrixCsv`, `exportAnalyticsMatrixXlsx`, `findClosForCourse`.
   - Điều phối lần lượt: gọi `AnalyticsScopeResolver` → chọn builder theo `AnalyticsDimension` → gọi `AnalyticsMatrixSupport` để lọc và phân trang cột sinh viên.
2. **`AnalyticsScopeResolver` (~300 dòng, `@Component` package-private):**
   - Chuyển sang: `RoleFlags`, `resolveRoleFlags`, `verifyScope`, `isLecturerTaughtCourse`, `resolveCalculationRun`, `validateRunAuthorization`.
3. **`AnalyticsMatrixSupport` (~320 dòng, `@Component` package-private):**
   - Chuyển sang toàn bộ hàm xử lý ma trận & header dùng chung: `applyResultFilters`, `paginateStudentColumns`, `rowHasMatch`, `cellAt`, `cellMatchesPassed`, `combineAggregates`, `toMetricCell`, `fillEmptyMatrix`, `loadPloHeaders`, `loadPiHeaders`, `toTermHeaders`, `toSectionHeaders`, `toCloHeaders`, `filterAggregatesByAccessAndSections`, `resolveCourseId`, và các hàm `build*Map`.
4. **`ProgramAnalyticsMatrixBuilder` (~420 dòng, `@Component` package-private):**
   - Chiều 1: `TIME_TERM` (`buildTimeTermMatrix`).
   - Chiều 3: `COHORT` (`buildCohortMatrix`).
   - Chiều 5: `CURRICULUM_CLASSIFICATION` (`buildCurriculumClassificationMatrix`).
5. **`CourseAnalyticsMatrixBuilder` (~480 dòng, `@Component` package-private):**
   - Chiều 2: `COURSE_SECTIONS` (`buildCourseSectionsMatrix`).
   - Chiều 4: `ASSESSMENT_COMPONENT` (`buildAssessmentComponentMatrix`).
   - Chiều 6: `COURSE_LECTURER` (`buildCourseLecturerMatrix`).
   - Chiều 7: `STUDENT` (`buildStudentMatrix`, `resolveTargetStudents`, `filterStudentsBySearch`, `filterAndSortStudents`).

**Test ảnh hưởng:**
- `AnalyticsServiceImplTest` (đang dùng `@InjectMocks` với 18 `@Mock`/`@Spy`): chuyển sang khởi tạo `AnalyticsScopeResolver`, `AnalyticsMatrixSupport`, `ProgramAnalyticsMatrixBuilder`, `CourseAnalyticsMatrixBuilder` và `AnalyticsServiceImpl` từ bộ mock trong `@BeforeEach` để giữ nguyên toàn bộ các kịch bản test hiện có.
- `AnalyticsResultFilterTest`: cập nhật trỏ sang `AnalyticsMatrixSupport.applyResultFilters` (hoặc giữ 1 hàm delegate package-private 1 dòng trên `AnalyticsServiceImpl` nếu cần).

---

## 4. Tiêu chuẩn kiểm chứng & Cổng hoàn thành cho từng pha (Definition of Done)

Mỗi pha chỉ được xác nhận hoàn thành khi đạt đủ tất cả tiêu chí sau:
1. **Không thay đổi bên ngoài:** Không thay đổi đường dẫn API, tham số request, cấu trúc JSON response, mã lỗi HTTP, hay cấu trúc collection MongoDB.
2. **Đạt 100% kiểm tra tự động sau lần chỉnh sửa cuối cùng:**
   ```powershell
   .\mvnw.cmd -B -ntp spotless:check spotbugs:check pmd:cpd-check test
   ```
   - `spotless:check`: 0 file vi phạm định dạng.
   - `spotbugs:check`: `BugInstance size is 0`.
   - `pmd:cpd-check`: 0 khối mã trùng lặp.
   - `test`: toàn bộ **993+** test pass (`Failures: 0, Errors: 0, Skipped: 0`).
3. **Cập nhật tài liệu liên quan:**
   - Cập nhật bảng đối chiếu số dòng trước/sau vào Section 6 của tài liệu này (hoặc mô tả PR).
   - Ghi nhật ký vào `logsAI/ai-usage-log.md`.
   - Sau khi hoàn tất các pha, rà soát `doc/sdd/02-component.md` để đảm bảo mô tả thành phần khớp mã nguồn thực tế.

---

## 5. Chiến lược nhánh Git & thứ tự triển khai

- **Thứ tự khuyến nghị:** **Pha 0 → Pha 1 → Pha 2 → Pha 3 → Pha 4** (từ phần ít rủi ro, rút gọn nhanh 6 service đến 2 service lớn nhất).
- **Quy ước nhánh & commit:**
  - Mỗi pha tách 1 nhánh mới từ `main` (ví dụ `refactor/service-pha-0-1`, `refactor/service-pha-2`, `refactor/service-pha-3`, `refactor/service-pha-4`) hoặc gom từng nhóm vừa phải để tiện review chéo theo `CLAUDE.md`.
  - Commit theo Conventional Commits: `refactor(service): ...`.

---

## 6. Bảng theo dõi tiến độ & đối chiếu số dòng

| Pha | Nội dung chính | Trạng thái | Service gốc | Dòng trước | Dòng sau | Class mới tạo thêm |
|---|---|---|---|---:|---:|---|
| Pha 0 | Helper CSV & import best-effort dùng chung | Hoàn thành | *(Dùng chung)* | 125 (`CsvUtils`) | 147 (`CsvUtils`) | `CsvBestEffortImportSupport` (50 dòng) |
| Pha 1 | Tách Import/Template khỏi 6 CRUD Service | Hoàn thành | `CourseServiceImpl`, `ProgramCourseServiceImpl`, `StudentServiceImpl`, `SectionServiceImpl`, `EnrollmentServiceImpl`, `UserServiceImpl` | 655 / 598 / 579 / 579 / 527 / 496 | 364 / 373 / 318 / 424 / 206 / 347 | `CourseImportHelper` (341), `ProgramCourseImportHelper` (276), `StudentImportHelper` (314), `SectionImportHelper` (203), `EnrollmentImportHelper` (378), `UserImportHelper` (194) |
| Pha 2 | Tách `AssessmentServiceImpl` & `ImportBatchServiceImpl` | Hoàn thành | `AssessmentServiceImpl`, `ImportBatchServiceImpl` | 742 / 964 | 467 / 466 | `AssessmentScoreQueryHelper` (320), `ImportColumnMappingResolver` (328), `ImportBatchConfirmProcessor` (260) |
| Pha 3 | Tách `CalculationServiceImpl` | Hoàn thành | `CalculationServiceImpl` | 1.853 | 512 | `CourseCloCalculationEngine` (410), `ProgramOutcomeCalculationEngine` (375), `CalculationQueryHelper` (327), `CalculationResponseAssembler` (424) |
| Pha 4 | Tách `AnalyticsServiceImpl` | Hoàn thành | `AnalyticsServiceImpl` | 1.809 | 127 | `AnalyticsScopeResolver` (326), `AnalyticsMatrixSupport` (391), `ProgramAnalyticsMatrixBuilder` (513), `CourseAnalyticsMatrixBuilder` (604) |
