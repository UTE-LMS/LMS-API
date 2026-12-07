package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AggregateResult;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Plo;
import com.hcmute.lms.lmsapi.document.ProgramCourse;
import com.hcmute.lms.lmsapi.document.ProgramVersion;
import com.hcmute.lms.lmsapi.document.StudentResult;
import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.dto.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsMatrixResponse;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsQueryRequest;
import com.hcmute.lms.lmsapi.dto.analytics.MatrixHeader;
import com.hcmute.lms.lmsapi.dto.analytics.MatrixMetricCell;
import com.hcmute.lms.lmsapi.enums.AccessType;
import com.hcmute.lms.lmsapi.enums.AnalyticsDimension;
import com.hcmute.lms.lmsapi.enums.CourseType;
import com.hcmute.lms.lmsapi.enums.CurriculumClassificationType;
import com.hcmute.lms.lmsapi.enums.PloCategory;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.enums.ResultStatus;
import com.hcmute.lms.lmsapi.repository.AggregateResultRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.PloRepository;
import com.hcmute.lms.lmsapi.repository.ProgramCourseRepository;
import com.hcmute.lms.lmsapi.repository.ProgramVersionRepository;
import com.hcmute.lms.lmsapi.repository.StudentResultRepository;
import com.hcmute.lms.lmsapi.repository.TermRepository;
import com.hcmute.lms.lmsapi.service.ScopeAuthorizationService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Builder tổng hợp 3 chiều phân tích cấp CTĐT / thời gian: TIME_TERM, COHORT, CLASSIFICATION. */
@Component
@RequiredArgsConstructor
public class ProgramAnalyticsMatrixBuilder {

  private final AggregateResultRepository aggregateResultRepository;
  private final StudentResultRepository studentResultRepository;
  private final CourseSectionRepository courseSectionRepository;
  private final TermRepository termRepository;
  private final ProgramCourseRepository programCourseRepository;
  private final PloRepository ploRepository;
  private final ProgramVersionRepository programVersionRepository;
  private final ScopeAuthorizationService scopeAuthorizationService;
  private final AnalyticsScopeResolver scopeResolver;
  private final AnalyticsMatrixSupport matrixSupport;

  // =========================================================================
  // CHIỀU 1: XU HƯỚNG THỜI GIAN / HỌC KỲ (TIME_TERM)
  // =========================================================================

