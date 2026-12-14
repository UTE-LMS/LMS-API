package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AggregateResult;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsMatrixResponse;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsQueryRequest;
import com.hcmute.lms.lmsapi.dto.analytics.MatrixHeader;
import com.hcmute.lms.lmsapi.dto.analytics.MatrixMetricCell;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.enums.AccessType;
import com.hcmute.lms.lmsapi.enums.AnalyticsDimension;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.repository.AggregateResultRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.service.ScopeAuthorizationService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/** Chiến lược tổng hợp chiều 2: So sánh các lớp trong cùng học phần ({@code COURSE_SECTIONS}). */
@Component
@RequiredArgsConstructor
public class CourseSectionsAnalyticsBuilder implements AnalyticsDimensionBuilder {

  private final AggregateResultRepository aggregateResultRepository;
  private final CourseSectionRepository courseSectionRepository;
  private final ScopeAuthorizationService scopeAuthorizationService;
  private final AnalyticsMatrixSupport matrixSupport;

  @Override
  public AnalyticsDimension dimension() {
    return AnalyticsDimension.COURSE_SECTIONS;
  }

  @Override
  public AnalyticsMatrixResponse build(
      AnalyticsQueryRequest request, CalculationRun run, UserPrincipal principal) {
    String courseId = matrixSupport.resolveCourseId(request);
    if (courseId == null || courseId.isBlank()) {
      throw new IllegalArgumentException(
          "Học phần (courseId) là bắt buộc đối với chiều COURSE_SECTIONS");
    }

    boolean isOfficial = run != null && run.isOfficial();
    boolean isStale = run != null && run.isStale();
    String runId = run != null ? run.getId() : null;

    List<CourseSection> sections;
    if (request.getSectionIds() != null && !request.getSectionIds().isEmpty()) {
      sections = courseSectionRepository.findAllById(request.getSectionIds());
    } else {
      sections = courseSectionRepository.findByCourseId(courseId);
      if (request.getTermIds() != null && !request.getTermIds().isEmpty()) {
        sections =
            sections.stream().filter(s -> request.getTermIds().contains(s.getTermId())).toList();
      }
    }

    sections =
        sections.stream()
            .filter(
                s ->
                    scopeAuthorizationService.canAccessLoadedSection(principal, s, AccessType.READ))
            .sorted(Comparator.comparing(CourseSection::getCode))
            .toList();

    if (sections.isEmpty()
        && request.getSectionIds() != null
        && !request.getSectionIds().isEmpty()) {
      throw new AccessDeniedException(
          "Bạn không có quyền truy cập vào các lớp học phần được yêu cầu");
    }

    List<MatrixHeader> columns = matrixSupport.toSectionHeaders(sections);
    List<MatrixHeader> rows = matrixSupport.toCloHeaders(matrixSupport.findClosForCourse(courseId));

    List<List<MatrixMetricCell>> matrix = new ArrayList<>();
    if (runId != null) {
      List<AggregateResult> aggregates =
          aggregateResultRepository.findByRunIdAndLevel(runId, ResultLevel.CLO);

      for (MatrixHeader row : rows) {
        List<MatrixMetricCell> rowCells = new ArrayList<>();
        for (MatrixHeader col : columns) {
          Optional<AggregateResult> matched =
              aggregates.stream()
                  .filter(
                      a ->
                          Objects.equals(a.getSubjectId(), row.getId())
                              && Objects.equals(a.getSectionId(), col.getId()))
                  .findFirst();

          rowCells.add(
              matched
                  .map(agg -> matrixSupport.toMetricCell(agg, isOfficial, isStale))
                  .orElseGet(() -> MatrixMetricCell.empty(isOfficial, isStale)));
        }
        matrix.add(rowCells);
      }
    } else {
      matrix = matrixSupport.fillEmptyMatrix(rows.size(), columns.size(), isOfficial, isStale);
    }

    return AnalyticsMatrixResponse.builder()
        .dimension(AnalyticsDimension.COURSE_SECTIONS)
        .level(ResultLevel.CLO)
        .runId(runId)
        .isOfficial(isOfficial)
        .isStale(isStale)
        .columns(columns)
        .rows(rows)
        .matrix(matrix)
        .build();
  }
}
