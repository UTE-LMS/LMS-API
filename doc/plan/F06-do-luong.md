# F06 — Engine Đo lường Chuẩn đầu ra 4 Cấp độ (`ASSESSMENT_CLO → CLO → PI → PLO`)

Story: **US-27** tính `ASSESSMENT_CLO` (Cấp 1) và `CLO` toàn học phần (Cấp 2) của từng sinh viên (C), **US-28** tính `PI` (Cấp 3) và `PLO` (Cấp 4) (C), **US-29** tổng hợp cấp bài đánh giá / lớp (`N_section`) và cấp khóa / CTĐT (`N_cohort`) (C), **US-30** chống chạy trùng `lockKey` + `isStale` (MR). Giai đoạn P4. Chủ trì đề xuất: IBS (đặc tả, kiểm chứng) + IT (lập trình).
Phụ thuộc: `F02`–`F05b` (cần CTĐT, CLO, liên kết `clo_pi_links`, bài đánh giá đã khóa + `cloWeights`, điểm `scores`).
**Đây là mô-đun lõi** (coverage ≥ 70%, cả hai sinh viên giải thích được từng công thức).

## 1. Mục tiêu

Từ điểm từng cặp `(Câu hỏi, CLO)` trong bảng `scores`, tính toán và lưu trữ mức đạt chuẩn đầu ra xuyên suốt **4 cấp độ (`RESULT_LEVELS = ['ASSESSMENT_CLO', 'CLO', 'PI', 'PLO']`)** của từng sinh viên, rồi tổng hợp cấp bài đánh giá / lớp học phần ($N_{\text{section}}$) và cấp khóa / CTĐT ($N_{\text{cohort}}$).
- **Không hardcode** trọng số hay ngưỡng đạt trong mã Java: đọc trực tiếp từ `plos.passThreshold`, `pis.weight`, `pis.passThreshold`, `clos.measurement.defaultPassThreshold`, `clo_pi_links.weight`, `assessments.cloWeights` (đã loại bỏ hoàn toàn collection `measurement_rules` theo ADR 0014).

## 2. Đọc trước

- [`doc/dac-ta-thay-doi-nghiep-vu-va-phuong-an-tinh-clo.md`](../dac-ta-thay-doi-nghiep-vu-va-phuong-an-tinh-clo.md) §4–§5 (công thức toán học 4 cấp độ và ví dụ tính tay).
- [`doc/GiaiThich_CoSoDuLieu.md`](../GiaiThich_CoSoDuLieu.md) v0.7 (25 collections) và [`doc/database_import.js`](../database_import.js).
- [`doc/adr/0014-import-ctdt-de-cuong-va-do-luong-4-cap-clo-pi-plo.md`](../adr/0014-import-ctdt-de-cuong-va-do-luong-4-cap-clo-pi-plo.md).

## 3. Collection và trường chính

| Collection | Trường chính |
|---|---|
| `calculation_runs` | `scope` (`SECTION`/`COHORT`/`PROGRAM`), `scopeRef` (`sectionIds`, `courseIds`, `cohorts`, `termId`), `programVersionId`, `syllabusIds[]`, `isOfficial`, `dataSnapshot` (`scoreChecksum`, `totalScores`, `lastScoreUpdatedAt`), `lockKey`, `isStale`, `staleReason`, `status` (`PENDING`/`PROCESSING`/`SUCCESS`/`FAILED`), `errorMessage`, `triggeredBy`, `startedAt`, `finishedAt` *(đã bỏ `ruleId`)* |
| `student_results` | `runId`, **`level` (`ASSESSMENT_CLO` / `CLO` / `PI` / `PLO` — đã bỏ `COURSE`)**, `subjectId`, `sectionId`, **`assessmentId`** (`!= null` khi `level = ASSESSMENT_CLO`; `= null` khi `level` thuộc `CLO | PI | PLO`), `studentId`, `termId`, `status` (`COMPUTED`/`INSUFFICIENT_DATA`/`NOT_APPLICABLE`), `value` (0–1), `passThreshold` (0–1), `passed`, `completeness` (`requiredCount`, `availableCount`, `ratio`), `inputs[]` (`sourceType`: `SCORE`/`STUDENT_RESULT`, `refId`, `normalizedValue`, `weight`), `programVersionId`, `syllabusId`. Duy nhất `(runId, level, subjectId, sectionId, assessmentId, studentId)` |
| `aggregate_results` | `runId`, **`level` (`ASSESSMENT_CLO` / `CLO` / `PI` / `PLO`)**, `subjectId`, `sectionId`, `assessmentId`, `scope` (`type`: `ASSESSMENT`/`SECTION`/`COHORT`/`PROGRAM`, `refId`, `cohort`, `termId`), `counts` (`enrolled`, `passed`, `failed`), `mean`, `passRate`, `passThreshold`, `dataCompleteness`, `programVersionId` |

