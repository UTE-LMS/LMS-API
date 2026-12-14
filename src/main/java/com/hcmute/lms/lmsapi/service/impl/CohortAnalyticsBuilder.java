package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AggregateResult;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.StudentResult;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsMatrixResponse;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsQueryRequest;
import com.hcmute.lms.lmsapi.dto.analytics.MatrixHeader;
import com.hcmute.lms.lmsapi.dto.analytics.MatrixMetricCell;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.enums.AnalyticsDimension;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.repository.AggregateResultRepository;
import com.hcmute.lms.lmsapi.repository.StudentResultRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Chiến lược tổng hợp chiều 3: Đối sánh theo khóa tuyển sinh ({@code COHORT}). */
@Component
@RequiredArgsConstructor
public class CohortAnalyticsBuilder implements AnalyticsDimensionBuilder {

  private final AggregateResultRepository aggregateResultRepository;
  private final StudentResultRepository studentResultRepository;
  private final AnalyticsMatrixSupport matrixSupport;
  private final CohortAnalyticsSupport cohortSupport;

  @Override
  public AnalyticsDimension dimension() {
    return AnalyticsDimension.COHORT;
  }

  @Override
  public AnalyticsMatrixResponse build(
      AnalyticsQueryRequest request, CalculationRun run, UserPrincipal principal) {
    String programVersionId = request.getProgramVersionId();
    if (programVersionId == null || programVersionId.isBlank()) {
      throw new IllegalArgumentException(
          "Phiên bản CTĐT (programVersionId) là bắt buộc đối với chiều COHORT");
    }

    ResultLevel level = request.getLevel() != null ? request.getLevel() : ResultLevel.PLO;
    boolean isOfficial = run != null && run.isOfficial();
    boolean isStale = run != null && run.isStale();
    String runId = run != null ? run.getId() : null;

    List<AggregateResult> aggregates =
        runId != null ? aggregateResultRepository.findByRunIdAndLevel(runId, level) : List.of();
    List<StudentResult> studentResults =
        runId != null ? studentResultRepository.findByRunIdAndLevel(runId, level) : List.of();
    Map<String, String> studentToCohortMap = cohortSupport.buildStudentToCohortMap(studentResults);

    List<String> cohorts =
        cohortSupport.resolveCohortColumns(
            request,
            programVersionId,
            aggregates,
            studentToCohortMap,
            List.of("K21", "K22", "K23", "K24", "K25"));

    List<MatrixHeader> columns =
        cohorts.stream()
            .map(c -> MatrixHeader.builder().id(c).code(c).name("Khóa " + c).build())
            .toList();

    List<MatrixHeader> rows =
        level == ResultLevel.PLO
            ? matrixSupport.loadPloHeaders(programVersionId)
            : matrixSupport.loadPiHeaders(programVersionId);

    List<List<MatrixMetricCell>> matrix = new ArrayList<>();
    if (runId != null) {
      for (MatrixHeader row : rows) {
        List<MatrixMetricCell> rowCells = new ArrayList<>();
        for (MatrixHeader col : columns) {
          String cohort = col.getId();

          Optional<AggregateResult> aggOpt =
              aggregates.stream()
                  .filter(
                      a ->
                          Objects.equals(a.getSubjectId(), row.getId())
                              && a.getScope() != null
                              && a.getScope().getCohort() != null
                              && Objects.equals(a.getScope().getCohort().trim(), cohort))
                  .findFirst();

          if (aggOpt.isPresent()) {
            rowCells.add(matrixSupport.toMetricCell(aggOpt.get(), isOfficial, isStale));
          } else {
            List<StudentResult> studentMatches =
                studentResults.stream()
                    .filter(sr -> Objects.equals(sr.getSubjectId(), row.getId()))
                    .filter(sr -> Objects.equals(studentToCohortMap.get(sr.getStudentId()), cohort))
                    .toList();
            rowCells.add(
                cohortSupport.summarizeStudentResults(studentMatches, isOfficial, isStale));
          }
        }
        matrix.add(rowCells);
      }
    } else {
      matrix = matrixSupport.fillEmptyMatrix(rows.size(), columns.size(), isOfficial, isStale);
    }

    return AnalyticsMatrixResponse.builder()
        .dimension(AnalyticsDimension.COHORT)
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
