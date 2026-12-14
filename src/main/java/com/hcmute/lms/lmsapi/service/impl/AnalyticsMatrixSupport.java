package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AggregateResult;
import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsMatrixResponse;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsQueryRequest;
import com.hcmute.lms.lmsapi.dto.analytics.MatrixHeader;
import com.hcmute.lms.lmsapi.dto.analytics.MatrixMetricCell;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.enums.AccessType;
import com.hcmute.lms.lmsapi.enums.AnalyticsDimension;
import com.hcmute.lms.lmsapi.enums.AssessmentType;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.PiRepository;
import com.hcmute.lms.lmsapi.repository.PloRepository;
import com.hcmute.lms.lmsapi.repository.StudentRepository;
import com.hcmute.lms.lmsapi.service.ScopeAuthorizationService;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Component;

/**
 * Helper dùng chung cho các builder Analytics: lọc kết quả, phân trang cột, ghép ô và map header.
 */
@Component
@RequiredArgsConstructor
public class AnalyticsMatrixSupport {

  private final MongoTemplate mongoTemplate;
  private final CourseSectionRepository courseSectionRepository;
  private final CloRepository cloRepository;
  private final PiRepository piRepository;
  private final PloRepository ploRepository;
  private final AssessmentRepository assessmentRepository;
  private final StudentRepository studentRepository;
  private final ScopeAuthorizationService scopeAuthorizationService;
  private final AnalyticsScopeResolver scopeResolver;

  public AnalyticsMatrixResponse paginateStudentColumns(
      AnalyticsMatrixResponse response, int page, int size) {
    List<MatrixHeader> allColumns =
        response.getColumns() != null ? response.getColumns() : List.of();
    long totalElements = allColumns.size();
    int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / size);
    int from = (int) Math.min((long) page * size, totalElements);
    int to = (int) Math.min((long) from + size, totalElements);
    boolean isLast = totalElements == 0 || page >= totalPages - 1;

    List<MatrixHeader> pagedColumns = new ArrayList<>(allColumns.subList(from, to));
    List<List<MatrixMetricCell>> pagedMatrix = new ArrayList<>();
    if (response.getMatrix() != null) {
      for (List<MatrixMetricCell> row : response.getMatrix()) {
        int rowFrom = Math.min(from, row.size());
        int rowTo = Math.min(to, row.size());
        pagedMatrix.add(new ArrayList<>(row.subList(rowFrom, rowTo)));
      }
    }

