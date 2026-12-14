package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Enrollment;
import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.document.StudentResult;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsMatrixResponse;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsQueryRequest;
import com.hcmute.lms.lmsapi.dto.analytics.MatrixHeader;
import com.hcmute.lms.lmsapi.dto.analytics.MatrixMetricCell;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.enums.AccessType;
import com.hcmute.lms.lmsapi.enums.AnalyticsDimension;
import com.hcmute.lms.lmsapi.enums.EnrollmentStatus;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.enums.ResultStatus;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.EnrollmentRepository;
import com.hcmute.lms.lmsapi.repository.StudentRepository;
import com.hcmute.lms.lmsapi.repository.StudentResultRepository;
import com.hcmute.lms.lmsapi.service.ScopeAuthorizationService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Chiến lược tổng hợp chiều 7: Phân tích kết quả theo từng sinh viên ({@code STUDENT}). */
@Component
@RequiredArgsConstructor
public class StudentAnalyticsBuilder implements AnalyticsDimensionBuilder {

  private final StudentResultRepository studentResultRepository;
  private final CourseSectionRepository courseSectionRepository;
  private final ScopeAuthorizationService scopeAuthorizationService;
  private final StudentRepository studentRepository;
  private final EnrollmentRepository enrollmentRepository;
  private final AnalyticsScopeResolver scopeResolver;
  private final AnalyticsMatrixSupport matrixSupport;

  @Override
  public AnalyticsDimension dimension() {
    return AnalyticsDimension.STUDENT;
  }

  @Override
  public AnalyticsMatrixResponse build(
      AnalyticsQueryRequest request, CalculationRun run, UserPrincipal principal) {
    String courseId = matrixSupport.resolveCourseId(request);

    ResultLevel level;
    List<MatrixHeader> rows = new ArrayList<>();

    if (courseId != null && !courseId.isBlank()) {
      level = ResultLevel.CLO;
      rows.addAll(matrixSupport.toCloHeaders(matrixSupport.findClosForCourse(courseId)));
    } else if (request.getProgramVersionId() != null && !request.getProgramVersionId().isBlank()) {
      level =
          request.getLevel() != null && request.getLevel() == ResultLevel.PI
              ? ResultLevel.PI
              : ResultLevel.PLO;
      if (level == ResultLevel.PI) {
        rows.addAll(matrixSupport.loadPiHeaders(request.getProgramVersionId()));
      } else {
        rows.addAll(matrixSupport.loadPloHeaders(request.getProgramVersionId()));
      }
    } else if (request.getSectionIds() != null && !request.getSectionIds().isEmpty()) {
      level = ResultLevel.CLO;
      CourseSection sec =
          courseSectionRepository.findById(request.getSectionIds().get(0)).orElse(null);
      if (sec != null && sec.getCourseId() != null) {
        rows.addAll(matrixSupport.toCloHeaders(matrixSupport.findClosForCourse(sec.getCourseId())));
      }
    } else {
      throw new IllegalArgumentException(
          "Cần chỉ định học phần (courseId), lớp học phần (sectionIds), hoặc phiên bản CTĐT (programVersionId) đối với chiều STUDENT");
    }

    boolean isOfficial = run != null && run.isOfficial();
    boolean isStale = run != null && run.isStale();
    String runId = run != null ? run.getId() : null;

    List<Student> students = resolveTargetStudents(request, courseId, run, level, principal);
    List<MatrixHeader> columns =
        students.stream()
            .map(
                s ->
                    MatrixHeader.builder()
                        .id(s.getId())
                        .code(s.getStudentCode())
                        .name(s.getFullName() != null ? s.getFullName() : s.getStudentCode())
                        .build())
            .toList();

    List<List<MatrixMetricCell>> matrix = new ArrayList<>();
    if (runId != null && !columns.isEmpty() && !rows.isEmpty()) {
      List<StudentResult> studentResults =
          studentResultRepository.findByRunIdAndLevel(runId, level);

      Map<String, StudentResult> resultMap = new LinkedHashMap<>();
      for (StudentResult sr : studentResults) {
        if (sr.getSubjectId() != null && sr.getStudentId() != null) {
          String key = sr.getSubjectId() + "#" + sr.getStudentId();
          resultMap.putIfAbsent(key, sr);
        }
      }

      for (MatrixHeader row : rows) {
        List<MatrixMetricCell> rowCells = new ArrayList<>();
        for (MatrixHeader col : columns) {
          String key = row.getId() + "#" + col.getId();
          StudentResult sr = resultMap.get(key);

          if (sr != null && sr.getStatus() == ResultStatus.COMPUTED && sr.getValue() != null) {
            int passed = Boolean.TRUE.equals(sr.getPassed()) ? 1 : 0;
            int failed = passed == 1 ? 0 : 1;
            Double mean = sr.getValue();
            rowCells.add(
                MatrixMetricCell.calculate(1, passed, failed, mean, null, isOfficial, isStale));
          } else if (sr != null && sr.getStatus() != ResultStatus.COMPUTED) {
            rowCells.add(
                MatrixMetricCell.builder()
                    .enrolled(1)
                    .evaluated(0)
                    .passed(0)
                    .failed(0)
                    .insufficientData(1)
                    .mean(null)
                    .passRate(null)
                    .passRateOfEnrolled(null)
                    .isOfficial(isOfficial)
                    .isStale(isStale)
                    .build());
          } else {
            rowCells.add(MatrixMetricCell.empty(isOfficial, isStale));
          }
        }
        matrix.add(rowCells);
      }
    } else {
      matrix = matrixSupport.fillEmptyMatrix(rows.size(), columns.size(), isOfficial, isStale);
    }

    return AnalyticsMatrixResponse.builder()
        .dimension(AnalyticsDimension.STUDENT)
        .level(level)
        .runId(runId)
        .isOfficial(isOfficial)
        .isStale(isStale)
        .columns(columns)
        .rows(rows)
        .matrix(matrix)
        .build();
  }

