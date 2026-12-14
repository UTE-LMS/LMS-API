package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AggregateResult;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Plo;
import com.hcmute.lms.lmsapi.document.ProgramCourse;
import com.hcmute.lms.lmsapi.document.StudentResult;
import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsMatrixResponse;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsQueryRequest;
import com.hcmute.lms.lmsapi.dto.analytics.MatrixHeader;
import com.hcmute.lms.lmsapi.dto.analytics.MatrixMetricCell;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.enums.AccessType;
import com.hcmute.lms.lmsapi.enums.AnalyticsDimension;
import com.hcmute.lms.lmsapi.enums.CourseType;
import com.hcmute.lms.lmsapi.enums.CurriculumClassificationType;
import com.hcmute.lms.lmsapi.enums.PloCategory;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.repository.AggregateResultRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.PloRepository;
import com.hcmute.lms.lmsapi.repository.ProgramCourseRepository;
import com.hcmute.lms.lmsapi.repository.StudentResultRepository;
import com.hcmute.lms.lmsapi.repository.TermRepository;
import com.hcmute.lms.lmsapi.service.ScopeAuthorizationService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Chiến lược tổng hợp chiều 5: Phân loại khung CTĐT ({@code CURRICULUM_CLASSIFICATION}) gồm {@code
 * PLO_CATEGORY}, {@code COURSE_TYPE}, {@code BLOOM_LEVEL}.
 */
@Component
@RequiredArgsConstructor
public class CurriculumClassificationAnalyticsBuilder implements AnalyticsDimensionBuilder {

  private final AggregateResultRepository aggregateResultRepository;
  private final StudentResultRepository studentResultRepository;
  private final CourseSectionRepository courseSectionRepository;
  private final TermRepository termRepository;
  private final ProgramCourseRepository programCourseRepository;
  private final PloRepository ploRepository;
  private final ScopeAuthorizationService scopeAuthorizationService;
  private final AnalyticsScopeResolver scopeResolver;
  private final AnalyticsMatrixSupport matrixSupport;
  private final CohortAnalyticsSupport cohortSupport;

  @Override
  public AnalyticsDimension dimension() {
    return AnalyticsDimension.CURRICULUM_CLASSIFICATION;
  }

  @Override
  public AnalyticsMatrixResponse build(
      AnalyticsQueryRequest request, CalculationRun run, UserPrincipal principal) {
    CurriculumClassificationType classificationType =
        request.getClassificationType() != null
            ? request.getClassificationType()
            : CurriculumClassificationType.PLO_CATEGORY;

    boolean isOfficial = run != null && run.isOfficial();
    boolean isStale = run != null && run.isStale();
    String runId = run != null ? run.getId() : null;

    List<MatrixHeader> rows = new ArrayList<>();
    List<MatrixHeader> columns = new ArrayList<>();
    List<List<MatrixMetricCell>> matrix = new ArrayList<>();

    switch (classificationType) {
      case PLO_CATEGORY ->
          buildPloCategory(request, runId, isOfficial, isStale, rows, columns, matrix);
      case COURSE_TYPE ->
          buildCourseType(request, runId, isOfficial, isStale, rows, columns, matrix);
      case BLOOM_LEVEL ->
          buildBloomLevel(request, principal, runId, isOfficial, isStale, rows, columns, matrix);
    }

    ResultLevel responseLevel =
        classificationType == CurriculumClassificationType.PLO_CATEGORY
            ? ResultLevel.PLO
            : ResultLevel.CLO;

    return AnalyticsMatrixResponse.builder()
        .dimension(AnalyticsDimension.CURRICULUM_CLASSIFICATION)
        .level(responseLevel)
        .runId(runId)
        .isOfficial(isOfficial)
        .isStale(isStale)
        .columns(columns)
        .rows(rows)
        .matrix(matrix)
        .build();
  }

