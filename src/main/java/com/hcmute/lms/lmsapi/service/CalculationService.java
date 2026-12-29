package com.hcmute.lms.lmsapi.service;

import com.hcmute.lms.lmsapi.dto.calculation.AggregateResultResponse;
import com.hcmute.lms.lmsapi.dto.calculation.CalculationRunRequest;
import com.hcmute.lms.lmsapi.dto.calculation.CalculationRunResponse;
import com.hcmute.lms.lmsapi.dto.calculation.DashboardSummaryResponse;
import com.hcmute.lms.lmsapi.dto.calculation.ExcludedStudentResponse;
import com.hcmute.lms.lmsapi.dto.calculation.StudentResultResponse;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.enums.StudentStatus;

/**
 * Service chạy và tra cứu kết quả đo lường chuẩn đầu ra 4 cấp độ (F06). Các hàm danh sách đều phân
 * trang: {@code page} từ 0, {@code size} trong [1, 100].
 */
public interface CalculationService {

  CalculationRunResponse triggerCalculation(CalculationRunRequest request, String actorId);

  PageResponse<CalculationRunResponse> getCalculationRuns(
      String programVersionId, int page, int size);

  CalculationRunResponse getCalculationRun(String runId);

  /**
   * Lấy kết quả từng sinh viên của một lượt tính; mọi tham số lọc đều tùy chọn.
   *
   * @param studentId chỉ lấy kết quả của sinh viên này
   * @param subjectId chỉ lấy kết quả của CLO/PI/PLO này
   * @param passed true: chỉ kết quả Đạt; false: chỉ kết quả Chưa đạt (bỏ qua kết quả thiếu dữ liệu)
   */
  PageResponse<StudentResultResponse> getStudentResults(
      String runId,
      ResultLevel level,
      String sectionId,
      String assessmentId,
      String studentId,
      String subjectId,
      Boolean passed,
      int page,
      int size);

  PageResponse<AggregateResultResponse> getAggregateResults(
      String runId, ResultLevel level, String sectionId, int page, int size);

  /**
   * Lấy danh sách sinh viên không được đưa vào đo lường PI/PLO của một lượt tính do chưa tốt nghiệp
   * (tại thời điểm chạy). Có thể lọc theo trạng thái lúc chạy ({@code status}).
   */
  PageResponse<ExcludedStudentResponse> getExcludedStudents(
      String runId, StudentStatus status, int page, int size);

  /**
   * Tóm tắt dashboard: số lớp trong phạm vi, đếm lượt tính theo trạng thái, lượt SUCCESS mới nhất
   * trong phạm vi và aggregates theo từng cấp độ của lượt đó. Khi chưa có lượt SUCCESS thì
   * aggregates rỗng.
   */
  DashboardSummaryResponse getDashboardSummary();
}