  private List<Student> resolveTargetStudents(
      AnalyticsQueryRequest request,
      String courseId,
      CalculationRun run,
      ResultLevel level,
      UserPrincipal principal) {
    AnalyticsScopeResolver.RoleFlags roles = scopeResolver.resolveRoleFlags(principal);

    List<CourseSection> sections;
    if (request.getSectionIds() != null && !request.getSectionIds().isEmpty()) {
      sections = courseSectionRepository.findAllById(request.getSectionIds());
    } else if (courseId != null && !courseId.isBlank()) {
      sections = courseSectionRepository.findByCourseId(courseId.trim());
      if (request.getTermIds() != null && !request.getTermIds().isEmpty()) {
        sections =
            sections.stream().filter(s -> request.getTermIds().contains(s.getTermId())).toList();
      }
    } else {
      sections = List.of();
    }

    if (!roles.hasGlobalReadAccess()) {
      sections =
          sections.stream()
              .filter(
                  s ->
                      scopeAuthorizationService.canAccessLoadedSection(
                          principal, s, AccessType.READ))
              .toList();
    }

    Set<String> scopeStudentIds = null;
    if (!sections.isEmpty()) {
      List<String> secIds = sections.stream().map(CourseSection::getId).toList();
      List<Enrollment> enrollments =
          enrollmentRepository.findBySectionIdInAndStatus(secIds, EnrollmentStatus.ENROLLED);
      scopeStudentIds =
          enrollments.stream()
              .map(Enrollment::getStudentId)
              .filter(Objects::nonNull)
              .collect(Collectors.toSet());
    } else if (run != null) {
      List<StudentResult> srs = studentResultRepository.findByRunIdAndLevel(run.getId(), level);
      scopeStudentIds =
          srs.stream()
              .map(StudentResult::getStudentId)
              .filter(Objects::nonNull)
              .collect(Collectors.toSet());
    }

    if (request.getStudentIds() != null && !request.getStudentIds().isEmpty()) {
      List<String> targetIds = request.getStudentIds();
      if (!roles.hasGlobalReadAccess() && scopeStudentIds != null) {
        targetIds = targetIds.stream().filter(scopeStudentIds::contains).toList();
      }
      if (targetIds.isEmpty()) {
        return List.of();
      }
      List<Student> list = studentRepository.findAllById(targetIds);
      list = new ArrayList<>(list);
      list.sort(
          Comparator.comparing(Student::getStudentCode, Comparator.nullsLast(String::compareTo)));
      return filterStudentsBySearch(list, request.getSearch());
    }

    if (request.getStudentId() != null && !request.getStudentId().isBlank()) {
      String targetId = request.getStudentId().trim();
      if (!roles.hasGlobalReadAccess()
          && scopeStudentIds != null
          && !scopeStudentIds.contains(targetId)) {
        return List.of();
      }
      List<Student> single = studentRepository.findById(targetId).map(List::of).orElse(List.of());
      return filterStudentsBySearch(single, request.getSearch());
    }

    if (scopeStudentIds != null && !scopeStudentIds.isEmpty()) {
      return filterStudentsBySearch(
          filterAndSortStudents(scopeStudentIds, request.getCohorts()), request.getSearch());
    }

    return List.of();
  }

  private List<Student> filterStudentsBySearch(List<Student> students, String search) {
    if (search == null || search.isBlank() || students.isEmpty()) {
      return students;
    }
    String keyword = search.trim().toLowerCase(Locale.ROOT);
    return students.stream()
        .filter(
            s ->
                (s.getStudentCode() != null
                        && s.getStudentCode().toLowerCase(Locale.ROOT).contains(keyword))
                    || (s.getFullName() != null
                        && s.getFullName().toLowerCase(Locale.ROOT).contains(keyword)))
        .toList();
  }

  private List<Student> filterAndSortStudents(Set<String> studentIds, List<String> cohorts) {
    if (studentIds == null || studentIds.isEmpty()) {
      return List.of();
    }
    List<Student> list = studentRepository.findAllById(studentIds);
    if (cohorts != null && !cohorts.isEmpty()) {
      list =
          list.stream()
              .filter(s -> s.getCohort() != null && cohorts.contains(s.getCohort()))
              .toList();
    }
    list = new ArrayList<>(list);
    list.sort(
        Comparator.comparing(Student::getStudentCode, Comparator.nullsLast(String::compareTo)));
    return list;
  }
}
