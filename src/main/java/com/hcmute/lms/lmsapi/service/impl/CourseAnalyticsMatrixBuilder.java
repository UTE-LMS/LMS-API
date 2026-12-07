package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AggregateResult;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Enrollment;
import com.hcmute.lms.lmsapi.document.ProgramCourse;
import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.document.StudentResult;
import com.hcmute.lms.lmsapi.document.User;
import com.hcmute.lms.lmsapi.dto.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsMatrixResponse;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsQueryRequest;
import com.hcmute.lms.lmsapi.dto.analytics.MatrixHeader;
import com.hcmute.lms.lmsapi.dto.analytics.MatrixMetricCell;
import com.hcmute.lms.lmsapi.enums.AccessType;
import com.hcmute.lms.lmsapi.enums.AnalyticsDimension;
import com.hcmute.lms.lmsapi.enums.AssessmentType;
import com.hcmute.lms.lmsapi.enums.EnrollmentStatus;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.enums.ResultStatus;
import com.hcmute.lms.lmsapi.repository.AggregateResultRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.EnrollmentRepository;
import com.hcmute.lms.lmsapi.repository.ProgramCourseRepository;
import com.hcmute.lms.lmsapi.repository.StudentRepository;
import com.hcmute.lms.lmsapi.repository.StudentResultRepository;
import com.hcmute.lms.lmsapi.repository.UserRepository;
import com.hcmute.lms.lmsapi.service.ScopeAuthorizationService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * Builder tổng hợp 4 chiều phân tích cấp học phần / lớp / sinh viên: COURSE_SECTIONS,
 * ASSESSMENT_COMPONENT, COURSE_LECTURER và STUDENT.
 */
@Component
@RequiredArgsConstructor
public class CourseAnalyticsMatrixBuilder {

  private final MongoTemplate mongoTemplate;
  private final AggregateResultRepository aggregateResultRepository;
  private final StudentResultRepository studentResultRepository;
  private final CourseSectionRepository courseSectionRepository;
  private final ProgramCourseRepository programCourseRepository;
  private final ScopeAuthorizationService scopeAuthorizationService;
  private final UserRepository userRepository;
  private final StudentRepository studentRepository;
  private final EnrollmentRepository enrollmentRepository;
  private final AnalyticsScopeResolver scopeResolver;
  private final AnalyticsMatrixSupport matrixSupport;

  // =========================================================================
  // CHIỀU 2: SO SÁNH CÁC LỚP TRONG CÙNG HỌC PHẦN (COURSE_SECTIONS)
  // =========================================================================

