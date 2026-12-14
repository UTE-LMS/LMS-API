package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AggregateResult;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsMatrixResponse;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsQueryRequest;
import com.hcmute.lms.lmsapi.dto.analytics.MatrixHeader;
import com.hcmute.lms.lmsapi.dto.analytics.MatrixMetricCell;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.enums.AnalyticsDimension;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.repository.AggregateResultRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.TermRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Chiến lược tổng hợp chiều 1: Xu hướng theo thời gian / học kỳ ({@code TIME_TERM}). */
@Component
@RequiredArgsConstructor
public class TimeTermAnalyticsBuilder implements AnalyticsDimensionBuilder {

  private final AggregateResultRepository aggregateResultRepository;
  private final CourseSectionRepository courseSectionRepository;
  private final TermRepository termRepository;
  private final AnalyticsMatrixSupport matrixSupport;

  @Override
  public AnalyticsDimension dimension() {
    return AnalyticsDimension.TIME_TERM;
  }

  @Override
  public AnalyticsMatrixResponse build(
      AnalyticsQueryRequest request, CalculationRun run, UserPrincipal principal) {
    if ((request.getCourseId() == null || request.getCourseId().isBlank())
        && request.getSectionIds() != null
        && !request.getSectionIds().isEmpty()) {
      courseSectionRepository
          .findById(request.getSectionIds().get(0))
          .ifPresent(s -> request.setCourseId(s.getCourseId()));
    }

    ResultLevel level =
        request.getLevel() != null
            ? request.getLevel()
            : (request.getCourseId() != null
                ? ResultLevel.CLO
                : (request.getProgramVersionId() != null ? ResultLevel.PLO : ResultLevel.CLO));

    boolean isOfficial = run != null && run.isOfficial();
    boolean isStale = run != null && run.isStale();
    String runId = run != null ? run.getId() : null;

    List<Term> terms =
        request.getTermIds() != null && !request.getTermIds().isEmpty()
            ? termRepository.findAllById(request.getTermIds())
            : termRepository.findAllByOrderBySortOrderDesc();
    List<MatrixHeader> columns = matrixSupport.toTermHeaders(terms);

    List<MatrixHeader> rows = new ArrayList<>();
    if (level == ResultLevel.CLO) {
      rows.addAll(
          matrixSupport.toCloHeaders(matrixSupport.findClosForCourse(request.getCourseId())));
    } else if (level == ResultLevel.PLO && request.getProgramVersionId() != null) {
      rows.addAll(matrixSupport.loadPloHeaders(request.getProgramVersionId()));
    } else if (level == ResultLevel.PI && request.getProgramVersionId() != null) {
      rows.addAll(matrixSupport.loadPiHeaders(request.getProgramVersionId()));
    }

    List<List<MatrixMetricCell>> matrix = new ArrayList<>();
    if (runId != null) {
      List<AggregateResult> allAggregates =
          aggregateResultRepository.findByRunIdAndLevel(runId, level);
      allAggregates =
          matrixSupport.filterAggregatesByAccessAndSections(allAggregates, request, principal);

      Map<String, String> sectionToTermMap =
          matrixSupport.buildSectionToTermMapByIds(
              allAggregates.stream().map(AggregateResult::getSectionId).toList());

      for (MatrixHeader row : rows) {
        List<MatrixMetricCell> rowCells = new ArrayList<>();
        for (MatrixHeader col : columns) {
          String termId = col.getId();
          List<AggregateResult> matched =
              allAggregates.stream()
                  .filter(a -> Objects.equals(a.getSubjectId(), row.getId()))
                  .filter(a -> matrixSupport.matchesTerm(a, termId, sectionToTermMap))
                  .toList();

          rowCells.add(matrixSupport.combineAggregates(matched, isOfficial, isStale));
        }
        matrix.add(rowCells);
      }
    } else {
      matrix = matrixSupport.fillEmptyMatrix(rows.size(), columns.size(), isOfficial, isStale);
    }

    return AnalyticsMatrixResponse.builder()
        .dimension(AnalyticsDimension.TIME_TERM)
        .level(level)
        .runId(runId)
        .isOfficial(isOfficial)
        .isStale(isStale)
        .columns(columns)
        .rows(rows)
        .matrix(matrix)
        .build();
  }
}