## 4. Công thức triển khai 4 cấp độ (xem `dac-ta-thay-doi-nghiep-vu-va-phuong-an-tinh-clo.md` §4)

### 4.1 Cấp độ 1 (`level = ASSESSMENT_CLO`, `assessmentId = A_p.id`) — CLO trên từng bài kiểm tra
$$CLO_{s,p,j} = \frac{\sum_{k \in K_p(CLO_j)} Score_{s,p,k,j}}{\sum_{k \in K_p(CLO_j)} MaxScore_{p,k,j}} \in [0, 1], \qquad \text{Passed}(CLO_{s,p,j}) = \big( CLO_{s,p,j} \ge \text{PassThreshold}(CLO_j) \big)$$
- Thống kê lớp học phần ($N_{\text{section}}$ sinh viên có `enrollments.status == ENROLLED`):
  $$\overline{CLO}_{p,j} = \frac{1}{N_{\text{section}}} \sum_{s=1}^{N_{\text{section}}} CLO_{s,p,j}, \qquad \text{PassRate}(CLO_{p,j}) = \frac{\text{passed}}{N_{\text{section}}}$$

### 4.2 Cấp độ 2 (`level = CLO`, `assessmentId = null`) — CLO toàn học phần
- Kiểm tra tổng tỷ lệ đóng góp của các bài kiểm tra trong học phần cho $CLO_j$ bằng $1.0$: $\sum_{p \in P(CLO_j)} W_{p,j} = 1.0$.
$$Value(CLO_{s,j}) = \sum_{p \in P(CLO_j)} \big( W_{p,j} \times CLO_{s,p,j} \big) \in [0, 1], \qquad \text{Passed}(CLO_{s,j}) = \big( Value(CLO_{s,j}) \ge \text{PassThreshold}(CLO_j) \big)$$
- Thống kê lớp học phần: chia cho mẫu số $N_{\text{section}}$ (`ENROLLED`).

### 4.3 Cấp độ 3 (`level = PI`, `assessmentId = null`) — Tổng hợp PI từ CLO của một hoặc nhiều học phần
- Chỉ sử dụng các liên kết `clo_pi_links` đã `VERIFIED` ($W_{CLO_{c,j} \to PI_m} \in (0, 1]$, không ép tổng thiết kế bằng $1.0$).
- Nếu sinh viên $s$ học lại / học cải thiện / học trễ học phần $c$ nhiều lần, chọn **đúng một lần học gần nhất theo môn `c`** trong phạm vi lần chạy (theo `terms.sortOrder`), rồi dùng kết quả $Value(CLO_{s,c,j})$ và link của **chính đề cương thuộc lần học đó**. Học lại bằng đề cương mới ⇒ chỉ tính thế hệ CLO mới; hai thế hệ của cùng môn không cộng dồn vào một PI cho cùng sinh viên. Nếu lần học gần nhất chỉ `INSUFFICIENT_DATA` thì môn đó không đóng góp vào PI lần này, không fallback điểm cũ. `requiredCount` đếm đúng link áp dụng cho từng sinh viên (mỗi môn đúng một thế hệ). Đặc tả chi tiết: `doc/dac-ta-tinh-pi-theo-lan-hoc-gan-nhat-va-the-he-clo.md`; quyết định: ADR 0021; kiểm chứng: `ProgramOutcomeCalculationEngineTest` (AC-PI-01…06).
- Tính trung bình có trọng số chuẩn hóa trên tập các CLO mà sinh viên $s$ đã có kết quả $\text{Evaluated}(s, PI_m)$:
$$Value(PI_{s,m}) = \frac{\sum_{(c, j) \in \text{Evaluated}(s, PI_m)} \Big( W_{CLO_{c,j} \to PI_m} \times Value(CLO_{s,c,j}) \Big)}{\sum_{(c, j) \in \text{Evaluated}(s, PI_m)} W_{CLO_{c,j} \to PI_m}} \in [0, 1]$$
$$\text{Passed}(PI_{s,m}) = \big( Value(PI_{s,m}) \ge \text{PassThreshold}(PI_m) \big)$$
- Thống kê cấp khóa / CTĐT: chia cho mẫu số $N_{\text{cohort}}$.