  private void buildPloCategory(
      AnalyticsQueryRequest request,
      String runId,
      boolean isOfficial,
      boolean isStale,
      List<MatrixHeader> rows,
      List<MatrixHeader> columns,
      List<List<MatrixMetricCell>> matrix) {
    rows.add(
        MatrixHeader.builder()
            .id("GENERAL")
            .code("GENERAL")
            .name("Chuẩn đầu ra chung (General PLO)")
            .build());
    rows.add(
        MatrixHeader.builder()
            .id("SPECIALIZED")
            .code("SPECIALIZED")
            .name("Chuẩn đầu ra chuyên ngành (Specialized PLO)")
            .build());
    rows.add(
        MatrixHeader.builder()
            .id("UNSPECIFIED")
            .code("UNSPECIFIED")
            .name("Chưa phân loại (Unspecified PLO)")
            .build());

    boolean hasProgramRun = runId != null && request.getProgramVersionId() != null;
    List<AggregateResult> aggregates =
        hasProgramRun
            ? aggregateResultRepository.findByRunIdAndLevel(runId, ResultLevel.PLO)
            : List.of();
    List<StudentResult> studentResults =
        hasProgramRun
            ? studentResultRepository.findByRunIdAndLevel(runId, ResultLevel.PLO)
            : List.of();
    Map<String, String> studentToCohortMap = cohortSupport.buildStudentToCohortMap(studentResults);

    List<String> cohorts =
        cohortSupport.resolveCohortColumns(
            request,
            request.getProgramVersionId(),
            aggregates,
            studentToCohortMap,
            List.of("K23", "K24", "K25"));
    cohorts.stream()
        .map(c -> MatrixHeader.builder().id(c).code(c).name("Khóa " + c).build())
        .forEach(columns::add);

    if (hasProgramRun) {
      List<Plo> plos =
          ploRepository.findByProgramVersionIdOrderByCodeAsc(request.getProgramVersionId());

      for (MatrixHeader row : rows) {
        PloCategory cat = PloCategory.valueOf(row.getId());
        Set<String> ploIdsInCat =
            plos.stream()
                .filter(
                    p ->
                        (p.getCategory() == null && cat == PloCategory.UNSPECIFIED)
                            || p.getCategory() == cat)
                .map(Plo::getId)
                .collect(Collectors.toSet());

        List<MatrixMetricCell> rowCells = new ArrayList<>();
        for (MatrixHeader col : columns) {
          String cohort = col.getId();
          List<AggregateResult> matched =
              aggregates.stream()
                  .filter(a -> ploIdsInCat.contains(a.getSubjectId()))
                  .filter(
                      a ->
                          a.getScope() != null
                              && a.getScope().getCohort() != null
                              && Objects.equals(a.getScope().getCohort().trim(), cohort))
                  .toList();

          if (!matched.isEmpty()) {
            rowCells.add(matrixSupport.combineAggregates(matched, isOfficial, isStale));
          } else {
            List<StudentResult> studentMatches =
                studentResults.stream()
                    .filter(sr -> ploIdsInCat.contains(sr.getSubjectId()))
                    .filter(sr -> Objects.equals(studentToCohortMap.get(sr.getStudentId()), cohort))
                    .toList();
            rowCells.add(
                cohortSupport.summarizeStudentResults(studentMatches, isOfficial, isStale));
          }
        }
        matrix.add(rowCells);
      }
    } else {
      matrix.addAll(
          matrixSupport.fillEmptyMatrix(rows.size(), columns.size(), isOfficial, isStale));
    }
  }

  private void buildCourseType(
      AnalyticsQueryRequest request,
      String runId,
      boolean isOfficial,
      boolean isStale,
      List<MatrixHeader> rows,
      List<MatrixHeader> columns,
      List<List<MatrixMetricCell>> matrix) {
    rows.add(
        MatrixHeader.builder()
            .id("COMPULSORY")
            .code("COMPULSORY")
            .name("Học phần bắt buộc (Compulsory)")
            .build());
    rows.add(
        MatrixHeader.builder()
            .id("ELECTIVE")
            .code("ELECTIVE")
            .name("Học phần tự chọn (Elective)")
            .build());

    List<Term> terms =
        request.getTermIds() != null && !request.getTermIds().isEmpty()
            ? termRepository.findAllById(request.getTermIds())
            : termRepository.findAllByOrderBySortOrderDesc();
    columns.addAll(matrixSupport.toTermHeaders(terms));

    if (runId != null && request.getProgramVersionId() != null) {
      List<ProgramCourse> pcs =
          programCourseRepository.findByProgramVersionIdOrderBySemesterAscCourseIdAsc(
              request.getProgramVersionId());
      List<AggregateResult> aggregates =
          aggregateResultRepository.findByRunIdAndLevel(runId, ResultLevel.CLO);
      Map<String, String> sectionToTermMap =
          matrixSupport.buildSectionToTermMapByIds(
              aggregates.stream().map(AggregateResult::getSectionId).toList());
      Map<String, String> cloToCourseMap =
          matrixSupport.buildCloToCourseMapByIds(
              aggregates.stream().map(AggregateResult::getSubjectId).toList());

      for (MatrixHeader row : rows) {
        CourseType targetType = CourseType.valueOf(row.getId());
        Set<String> courseIdsInType =
            pcs.stream()
                .filter(pc -> pc.getType() == targetType)
                .map(ProgramCourse::getCourseId)
                .collect(Collectors.toSet());

        List<MatrixMetricCell> rowCells = new ArrayList<>();
        for (MatrixHeader col : columns) {
          String termId = col.getId();
          List<AggregateResult> matched =
              aggregates.stream()
                  .filter(
                      a -> {
                        String cId = cloToCourseMap.get(a.getSubjectId());
                        return cId != null && courseIdsInType.contains(cId);
                      })
                  .filter(a -> matrixSupport.matchesTerm(a, termId, sectionToTermMap))
                  .toList();

          rowCells.add(matrixSupport.combineAggregates(matched, isOfficial, isStale));
        }
        matrix.add(rowCells);
      }
    } else {
      matrix.addAll(
          matrixSupport.fillEmptyMatrix(rows.size(), columns.size(), isOfficial, isStale));
    }
  }

