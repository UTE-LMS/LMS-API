# ADR 0029 — Lọc chỉ sinh viên đã tốt nghiệp (`GRADUATED`) khi đo lường PI/PLO và lưu vết sinh viên bị loại

- **Trạng thái:** ĐÃ CHỐT theo yêu cầu của sinh viên (`minhat5`) trong phiên làm việc ngày 2026-12-29.
- **Ngày:** 2026-12-29
- **Liên quan:** ADR 0021 (tính PI theo lần học gần nhất và thế hệ CLO), ADR 0024 (tách mức đạt bài kiểm tra sang `assessment_clo_results`), `doc/dac-ta-thay-doi-nghiep-vu-va-phuong-an-tinh-clo.md`, `doc/GiaiThich_CoSoDuLieu.md`

## Bối cảnh

Trước đây, `CalculationScopeResolver.groupStudentIdsByProgramVersion(...)` gom tất cả sinh viên đã từng ghi danh (`ENROLLED`) thuộc một `programVersionId` vào mẫu số $N_{\text{cohort}}$ để tính cấp độ 3 (`PI`) và cấp độ 4 (`PLO`), không phân biệt `StudentStatus` (`ACTIVE`, `SUSPENDED`, `GRADUATED`, `DROPPED_OUT`). Điều này khiến:

1. Sinh viên đang học (`ACTIVE`), bảo lưu (`SUSPENDED`) hoặc thôi học (`DROPPED_OUT`) bị trộn chung vào thống kê chuẩn đầu ra cấp CTĐT, làm méo tỷ lệ đạt PI/PLO.
2. Không có cơ chế phân biệt rõ giữa sinh viên **bị loại vì chưa tốt nghiệp** với sinh viên **đã tốt nghiệp nhưng thiếu dữ liệu** (`INSUFFICIENT_DATA`).

## Quyết định

1. **Giữ nguyên cấp lớp học phần (`ASSESSMENT_CLO` và `CLO`):** Vẫn tính trên toàn bộ sinh viên `ENROLLED` trong lớp (mẫu số $N_{\text{section}}$), vì khi học môn học sinh viên ở trạng thái `ACTIVE`.
2. **Chặn cả `PI` và `PLO` đối với sinh viên chưa tốt nghiệp:** Trong `CalculationScopeResolver.resolveProgramStudentEligibility(...)`, chỉ sinh viên thuộc đúng `programVersionId` **và** có `status == StudentStatus.GRADUATED` mới được đưa vào tập $N_{\text{cohort}}$ để tính `PI` và `PLO`.
3. **Ca biên 0 sinh viên `GRADUATED`:**
   - Với `scope = PROGRAM`: lượt chạy kết thúc với trạng thái `FAILED` (`BusinessRuleViolationException`) kèm thông điệp lý do cụ thể và thống kê số lượng sinh viên theo từng trạng thái chưa tốt nghiệp (`ACTIVE`, `SUSPENDED`, `DROPPED_OUT`), không ghi `student_results` / `aggregate_results`.
   - Với `scope = SECTION`: không báo lỗi; lượt chạy vẫn `SUCCESS` với đầy đủ kết quả cấp `CLO` và bỏ qua phần PI/PLO.
4. **Lưu vết sinh viên bị loại tại thời điểm chạy:**
   - Lưu `eligibilitySummary` (`eligibleGraduatedCount`, `excludedActiveCount`, `excludedSuspendedCount`, `excludedDroppedOutCount`) và `excludedStudents` (`studentId`, `programVersionId`, `statusAtRun`) trên document `calculation_runs` (kể cả khi lượt chạy `PROGRAM` bị `FAILED` do 0 sinh viên `GRADUATED`).
   - Trả `eligibilitySummary` trong `CalculationRunResponse` và mở endpoint `GET /api/v1/calculation-runs/{id}/excluded-students?status=...&page=0&size=20` để tra cứu từng sinh viên bị loại (phân quyền chỉ cho `ADMIN`, `DEAN`, `VICE_DEAN` trong phạm vi; chặn `LECTURER` chỉ có quyền lớp học phần).

## Phương án đã loại bỏ

- **Chỉ chặn `PLO`, vẫn tính `PI` cho sinh viên chưa tốt nghiệp:** Gây lệch mẫu số $N_{\text{cohort}}$ ngay trong cùng một `CalculationRun` giữa PI và PLO, dễ gây hiểu nhầm khi lập báo cáo kiểm định.
- **Ghi `ResultStatus.NOT_APPLICABLE` vào `student_results` cho từng cặp `(student, PI/PLO)`:** Làm nhân bản dữ liệu lớn theo số lượng PI + PLO và tăng rủi ro đếm nhầm vào thống kê tổng hợp.

## Tiêu chí chấp nhận và kiểm thử

| AC | Nội dung | Test |
|---|---|---|
| 0029/AC-1 | Cấp `CLO` vẫn tính đủ cho mọi SV `ENROLLED`; cấp `PI`/`PLO` chỉ tính cho SV `GRADUATED` | `CalculationScopeResolverTest#resolveProgramStudentEligibility_FiltersOnlyGraduatedAndTracksExcludedByStatus`; `CalculationAndReportIntegrationTest#programCalculation_FiltersOnlyGraduatedStudentsAndExposesExcludedStudents` |
| 0029/AC-2 | `scope = PROGRAM` có 0 SV `GRADUATED` trả `FAILED` kèm thống kê lý do cụ thể và vẫn lưu `excludedStudents` | `CalculationServiceImplTest#triggerCalculation_ProgramScopeNoGraduatedStudents_MarksFailedWithBreakdown`; `CalculationServiceImplTest#triggerCalculation_ProgramScopeNoStudentsAtAll_MarksFailedWithEmptyScopeReason`; `CalculationAndReportIntegrationTest#programCalculation_FiltersOnlyGraduatedStudentsAndExposesExcludedStudents` |
| 0029/AC-3 | `scope = SECTION` có 0 SV `GRADUATED` vẫn `SUCCESS` | `CalculationServiceImplTest#triggerCalculation_FastSuccess_ReturnsSuccessAndAuditsExplicitActor` |
| 0029/AC-4 | API `GET /api/v1/calculation-runs/{id}/excluded-students` trả danh sách phân trang và lọc theo `status` | `CalculationControllerTest#getExcludedStudents_ReturnsPageResponse`; `CalculationAndReportIntegrationTest#programCalculation_FiltersOnlyGraduatedStudentsAndExposesExcludedStudents` |