  public AnalyticsMatrixResponse buildCourseSectionsMatrix(
      AnalyticsQueryRequest request, CalculationRun run, UserPrincipal principal) {
    String courseId = matrixSupport.resolveCourseId(request);

    if (courseId == null || courseId.isBlank()) {
      throw new IllegalArgumentException(
          "Học phần (courseId) là bắt buộc đối với chiều COURSE_SECTIONS");
    }

    boolean isOfficial = run != null && run.isOfficial();
    boolean isStale = run != null && run.isStale();
    String runId = run != null ? run.getId() : null;

    // 1. Xác định các cột: Các lớp học phần (Parallel Sections)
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

    // Lọc lại các lớp mà người dùng có quyền đọc (fail-closed cho Giảng viên)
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

    // 2. Xác định các dòng: Danh sách CLO của học phần
    List<MatrixHeader> rows = matrixSupport.toCloHeaders(matrixSupport.findClosForCourse(courseId));

    // 3. Tổng hợp ô ma trận [dòng = CLO, cột = Lớp]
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

  // =========================================================================
  // CHIỀU 4: PHÂN RÃ THEO THÀNH PHẦN ĐÁNH GIÁ (ASSESSMENT_COMPONENT)
  // =========================================================================

  public AnalyticsMatrixResponse buildAssessmentComponentMatrix(
      AnalyticsQueryRequest request, CalculationRun run, UserPrincipal principal) {
    boolean isOfficial = run != null && run.isOfficial();
    boolean isStale = run != null && run.isStale();
    String runId = run != null ? run.getId() : null;

    // 1. Xác định các cột: Các loại bài đánh giá (Assessment Types)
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

    // 2. Xác định các dòng: Danh sách CLO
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

    // 3. Tổng hợp ô ma trận [dòng = CLO, cột = AssessmentType]
    List<List<MatrixMetricCell>> matrix = new ArrayList<>();
    if (runId != null) {
      List<AggregateResult> aggregates =
          aggregateResultRepository.findByRunIdAndLevel(runId, ResultLevel.ASSESSMENT_CLO);
      aggregates =
          matrixSupport.filterAggregatesByAccessAndSections(aggregates, request, principal);

      // Tra cứu assessmentId -> AssessmentType
      Map<String, AssessmentType> assessmentTypeMap = matrixSupport.buildAssessmentTypeMap();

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

  // =========================================================================
  // CHIỀU 6: ĐÁNH GIÁ HIỆU QUẢ GIẢNG DẠY MÔN HỌC THEO GIẢNG VIÊN (COURSE_LECTURER)
  // =========================================================================

  public AnalyticsMatrixResponse buildCourseLecturerMatrix(
      AnalyticsQueryRequest request, CalculationRun run, UserPrincipal principal) {
    String courseId = matrixSupport.resolveCourseId(request);

    if (courseId == null || courseId.isBlank()) {
      throw new IllegalArgumentException(
          "Học phần (courseId) là bắt buộc đối với chiều COURSE_LECTURER");
    }

    boolean isOfficial = run != null && run.isOfficial();
    boolean isStale = run != null && run.isStale();
    String runId = run != null ? run.getId() : null;

    // 1. Xác định các lớp học phần
    List<CourseSection> sections;
    if (request.getSectionIds() != null && !request.getSectionIds().isEmpty()) {
      sections = courseSectionRepository.findAllById(request.getSectionIds());
    } else {
      sections = courseSectionRepository.findByCourseId(courseId.trim());
      if (request.getTermIds() != null && !request.getTermIds().isEmpty()) {
        sections =
            sections.stream().filter(s -> request.getTermIds().contains(s.getTermId())).toList();
      }
    }

    // 2. Xác định danh sách giảng viên phụ trách (Cột)
    AnalyticsScopeResolver.RoleFlags roles = scopeResolver.resolveRoleFlags(principal);
    boolean isLecturerOnly =
        roles.isLecturer() && !roles.isPm() && !roles.isQa() && !roles.isAdmin();

    Set<String> uniqueLecturerIds =
        sections.stream()
            .map(CourseSection::getLecturerIds)
            .filter(Objects::nonNull)
            .flatMap(List::stream)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());

    List<String> targetLecturerIds;
    if (isLecturerOnly) {
      targetLecturerIds = List.of(principal.getId());
    } else if (request.getLecturerId() != null && !request.getLecturerId().isBlank()) {
      targetLecturerIds = List.of(request.getLecturerId().trim());
    } else if (request.getLecturerIds() != null && !request.getLecturerIds().isEmpty()) {
      targetLecturerIds =
          request.getLecturerIds().stream().filter(uniqueLecturerIds::contains).toList();
    } else {
      targetLecturerIds = new ArrayList<>(uniqueLecturerIds);
    }

    List<User> lecturers =
        targetLecturerIds.isEmpty() ? List.of() : userRepository.findAllById(targetLecturerIds);
    lecturers = new ArrayList<>(lecturers);
    lecturers.sort(
        Comparator.comparing(User::getUsername, Comparator.nullsLast(String::compareTo)));

    List<MatrixHeader> columns =
        lecturers.stream()
            .map(
                u ->
                    MatrixHeader.builder()
                        .id(u.getId())
                        .code(u.getUsername())
                        .name(u.getFullName() != null ? u.getFullName() : u.getUsername())
                        .build())
            .toList();

    // 3. Dòng là các CLO của học phần
    List<MatrixHeader> rows = matrixSupport.toCloHeaders(matrixSupport.findClosForCourse(courseId));

    // 4. Tổng hợp ô ma trận [dòng = CLO, cột = Giảng viên]
    List<List<MatrixMetricCell>> matrix = new ArrayList<>();
    if (runId != null) {
      List<AggregateResult> aggregates =
          aggregateResultRepository.findByRunIdAndLevel(runId, ResultLevel.CLO);

      for (MatrixHeader row : rows) {
        List<MatrixMetricCell> rowCells = new ArrayList<>();
        for (MatrixHeader col : columns) {
          String lecturerId = col.getId();
          List<String> assignedSectionIds =
              sections.stream()
                  .filter(
                      s -> s.getLecturerIds() != null && s.getLecturerIds().contains(lecturerId))
                  .map(CourseSection::getId)
                  .toList();

          List<AggregateResult> matched =
              aggregates.stream()
                  .filter(
                      a ->
                          Objects.equals(a.getSubjectId(), row.getId())
                              && assignedSectionIds.contains(a.getSectionId()))
                  .toList();

          rowCells.add(matrixSupport.combineAggregates(matched, isOfficial, isStale));
        }
        matrix.add(rowCells);
      }
    } else {
      matrix = matrixSupport.fillEmptyMatrix(rows.size(), columns.size(), isOfficial, isStale);
    }

    return AnalyticsMatrixResponse.builder()
        .dimension(AnalyticsDimension.COURSE_LECTURER)
        .level(ResultLevel.CLO)
        .runId(runId)
        .isOfficial(isOfficial)
        .isStale(isStale)
        .columns(columns)
        .rows(rows)
        .matrix(matrix)
        .build();
  }

  // =========================================================================
  // CHIỀU 7: PHÂN TÍCH KẾT QUẢ THEO SINH VIÊN (STUDENT)
  // =========================================================================

  public AnalyticsMatrixResponse buildStudentMatrix(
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

    // 1. Xác định danh sách sinh viên mục tiêu (Cột)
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

    // 2. Tổng hợp ô ma trận từ student_results
    List<List<MatrixMetricCell>> matrix = new ArrayList<>();
    if (runId != null && !columns.isEmpty() && !rows.isEmpty()) {
      List<StudentResult> studentResults =
          studentResultRepository.findByRunIdAndLevel(runId, level);

      // Tra cứu nhanh: subjectId + "#" + studentId -> StudentResult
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

    // Thu thập danh sách sectionIds hợp lệ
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

    // Lọc lại các lớp mà người dùng có quyền đọc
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