  private void buildBloomLevel(
      AnalyticsQueryRequest request,
      UserPrincipal principal,
      String runId,
      boolean isOfficial,
      boolean isStale,
      List<MatrixHeader> rows,
      List<MatrixHeader> columns,
      List<List<MatrixMetricCell>> matrix) {
    String[] bloomLabels = {
      "Nhớ (Remember)",
      "Hiểu (Understand)",
      "Vận dụng (Apply)",
      "Phân tích (Analyze)",
      "Đánh giá (Evaluate)",
      "Sáng tạo (Create)"
    };
    for (int i = 1; i <= 6; i++) {
      rows.add(
          MatrixHeader.builder()
              .id("BLOOM_" + i)
              .code("BLOOM_" + i)
              .name("Mức " + i + ": " + bloomLabels[i - 1])
              .bloomLevel(i)
              .build());
    }

    if (request.getCourseId() != null) {
      List<CourseSection> sections = courseSectionRepository.findByCourseId(request.getCourseId());
      AnalyticsScopeResolver.RoleFlags roles = scopeResolver.resolveRoleFlags(principal);
      if (roles.isLecturer() && !roles.isPm() && !roles.isQa() && !roles.isAdmin()) {
        sections =
            sections.stream()
                .filter(
                    s ->
                        scopeAuthorizationService.canAccessLoadedSection(
                            principal, s, AccessType.READ))
                .toList();
      }
      columns.addAll(matrixSupport.toSectionHeaders(sections));
    } else {
      columns.addAll(matrixSupport.toTermHeaders(termRepository.findAllByOrderBySortOrderDesc()));
    }

    if (runId != null) {
      List<Clo> clos = matrixSupport.findClosForCourse(request.getCourseId());
      Map<Integer, Set<String>> closByBloom =
          clos.stream()
              .filter(c -> c.getBloomLevel() != null)
              .collect(
                  Collectors.groupingBy(
                      Clo::getBloomLevel, Collectors.mapping(Clo::getId, Collectors.toSet())));

      List<AggregateResult> aggregates =
          aggregateResultRepository.findByRunIdAndLevel(runId, ResultLevel.CLO);
      aggregates =
          matrixSupport.filterAggregatesByAccessAndSections(aggregates, request, principal);

      for (MatrixHeader row : rows) {
        int levelNum = row.getBloomLevel();
        Set<String> cloIdsAtLevel = closByBloom.getOrDefault(levelNum, Collections.emptySet());

        List<MatrixMetricCell> rowCells = new ArrayList<>();
        for (MatrixHeader col : columns) {
          List<AggregateResult> matched =
              aggregates.stream()
                  .filter(a -> cloIdsAtLevel.contains(a.getSubjectId()))
                  .filter(
                      a ->
                          Objects.equals(a.getSectionId(), col.getId())
                              || (a.getScope() != null
                                  && Objects.equals(a.getScope().getTermId(), col.getId())))
                  .toList();

          rowCells.add(matrixSupport.combineAggregates(matched, isOfficial, isStale));
        }
        matrix.add(rowCells);
      }
    } else {
      matrix.addAll(
          matrixSupport.fillEmptyMatrix(rows.size(), columns.size(), isOfficial, isStale));
    }
  }
}