    response.setColumns(pagedColumns);
    response.setMatrix(pagedMatrix);
    response.setPage(page);
    response.setSize(size);
    response.setTotalElements(totalElements);
    response.setTotalPages(totalPages);
    response.setLast(isLast);
    return response;
  }

  /**
   * Lọc dòng theo {@code subjectIds} và lọc dòng/cột theo {@code passed}. Ô còn lại giữ nguyên, nên
   * mẫu số và tỷ lệ của từng ô không đổi.
   */
  public static AnalyticsMatrixResponse applyResultFilters(
      AnalyticsMatrixResponse response, AnalyticsQueryRequest request) {
    boolean filterSubjects =
        request.getSubjectIds() != null
            && !request.getSubjectIds().isEmpty()
            && request.getDimension() != AnalyticsDimension.CURRICULUM_CLASSIFICATION;
    Boolean passed = request.getPassed();
    if (!filterSubjects && passed == null) {
      return response;
    }

    List<MatrixHeader> rows = response.getRows();
    List<MatrixHeader> columns = response.getColumns();
    List<List<MatrixMetricCell>> matrix = response.getMatrix();

    List<Integer> keptRows = new ArrayList<>();
    for (int i = 0; i < rows.size(); i++) {
      MatrixHeader row = rows.get(i);
      if (filterSubjects
          && !request.getSubjectIds().contains(row.getId())
          && !request.getSubjectIds().contains(row.getCode())) {
        continue;
      }
      if (passed != null && !rowHasMatch(matrix, i, passed)) {
        continue;
      }
      keptRows.add(i);
    }

    List<Integer> keptColumns = new ArrayList<>();
    for (int col = 0; col < columns.size(); col++) {
      final int c = col;
      if (passed == null
          || keptRows.stream().anyMatch(i -> cellMatchesPassed(cellAt(matrix, i, c), passed))) {
        keptColumns.add(col);
      }
    }

    List<List<MatrixMetricCell>> newMatrix = new ArrayList<>();
    for (int i : keptRows) {
      List<MatrixMetricCell> newRow = new ArrayList<>();
      for (int col : keptColumns) {
        newRow.add(cellAt(matrix, i, col));
      }
      newMatrix.add(newRow);
    }
    response.setRows(keptRows.stream().map(rows::get).toList());
    response.setColumns(keptColumns.stream().map(columns::get).toList());
    response.setMatrix(newMatrix);
    return response;
  }

  private static boolean rowHasMatch(List<List<MatrixMetricCell>> matrix, int row, boolean passed) {
    return row < matrix.size()
        && matrix.get(row).stream().anyMatch(cell -> cellMatchesPassed(cell, passed));
  }

  private static MatrixMetricCell cellAt(List<List<MatrixMetricCell>> matrix, int row, int col) {
    if (row >= matrix.size()) {
      return null;
    }
    List<MatrixMetricCell> r = matrix.get(row);
    return col < r.size() ? r.get(col) : null;
  }

  private static boolean cellMatchesPassed(MatrixMetricCell cell, boolean passed) {
    if (cell == null) {
      return false;
    }
    Integer count = passed ? cell.getPassed() : cell.getFailed();
    return count != null && count > 0;
  }

  public List<AggregateResult> filterAggregatesByAccessAndSections(
      List<AggregateResult> aggregates, AnalyticsQueryRequest request, UserPrincipal principal) {
    AnalyticsScopeResolver.RoleFlags roles = scopeResolver.resolveRoleFlags(principal);
    if (roles.isLecturer() && !roles.isPm() && !roles.isQa() && !roles.isAdmin()) {
      return aggregates.stream()
          .filter(
              a ->
                  a.getSectionId() != null
                      && scopeAuthorizationService.canAccessSection(
                          principal, a.getSectionId(), AccessType.READ))
          .toList();
    }
    if (request.getSectionIds() != null && !request.getSectionIds().isEmpty()) {
      return aggregates.stream()
          .filter(
              a -> a.getSectionId() != null && request.getSectionIds().contains(a.getSectionId()))
          .toList();
    }
    return aggregates;
  }

  public String resolveCourseId(AnalyticsQueryRequest request) {
    if (request.getCourseId() != null && !request.getCourseId().isBlank()) {
      return request.getCourseId().trim();
    }
    if (request.getSectionIds() != null && !request.getSectionIds().isEmpty()) {
      return courseSectionRepository
          .findById(request.getSectionIds().get(0))
          .map(CourseSection::getCourseId)
          .orElse(null);
    }
    return null;
  }

  public MatrixMetricCell toMetricCell(AggregateResult agg, boolean isOfficial, boolean isStale) {
    AggregateResult.Counts counts = agg.getCounts();
    int enrolled = counts != null ? safeCount(counts.getEnrolled()) : 0;
    int passed = counts != null ? safeCount(counts.getPassed()) : 0;
    int failed = counts != null ? safeCount(counts.getFailed()) : 0;
    return MatrixMetricCell.calculate(
        enrolled, passed, failed, agg.getMean(), agg.getPassRate(), isOfficial, isStale);
  }

  private int safeCount(Integer value) {
    return value != null ? value : 0;
  }

  public boolean matchesTerm(
      AggregateResult agg, String termId, Map<String, String> sectionToTermMap) {
    if (agg.getScope() != null && Objects.equals(agg.getScope().getTermId(), termId)) {
      return true;
    }
    return agg.getSectionId() != null
        && Objects.equals(sectionToTermMap.get(agg.getSectionId()), termId);
  }

  public List<MatrixHeader> toTermHeaders(List<Term> terms) {
    return terms.stream()
        .map(
            t -> {
              String name =
                  t.getAcademicYear() != null
                          && (t.getCode() == null || !t.getCode().startsWith(t.getAcademicYear()))
                      ? t.getAcademicYear() + " - " + t.getCode()
                      : t.getCode();
              return MatrixHeader.builder().id(t.getId()).code(t.getCode()).name(name).build();
            })
        .toList();
  }

  public List<MatrixHeader> toSectionHeaders(List<CourseSection> sections) {
    return sections.stream()
        .map(s -> MatrixHeader.builder().id(s.getId()).code(s.getCode()).name(s.getCode()).build())
        .toList();
  }

  public List<MatrixHeader> toCloHeaders(List<Clo> clos) {
    return clos.stream()
        .map(
            c ->
                MatrixHeader.builder()
                    .id(c.getId())
                    .code(c.getCode())
                    .name(c.getContentOriginal())
                    .bloomLevel(c.getBloomLevel())
                    .passThreshold(
                        c.getMeasurement() != null
                            ? c.getMeasurement().getDefaultPassThreshold()
                            : null)
                    .build())
        .toList();
  }

  public List<MatrixHeader> loadPloHeaders(String programVersionId) {
    return ploRepository.findByProgramVersionIdOrderByCodeAsc(programVersionId).stream()
        .map(
            plo ->
                MatrixHeader.builder()
                    .id(plo.getId())
                    .code(plo.getCode())
                    .passThreshold(plo.getPassThreshold())
                    .name(
                        plo.getContentSummary() != null
                            ? plo.getContentSummary()
                            : plo.getContentOriginal())
                    .build())
        .toList();
  }

  public List<MatrixHeader> loadPiHeaders(String programVersionId) {
    return piRepository.findByProgramVersionIdOrderByCodeAsc(programVersionId).stream()
        .map(
            pi ->
                MatrixHeader.builder()
                    .id(pi.getId())
                    .code(pi.getCode())
                    .passThreshold(pi.getPassThreshold())
                    .name(
                        pi.getContentShort() != null
                            ? pi.getContentShort()
                            : pi.getContentOriginal())
                    .build())
        .toList();
  }

  /**
   * Kết hợp nhiều bản ghi AggregateResult thành một ô chỉ số duy nhất, xử lý mẫu số bằng 0 nghiêm
   * ngặt (trả về null nếu evaluated == 0 hoặc enrolled == 0).
   */
  public MatrixMetricCell combineAggregates(
      List<AggregateResult> list, boolean isOfficial, boolean isStale) {
    if (list == null || list.isEmpty()) {
      return MatrixMetricCell.empty(isOfficial, isStale);
    }

    int totalEnrolled = 0;
    int totalPassed = 0;
    int totalFailed = 0;
    double weightedMeanSum = 0.0;
    int totalMeanEvaluated = 0;

    for (AggregateResult agg : list) {
      if (agg.getCounts() != null) {
        int e = safeCount(agg.getCounts().getEnrolled());
        int p = safeCount(agg.getCounts().getPassed());
        int f = safeCount(agg.getCounts().getFailed());
        totalEnrolled += e;
        totalPassed += p;
        totalFailed += f;

        int evaluated = p + f;
        if (evaluated > 0 && agg.getMean() != null) {
          weightedMeanSum += agg.getMean() * evaluated;
          totalMeanEvaluated += evaluated;
        }
      }
    }

    Double overallMean = totalMeanEvaluated > 0 ? (weightedMeanSum / totalMeanEvaluated) : null;

    return MatrixMetricCell.calculate(
        totalEnrolled, totalPassed, totalFailed, overallMean, null, isOfficial, isStale);
  }

  public List<List<MatrixMetricCell>> fillEmptyMatrix(
      int rowCount, int colCount, boolean isOfficial, boolean isStale) {
    List<List<MatrixMetricCell>> matrix = new ArrayList<>();
    for (int r = 0; r < rowCount; r++) {
      List<MatrixMetricCell> row = new ArrayList<>();
      for (int c = 0; c < colCount; c++) {
        row.add(MatrixMetricCell.empty(isOfficial, isStale));
      }
      matrix.add(row);
    }
    return matrix;
  }

  public List<Clo> findClosForCourse(String courseId) {
    if (courseId == null || courseId.isBlank()) {
      return Collections.emptyList();
    }
    return mongoTemplate.find(
        Query.query(Criteria.where("courseId").is(courseId.trim())), Clo.class);
  }

  public Map<String, String> buildSectionToTermMapByIds(Collection<String> sectionIds) {
    List<String> validIds = distinctValidIds(sectionIds);
    if (validIds.isEmpty()) {
      return Collections.emptyMap();
    }
    Map<String, String> map = new LinkedHashMap<>();
    for (CourseSection s : courseSectionRepository.findAllById(validIds)) {
      if (s.getId() != null && s.getTermId() != null) {
        map.put(s.getId(), s.getTermId());
      }
    }
    return map;
  }

  public Map<String, String> buildCloToCourseMapByIds(Collection<String> cloIds) {
    List<String> validIds = distinctValidIds(cloIds);
    if (validIds.isEmpty()) {
      return Collections.emptyMap();
    }
    Map<String, String> map = new LinkedHashMap<>();
    for (Clo c : cloRepository.findAllById(validIds)) {
      if (c.getId() != null && c.getCourseId() != null) {
        map.put(c.getId(), c.getCourseId());
      }
    }
    return map;
  }

  public Map<String, String> buildStudentToCohortMapByIds(Collection<String> studentIds) {
    if (studentIds == null || studentIds.isEmpty()) {
      return Collections.emptyMap();
    }
    List<String> validIds =
        studentIds.stream().filter(id -> id != null && !id.isBlank()).distinct().toList();
    if (validIds.isEmpty()) {
      return Collections.emptyMap();
    }
    Map<String, String> map = new LinkedHashMap<>();
    for (Student s : studentRepository.findAllById(validIds)) {
      if (s.getId() != null && s.getCohort() != null && !s.getCohort().isBlank()) {
        map.put(s.getId(), s.getCohort().trim());
      }
    }
    return map;
  }

  public Map<String, AssessmentType> buildAssessmentTypeMapByIds(Collection<String> assessmentIds) {
    List<String> validIds = distinctValidIds(assessmentIds);
    if (validIds.isEmpty()) {
      return Collections.emptyMap();
    }
    Map<String, AssessmentType> map = new LinkedHashMap<>();
    for (Assessment a : assessmentRepository.findAllById(validIds)) {
      if (a.getId() != null && a.getType() != null) {
        map.put(a.getId(), a.getType());
      }
    }
    return map;
  }

  private List<String> distinctValidIds(Collection<String> ids) {
    if (ids == null || ids.isEmpty()) {
      return Collections.emptyList();
    }
    return ids.stream().filter(id -> id != null && !id.isBlank()).distinct().toList();
  }
}