### 4.4 Cấp độ 4 (`level = PLO`, `assessmentId = null`) — Tổng hợp PLO từ các PI
- Kiểm tra $\sum_{m \in PI(PLO_q)} W_{PI_m \to PLO_q} = 1.0$ (từ `pis.weight` đã `VERIFIED`).
$$Value(PLO_{s,q}) = \frac{\sum_{m \in \text{Evaluated}(s, PLO_q)} \big( W_{PI_m \to PLO_q} \times Value(PI_{s,m}) \big)}{\sum_{m \in \text{Evaluated}(s, PLO_q)} W_{PI_m \to PLO_q}} \in [0, 1]$$
$$\text{Passed}(PLO_{s,q}) = \big( Value(PLO_{s,q}) \ge \text{PassThreshold}(PLO_q) \big)$$
- Thống kê cấp khóa / CTĐT: chia cho mẫu số $N_{\text{cohort}}$.

## 5. Phân quyền và Kiểm soát Phạm vi (Scope-based Authorization)

Theo kiến trúc phân quyền RBAC và nguyên tắc đặc quyền tối thiểu (Least Privilege):

### 5.1 ADMIN và QA
- Toàn quyền kích hoạt tính toán trên mọi phạm vi (`scope = SECTION | COHORT | PROGRAM`).
- Toàn quyền truy xuất danh sách lượt tính và toàn bộ kết quả đo lường 4 cấp độ trên toàn hệ thống.

### 5.2 PROGRAM_MANAGER (PM)
- **Giới hạn theo Khoa**: Chỉ được thao tác với các thực thể thuộc Khoa quản lý (`facultyId == principal.facultyId`).
- Khi chạy tính toán:
  - `scope = SECTION`: tất cả các lớp học phần chỉ định phải thuộc môn học của Khoa quản lý.
  - `scope = COHORT | PROGRAM`: bắt buộc chỉ định `programVersionId` thuộc Khoa quản lý. Thuật toán `resolveSections` tự động truy vấn danh sách môn học từ `program_courses` của phiên bản CTĐT đó và nạp các lớp tương ứng.
- Khi xem danh sách và kết quả: Chỉ thấy các lượt tính và kết quả thuộc phạm vi CTĐT hoặc học phần thuộc Khoa.

### 5.3 LECTURER (Phương án A - Phân quyền nghiêm ngặt theo lớp học phần phụ trách)
- **Kích hoạt tính toán (`POST /api/v1/calculation-runs`)**:
  - Chỉ được phép chạy `scope = SECTION`. Bất kỳ yêu cầu nào có `scope = PROGRAM` đều bị từ chối với HTTP 403 `AccessDeniedException`.
  - Mọi `sectionId` trong danh sách yêu cầu bắt buộc phải do giảng viên trực tiếp phụ trách (`CourseSection.lecturerIds.contains(principal.getId())`).
  - Không được phép chỉ định `programVersionId` khi chạy tính toán (HTTP 403).
- **Xem danh sách lượt tính (`GET /api/v1/calculation-runs`)**:
  - Chỉ nhìn thấy các lượt tính có `scope = SECTION` và chứa ít nhất một lớp học phần do mình phụ trách (`scopeRef.sectionIds` giao với lớp phụ trách).
  - Ẩn toàn bộ lượt tính cấp CTĐT (`PROGRAM`). *(Đã loại bỏ phạm vi đo lường `COHORT`; chỉ giữ `SECTION` và `PROGRAM`.)*
- **Xem kết quả chi tiết (`/student-results`, `/aggregate-results`)**:
  - Chỉ được xem kết quả ở cấp 1 và cấp 2 (`level = ASSESSMENT_CLO` và `CLO`).
  - Cố tình truy vấn kết quả cấp CTĐT (`level = PI` hoặc `PLO`) $\to$ bị từ chối với HTTP 403 `AccessDeniedException`.
  - Cố tình xem kết quả của lớp học phần khác $\to$ HTTP 403 `AccessDeniedException`.
  - Khi không truyền `sectionId`, hệ thống tự động lọc dữ liệu trả về chỉ thuộc các lớp học phần giảng viên phụ trách.

