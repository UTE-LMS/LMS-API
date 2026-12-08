package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.dto.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsMatrixResponse;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsQueryRequest;
import com.hcmute.lms.lmsapi.enums.AnalyticsDimension;
import com.hcmute.lms.lmsapi.enums.AnalyticsMetric;
import com.hcmute.lms.lmsapi.exporter.MatrixCsvExporter;
import com.hcmute.lms.lmsapi.exporter.MatrixExcelExporter;
import com.hcmute.lms.lmsapi.service.AnalyticsService;
import com.hcmute.lms.lmsapi.util.PageableValidationUtils;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Hiện thực nghiệp vụ báo cáo phân tích đa chiều (Milestone 1).
 *
 * <p>Đặc tính kỹ thuật:
 *
 * <ul>
 *   <li>Không tạo mới collection hoặc thay đổi schema MongoDB.
 *   <li>Đọc và tổng hợp độc quyền từ các lượt tính có trạng thái SUCCESS trong aggregate_results và
 *       student_results.
 *   <li>Tuân thủ bất biến 10 trường chỉ số và xử lý mẫu số bằng 0 (trả về null thay vì 0.0 hoặc
 *       0%).
 *   <li>Kiểm soát phân quyền theo vai trò và phạm vi thông qua ScopeAuthorizationService.
 *   <li>Hỗ trợ xuất CSV RFC 4180 kèm UTF-8 BOM.
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnalyticsServiceImpl implements AnalyticsService {

  private final AnalyticsScopeResolver scopeResolver;
  private final AnalyticsMatrixSupport matrixSupport;
  private final ProgramAnalyticsMatrixBuilder programMatrixBuilder;
  private final CourseAnalyticsMatrixBuilder courseMatrixBuilder;
  private final MatrixCsvExporter matrixCsvExporter;
  private final MatrixExcelExporter matrixExcelExporter;

  @Override
  public AnalyticsMatrixResponse getAnalyticsMatrix(
      AnalyticsQueryRequest request, UserPrincipal principal) {
    if (request == null || request.getDimension() == null) {
      throw new IllegalArgumentException(
          "Yêu cầu truy vấn hoặc chiều phân tích không được để trống");
    }

    if (request.getDimension() == AnalyticsDimension.STUDENT) {
      int effectivePage =
          request.getPage() != null ? request.getPage() : PageableValidationUtils.DEFAULT_PAGE;
      int effectiveSize =
          request.getSize() != null ? request.getSize() : PageableValidationUtils.DEFAULT_SIZE;
      PageableValidationUtils.validate(effectivePage, effectiveSize);
      AnalyticsMatrixResponse filtered = buildFilteredMatrix(request, principal);
      return matrixSupport.paginateStudentColumns(filtered, effectivePage, effectiveSize);
    }

    return buildFilteredMatrix(request, principal);
  }

  private AnalyticsMatrixResponse buildFilteredMatrix(
      AnalyticsQueryRequest request, UserPrincipal principal) {
    // 1. Xác thực phân quyền truy cập phạm vi (Scope-based Access Control)
    scopeResolver.verifyScope(request, principal);

    // 2. Xác định lượt tính toán nguồn (Source of Truth - chỉ lấy lượt tính SUCCESS)
    CalculationRun targetRun = scopeResolver.resolveCalculationRun(request, principal);

    // 3. Phân luồng tổng hợp theo các chiều phân tích
    AnalyticsMatrixResponse response =
        switch (request.getDimension()) {
          case TIME_TERM -> programMatrixBuilder.buildTimeTermMatrix(request, targetRun, principal);
          case COURSE_SECTIONS ->
              courseMatrixBuilder.buildCourseSectionsMatrix(request, targetRun, principal);
          case COHORT -> programMatrixBuilder.buildCohortMatrix(request, targetRun);
          case ASSESSMENT_COMPONENT ->
              courseMatrixBuilder.buildAssessmentComponentMatrix(request, targetRun, principal);
          case CURRICULUM_CLASSIFICATION ->
              programMatrixBuilder.buildCurriculumClassificationMatrix(
                  request, targetRun, principal);
          case COURSE_LECTURER ->
              courseMatrixBuilder.buildCourseLecturerMatrix(request, targetRun, principal);
          case STUDENT -> courseMatrixBuilder.buildStudentMatrix(request, targetRun, principal);
        };

    // 4. Lọc theo chuẩn đích danh và theo Đạt / Chưa đạt (sau khi đã tổng hợp)
    return applyResultFilters(response, request);
  }

  /**
   * Lọc dòng theo {@code subjectIds} và lọc dòng/cột theo {@code passed}. Ô còn lại giữ nguyên, nên
   * mẫu số và tỷ lệ của từng ô không đổi.
   */
  static AnalyticsMatrixResponse applyResultFilters(
      AnalyticsMatrixResponse response, AnalyticsQueryRequest request) {
    return AnalyticsMatrixSupport.applyResultFilters(response, request);
  }

  @Override
  public byte[] exportAnalyticsMatrixCsv(AnalyticsQueryRequest request, UserPrincipal principal) {
    if (request == null || request.getDimension() == null) {
      throw new IllegalArgumentException(
          "Yêu cầu truy vấn hoặc chiều phân tích không được để trống");
    }
    AnalyticsMatrixResponse matrix = buildFilteredMatrix(request, principal);
    return matrixCsvExporter.exportToCsv(matrix);
  }

  @Override
  public byte[] exportAnalyticsMatrixXlsx(AnalyticsQueryRequest request, UserPrincipal principal) {
    return exportAnalyticsMatrixXlsx(request, principal, null);
  }

  @Override
  public byte[] exportAnalyticsMatrixXlsx(
      AnalyticsQueryRequest request, UserPrincipal principal, AnalyticsMetric metric) {
    if (request == null || request.getDimension() == null) {
      throw new IllegalArgumentException(
          "Yêu cầu truy vấn hoặc chiều phân tích không được để trống");
    }
    AnalyticsMatrixResponse matrix = buildFilteredMatrix(request, principal);
    return metric == null
        ? matrixExcelExporter.exportToXlsx(matrix)
        : matrixExcelExporter.exportToXlsx(matrix, metric);
  }

  public List<Clo> findClosForCourse(String courseId) {
    return matrixSupport.findClosForCourse(courseId);
  }
}