  public AnalyticsMatrixResponse buildTimeTermMatrix(
      AnalyticsQueryRequest request, CalculationRun run, UserPrincipal principal) {
    // Tự động suy ra courseId từ lớp đầu tiên nếu courseId bị trống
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

    // 1. Xác định các cột: Các học kỳ (Terms)
    List<Term> terms =
        request.getTermIds() != null && !request.getTermIds().isEmpty()
            ? termRepository.findAllById(request.getTermIds())
            : termRepository.findAllByOrderBySortOrderDesc();
    List<MatrixHeader> columns = matrixSupport.toTermHeaders(terms);

    // 2. Xác định các dòng: CLO, PI, hoặc PLO
    List<MatrixHeader> rows = new ArrayList<>();
    if (level == ResultLevel.CLO) {
      rows.addAll(
          matrixSupport.toCloHeaders(matrixSupport.findClosForCourse(request.getCourseId())));
    } else if (level == ResultLevel.PLO && request.getProgramVersionId() != null) {
      rows.addAll(matrixSupport.loadPloHeaders(request.getProgramVersionId()));
    } else if (level == ResultLevel.PI && request.getProgramVersionId() != null) {
      rows.addAll(matrixSupport.loadPiHeaders(request.getProgramVersionId()));
    }

    // 3. Tổng hợp ô ma trận [dòng = subject, cột = term]
    List<List<MatrixMetricCell>> matrix = new ArrayList<>();
    if (runId != null) {
      List<AggregateResult> allAggregates =
          aggregateResultRepository.findByRunIdAndLevel(runId, level);
      allAggregates =
          matrixSupport.filterAggregatesByAccessAndSections(allAggregates, request, principal);

      // Tra cứu termId của section nếu aggregateResult chưa gắn sẵn scope.termId
      Map<String, String> sectionToTermMap = matrixSupport.buildSectionToTermMap();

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

  // =========================================================================
  // CHIỀU 3: ĐỐI SÁNH THEO KHÓA TUYỂN SINH (COHORT)
  // =========================================================================

  public AnalyticsMatrixResponse buildCohortMatrix(
      AnalyticsQueryRequest request, CalculationRun run) {
    String programVersionId = request.getProgramVersionId();
    if (programVersionId == null || programVersionId.isBlank()) {
      throw new IllegalArgumentException(
          "Phiên bản CTĐT (programVersionId) là bắt buộc đối với chiều COHORT");
    }

    ResultLevel level = request.getLevel() != null ? request.getLevel() : ResultLevel.PLO;
    boolean isOfficial = run != null && run.isOfficial();
    boolean isStale = run != null && run.isStale();
    String runId = run != null ? run.getId() : null;

    // 1. Xác định các cột: Các khóa tuyển sinh (Cohorts)
    List<String> cohorts = request.getCohorts();
    if (cohorts == null || cohorts.isEmpty()) {
      ProgramVersion pv = programVersionRepository.findById(programVersionId).orElse(null);
      if (pv != null && pv.getApplicableCohort() != null && !pv.getApplicableCohort().isBlank()) {
        cohorts = List.of(pv.getApplicableCohort().trim());
      } else {
        cohorts = List.of("K21", "K22", "K23", "K24", "K25");
      }
    }

    List<MatrixHeader> columns =
        cohorts.stream()
            .map(c -> MatrixHeader.builder().id(c).code(c).name("Khóa " + c).build())
            .toList();

    // 2. Xác định các dòng: PLO hoặc PI
    List<MatrixHeader> rows =
        level == ResultLevel.PLO
            ? matrixSupport.loadPloHeaders(programVersionId)
            : matrixSupport.loadPiHeaders(programVersionId);

    // 3. Tổng hợp ô ma trận [dòng = PLO/PI, cột = Cohort]
    List<List<MatrixMetricCell>> matrix = new ArrayList<>();
    if (runId != null) {
      List<AggregateResult> aggregates =
          aggregateResultRepository.findByRunIdAndLevel(runId, level);

      // Tra cứu studentId sang cohort để dự phòng khi lượt tính không phân rã theo cohort trong
      // aggregate_results
      Map<String, String> studentToCohortMap =
          matrixSupport.buildStudentToCohortMap(programVersionId);
      List<StudentResult> studentResults =
          studentResultRepository.findByRunIdAndLevel(runId, level);

      for (MatrixHeader row : rows) {
        List<MatrixMetricCell> rowCells = new ArrayList<>();
        for (MatrixHeader col : columns) {
          String cohort = col.getId();

          // Thử tra cứu từ aggregate_results trước
          Optional<AggregateResult> aggOpt =
              aggregates.stream()
                  .filter(
                      a ->
                          Objects.equals(a.getSubjectId(), row.getId())
                              && a.getScope() != null
                              && Objects.equals(a.getScope().getCohort(), cohort))
                  .findFirst();

          if (aggOpt.isPresent()) {
            rowCells.add(matrixSupport.toMetricCell(aggOpt.get(), isOfficial, isStale));
          } else {
            // Tổng hợp từ student_results theo cohort của sinh viên
            List<StudentResult> studentMatches =
                studentResults.stream()
                    .filter(sr -> Objects.equals(sr.getSubjectId(), row.getId()))
                    .filter(sr -> Objects.equals(studentToCohortMap.get(sr.getStudentId()), cohort))
                    .toList();

            if (!studentMatches.isEmpty()) {
              int enrolled = studentMatches.size();
              int evaluated =
                  (int)
                      studentMatches.stream()
                          .filter(
                              sr ->
                                  sr.getStatus() == ResultStatus.COMPUTED && sr.getValue() != null)
                          .count();
              int passed =
                  (int)
                      studentMatches.stream()
                          .filter(sr -> Boolean.TRUE.equals(sr.getPassed()))
                          .count();
              int failed = Math.max(0, evaluated - passed);
              Double mean =
                  evaluated > 0
                      ? studentMatches.stream()
                          .filter(
                              sr ->
                                  sr.getStatus() == ResultStatus.COMPUTED && sr.getValue() != null)
                          .mapToDouble(StudentResult::getValue)
                          .average()
                          .orElse(0.0)
                      : null;

              rowCells.add(
                  MatrixMetricCell.calculate(
                      enrolled, passed, failed, mean, null, isOfficial, isStale));
            } else {
              rowCells.add(MatrixMetricCell.empty(isOfficial, isStale));
            }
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

  // =========================================================================
  // CHIỀU 5: PHÂN LOẠI KHUNG CHƯƠNG TRÌNH ĐÀO TẠO (CURRICULUM_CLASSIFICATION)
  // =========================================================================

  public AnalyticsMatrixResponse buildCurriculumClassificationMatrix(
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
      case PLO_CATEGORY -> {
        // Dòng: Các nhóm PLO Category (GENERAL, SPECIALIZED, UNSPECIFIED)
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

        // Cột: Các khóa tuyển sinh hoặc học kỳ
        List<String> cohorts =
            request.getCohorts() != null && !request.getCohorts().isEmpty()
                ? request.getCohorts()
                : List.of("K23", "K24", "K25");
        columns =
            cohorts.stream()
                .map(c -> MatrixHeader.builder().id(c).code(c).name("Khóa " + c).build())
                .toList();

        if (runId != null && request.getProgramVersionId() != null) {
          List<Plo> plos =
              ploRepository.findByProgramVersionIdOrderByCodeAsc(request.getProgramVersionId());
          List<AggregateResult> aggregates =
              aggregateResultRepository.findByRunIdAndLevel(runId, ResultLevel.PLO);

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
                                  && Objects.equals(a.getScope().getCohort(), cohort))
                      .toList();

              rowCells.add(matrixSupport.combineAggregates(matched, isOfficial, isStale));
            }
            matrix.add(rowCells);
          }
        } else {
          matrix = matrixSupport.fillEmptyMatrix(rows.size(), columns.size(), isOfficial, isStale);
        }
      }

      case COURSE_TYPE -> {
        // Dòng: Tính chất học phần (COMPULSORY vs ELECTIVE)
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

        // Cột: Các học kỳ
        List<Term> terms =
            request.getTermIds() != null && !request.getTermIds().isEmpty()
                ? termRepository.findAllById(request.getTermIds())
                : termRepository.findAllByOrderBySortOrderDesc();
        columns = matrixSupport.toTermHeaders(terms);

        if (runId != null && request.getProgramVersionId() != null) {
          List<ProgramCourse> pcs =
              programCourseRepository.findByProgramVersionIdOrderBySemesterAscCourseIdAsc(
                  request.getProgramVersionId());
          List<AggregateResult> aggregates =
              aggregateResultRepository.findByRunIdAndLevel(runId, ResultLevel.CLO);
          Map<String, String> sectionToTermMap = matrixSupport.buildSectionToTermMap();
          Map<String, String> cloToCourseMap = matrixSupport.buildCloToCourseMap();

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
          matrix = matrixSupport.fillEmptyMatrix(rows.size(), columns.size(), isOfficial, isStale);
        }
      }

      case BLOOM_LEVEL -> {
        // Dòng: 6 thang nhận thức Bloom (1 đến 6) - Bất biến: chỉ gom nhóm, không quy đổi điểm số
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

        // Cột: Các học kỳ hoặc các lớp
        if (request.getCourseId() != null) {
          List<CourseSection> sections =
              courseSectionRepository.findByCourseId(request.getCourseId());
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
          columns = matrixSupport.toSectionHeaders(sections);
        } else {
          columns = matrixSupport.toTermHeaders(termRepository.findAllByOrderBySortOrderDesc());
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
          matrix = matrixSupport.fillEmptyMatrix(rows.size(), columns.size(), isOfficial, isStale);
        }
      }
    }

    return AnalyticsMatrixResponse.builder()
        .dimension(AnalyticsDimension.CURRICULUM_CLASSIFICATION)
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