## 6. Tối ưu hiệu năng tính toán (Nhóm 1 — Batch Preloading, Indexing & Bulk Insert)

Để tránh N+1 query và nghẽn ghi từng lượt nhỏ khi chạy `scope = PROGRAM | COHORT` trên nhiều lớp học phần và sinh viên (`CalculationServiceImpl.executeFourLevelCalculation`):
1. **Batch-preload trước vòng lặp lớp học phần:** Nạp một lần bằng `$in` toàn bộ `syllabi`, `clos` (`findBySyllabusIdInOrderByCodeAsc`), `enrollments` (`findBySectionIdInAndStatus`, lọc `cohorts` tập trung bằng 1 lần `studentRepository.findAllById`), và `assessments` (`findBySectionIdInOrderByCodeAsc`).
2. **Nạp điểm theo chunk lớp (`SCORE_LOAD_SECTION_CHUNK_SIZE = 25`):** Mỗi lần nạp điểm của tối đa 25 lớp qua `ScoreRepository.findBySectionIdIn(...)` nhằm giảm round-trip mà vẫn kiểm soát mức tiêu thụ RAM.
3. **Pre-index điểm $O(1)$ ở Cấp 1:** Gom `sectionScores` vào `Map<String, List<Score>>` theo khóa `assessmentId:cloId:studentId` thay vì `sectionScores.stream().filter(...)` ($O(N^2)$) trong vòng lặp sinh viên; đồng thời tái sử dụng danh sách `pis` đã nạp ở Cấp 3 cho Cấp 4.
4. **Cấp sẵn `ObjectId` & Bulk Insert không thứ tự (`BULK_INSERT_BATCH_SIZE = 2000`):** Sinh trước `new ObjectId().toHexString()` cho `StudentResult` (để Cấp 2, 3, 4 tham chiếu `inputs[].refId` ngay trong bộ nhớ) và `AggregateResult`, sau khi toàn bộ 4 cấp độ tính xong không lỗi mới thực hiện `mongoTemplate.bulkOps(BulkOperations.BulkMode.UNORDERED, ...)` theo từng lô 2.000 bản ghi — vừa tăng tốc rõ rệt vừa tránh dữ liệu dở dang nếu phát sinh lỗi validate trọng số giữa chừng.

## 7. Hợp đồng chạy bất đồng bộ lai (Hybrid Async) & Thu hồi lượt tính bị treo

- **Kiểm tra đồng bộ trước khi chạy nền (`POST /api/v1/calculation-runs`):** Xác thực `sections`, kiểm tra phạm vi quyền (`verifyCurrentUserScopeAccess`), dựng `lockKey` và chặn trùng lượt `PENDING`/`PROCESSING` (`400`/`403`/`404`/`422`).
- **Chạy nền & chờ tối đa `app.calculation.sync-wait-ms` (mặc định `5000` ms) trên `calculationTaskExecutor`:**
  - Hoàn thành trong thời gian chờ (`SUCCESS` hoặc `FAILED`): trả **`201 Created`** kèm `CalculationRunResponse` (nếu `FAILED` có `errorMessage` đã làm sạch khi gặp lỗi nội bộ).
  - Quá thời gian chờ (`TimeoutException`): **không hủy tác vụ nền**, trả ngay **`202 Accepted`** với `CalculationRunResponse` (`status = PROCESSING`, `studentResultCount = 0`, `aggregateResultCount = 0`) để client poll `GET /api/v1/calculation-runs/{id}`.
- **Thu hồi lượt tính kẹt (`CalculationStaleRunRecovery`):**
  - Khi khởi động (`ApplicationReadyEvent`): chuyển mọi lượt `PENDING`/`PROCESSING` còn sót từ phiên trước sang `FAILED` để giải phóng `lockKey`.
  - Quét định kỳ (`@Scheduled`, tắt trong test qua `app.calculation.scheduling-enabled=false`): đánh dấu `FAILED` các lượt `PENDING`/`PROCESSING` có `startedAt` quá `app.calculation.stale-processing-minutes` (mặc định `30` phút).
