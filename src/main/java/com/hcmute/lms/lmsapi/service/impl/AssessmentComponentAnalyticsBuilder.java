package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AggregateResult;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.ProgramCourse;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsMatrixResponse;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsQueryRequest;
import com.hcmute.lms.lmsapi.dto.analytics.MatrixHeader;
import com.hcmute.lms.lmsapi.dto.analytics.MatrixMetricCell;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.enums.AnalyticsDimension;
import com.hcmute.lms.lmsapi.enums.AssessmentType;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.repository.AggregateResultRepository;
import com.hcmute.lms.lmsapi.repository.ProgramCourseRepository;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Component;

/** Chiến lược tổng hợp chiều 4: Phân rã theo thành phần đánh giá ({@code ASSESSMENT_COMPONENT}). */
@Component
@RequiredArgsConstructor
public class AssessmentComponentAnalyticsBuilder implements AnalyticsDimensionBuilder {

  private final MongoTemplate mongoTemplate;
  private final AggregateResultRepository aggregateResultRepository;
  private final ProgramCourseRepository programCourseRepository;
  private final AnalyticsMatrixSupport matrixSupport;

  @Override
  public AnalyticsDimension dimension() {
    return AnalyticsDimension.ASSESSMENT_COMPONENT;
  }

  @Override
  public AnalyticsMatrixResponse build(
      AnalyticsQueryRequest request, CalculationRun run, UserPrincipal principal) {
    boolean isOfficial = run != null && run.isOfficial();
    boolean isStale = run != null && run.isStale();
    String runId = run != null ? run.getId() : null;

    List<AssessmentType> types = request.getAssessmentTypes();
    if (types == null || types.isEmpty()) {
      types =
          List.of(
              AssessmentType.QUIZ,
              AssessmentType.PRACTICAL,
              AssessmentType.PROJECT,
              AssessmentType.MIDTERM,
              AssessmentType.FINAL,
              AssessmentType.OTHER);
    }

    List<MatrixHeader> columns =
        types.stream()
            .map(t -> MatrixHeader.builder().id(t.name()).code(t.name()).name(t.name()).build())
            .toList();

    List<Clo> clos;
    if (request.getCourseId() != null && !request.getCourseId().isBlank()) {
      clos = matrixSupport.findClosForCourse(request.getCourseId());
    } else if (request.getProgramVersionId() != null && !request.getProgramVersionId().isBlank()) {
      List<ProgramCourse> pcs =
          programCourseRepository.findByProgramVersionIdOrderBySemesterAscCourseIdAsc(
              request.getProgramVersionId().trim());
      List<String> courseIds =
          pcs.stream()
              .map(ProgramCourse::getCourseId)
              .filter(cid -> cid != null && !cid.isBlank())
              .distinct()
              .toList();
      if (courseIds.isEmpty()) {
        clos = Collections.emptyList();
      } else {
        clos = mongoTemplate.find(Query.query(Criteria.where("courseId").in(courseIds)), Clo.class);
      }
    } else {
      clos = Collections.emptyList();
    }
    List<MatrixHeader> rows = matrixSupport.toCloHeaders(clos);

    List<List<MatrixMetricCell>> matrix = new ArrayList<>();
    if (runId != null) {
      List<AggregateResult> aggregates =
          aggregateResultRepository.findByRunIdAndLevel(runId, ResultLevel.ASSESSMENT_CLO);
      aggregates =
          matrixSupport.filterAggregatesByAccessAndSections(aggregates, request, principal);

      Map<String, AssessmentType> assessmentTypeMap =
          matrixSupport.buildAssessmentTypeMapByIds(
              aggregates.stream().map(AggregateResult::getAssessmentId).toList());

      for (MatrixHeader row : rows) {
        List<MatrixMetricCell> rowCells = new ArrayList<>();
        for (MatrixHeader col : columns) {
          AssessmentType targetType = AssessmentType.valueOf(col.getId());
          List<AggregateResult> matched =
              aggregates.stream()
                  .filter(a -> Objects.equals(a.getSubjectId(), row.getId()))
                  .filter(a -> assessmentTypeMap.get(a.getAssessmentId()) == targetType)
                  .toList();

          rowCells.add(matrixSupport.combineAggregates(matched, isOfficial, isStale));
        }
        matrix.add(rowCells);
      }
    } else {
      matrix = matrixSupport.fillEmptyMatrix(rows.size(), columns.size(), isOfficial, isStale);
    }

    return AnalyticsMatrixResponse.builder()
        .dimension(AnalyticsDimension.ASSESSMENT_COMPONENT)
        .level(ResultLevel.ASSESSMENT_CLO)
        .runId(runId)
        .isOfficial(isOfficial)
        .isStale(isStale)
        .columns(columns)
        .rows(rows)
        .matrix(matrix)
        .build();
  }
}
