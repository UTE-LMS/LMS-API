package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AggregateResult;
import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AuditEntity;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Enrollment;
import com.hcmute.lms.lmsapi.document.ProgramCourse;
import com.hcmute.lms.lmsapi.document.Score;
import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.document.StudentResult;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.dto.AggregateResultResponse;
import com.hcmute.lms.lmsapi.dto.CalculationRunRequest;
import com.hcmute.lms.lmsapi.dto.CalculationRunResponse;
import com.hcmute.lms.lmsapi.dto.PageResponse;
import com.hcmute.lms.lmsapi.dto.StudentResultResponse;
import com.hcmute.lms.lmsapi.dto.UserPrincipal;
import com.hcmute.lms.lmsapi.enums.AccessType;
import com.hcmute.lms.lmsapi.enums.AssessmentStatus;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.CalculationScope;
import com.hcmute.lms.lmsapi.enums.CalculationStatus;
import com.hcmute.lms.lmsapi.enums.EnrollmentStatus;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CalculationRunRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.EnrollmentRepository;
import com.hcmute.lms.lmsapi.repository.ProgramCourseRepository;
import com.hcmute.lms.lmsapi.repository.ScoreRepository;
import com.hcmute.lms.lmsapi.repository.StudentRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.repository.TermRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.service.CalculationService;
import com.hcmute.lms.lmsapi.service.ScopeAuthorizationService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/** Triển khai engine đo lường chuẩn đầu ra 4 cấp độ (F06: ASSESSMENT_CLO -> CLO -> PI -> PLO). */
@Service
@RequiredArgsConstructor
public class CalculationServiceImpl implements CalculationService {

  private static final int SCORE_LOAD_SECTION_CHUNK_SIZE = 25;

  private final CalculationRunRepository calculationRunRepository;
  private final CourseSectionRepository courseSectionRepository;
  private final SyllabusRepository syllabusRepository;
  private final AssessmentRepository assessmentRepository;
  private final EnrollmentRepository enrollmentRepository;
  private final ScoreRepository scoreRepository;
  private final CloRepository cloRepository;
  private final StudentRepository studentRepository;
  private final TermRepository termRepository;
  private final ProgramCourseRepository programCourseRepository;
  private final AuditService auditService;
  private final ScopeAuthorizationService scopeAuthorizationService;
  private final CourseCloCalculationEngine courseCloCalculationEngine;
  private final ProgramOutcomeCalculationEngine programOutcomeCalculationEngine;
  private final CalculationQueryHelper calculationQueryHelper;
  private final CalculationResponseAssembler responseAssembler;

  @Override
  public CalculationRunResponse triggerCalculation(CalculationRunRequest request, String actorId) {
    List<CourseSection> sections = resolveSections(request);
    verifyCurrentUserScopeAccess(request, sections);

    String programVersionId = resolveProgramVersionId(request);
    String lockKey = buildLockKey(request, programVersionId, sections);
    if (calculationRunRepository.existsByLockKeyAndStatusIn(
        lockKey, List.of(CalculationStatus.PENDING, CalculationStatus.PROCESSING))) {
      throw new BusinessRuleViolationException(
          "Đang có lượt tính toán chạy cùng phạm vi (lockKey=" + lockKey + ")");
    }

    List<String> syllabusIds =
        sections.stream()
            .map(CourseSection::getSyllabusId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();

    CalculationRun run =
        calculationRunRepository.save(
            CalculationRun.builder()
                .scope(request.getScope())
                .scopeRef(
                    CalculationRun.ScopeRef.builder()
                        .sectionIds(sections.stream().map(CourseSection::getId).toList())
                        .courseIds(safeList(request.getCourseIds()))
                        .cohorts(safeList(request.getCohorts()))
                        .termId(request.getTermId())
                        .build())
                .lockKey(lockKey)
                .programVersionId(programVersionId)
                .syllabusIds(syllabusIds)
                .official(request.isOfficial())
                .stale(false)
                .status(CalculationStatus.PROCESSING)
                .triggeredBy(actorId)
                .startedAt(Instant.now())
                .build());

    try {
      CourseCloCalculationEngine.CalculationAccumulator acc =
          executeFourLevelCalculation(run, request, sections, programVersionId);
      run.setDataSnapshot(acc.dataSnapshot);
      run.setStatus(CalculationStatus.SUCCESS);
      run.setFinishedAt(Instant.now());
      CalculationRun savedRun = calculationRunRepository.save(run);
      auditService.record(
          AuditAction.RUN_CALCULATION,
          new AuditEntity("calculation_runs", savedRun.getId()),
          null,
          Map.of("scope", savedRun.getScope().name(), "status", savedRun.getStatus().name()),
          "Chạy đo lường chuẩn đầu ra 4 cấp độ");
      return responseAssembler
          .toRunResponses(
              List.of(savedRun),
              Map.of(savedRun.getId(), (long) acc.studentResults.size()),
              Map.of(savedRun.getId(), (long) acc.aggregateResults.size()))
          .get(0);
    } catch (RuntimeException ex) {
      run.setStatus(CalculationStatus.FAILED);
      run.setErrorMessage(ex.getMessage());
      run.setFinishedAt(Instant.now());
      calculationRunRepository.save(run);
      throw ex;
    }
  }

  @Override
  public PageResponse<CalculationRunResponse> getCalculationRuns(
      String programVersionId, int page, int size) {
    return calculationQueryHelper.getCalculationRuns(programVersionId, page, size);
  }

  @Override
  public CalculationRunResponse getCalculationRun(String runId) {
    return calculationQueryHelper.getCalculationRun(runId);
  }

  @Override
  public PageResponse<StudentResultResponse> getStudentResults(
      String runId,
      ResultLevel level,
      String sectionId,
      String assessmentId,
      String studentId,
      String subjectId,
      Boolean passed,
      int page,
      int size) {
    return calculationQueryHelper.getStudentResults(
        runId, level, sectionId, assessmentId, studentId, subjectId, passed, page, size);
  }

  @Override
  public PageResponse<AggregateResultResponse> getAggregateResults(
      String runId, ResultLevel level, String sectionId, int page, int size) {
    return calculationQueryHelper.getAggregateResults(runId, level, sectionId, page, size);
  }

  @Override
  public com.hcmute.lms.lmsapi.dto.DashboardSummaryResponse getDashboardSummary() {
    return calculationQueryHelper.getDashboardSummary();
  }

  private CourseCloCalculationEngine.CalculationAccumulator executeFourLevelCalculation(
      CalculationRun run,
      CalculationRunRequest request,
      List<CourseSection> sections,
      String programVersionId) {
    CourseCloCalculationEngine.CalculationAccumulator acc =
        new CourseCloCalculationEngine.CalculationAccumulator();
    int totalScores = 0;
    Instant lastScoreUpdatedAt = null;

    Map<String, Term> termMap =
        termRepository.findAll().stream()
            .collect(Collectors.toMap(Term::getId, t -> t, (a, b) -> a));

    // Lưu tất cả Level 2 CLO results để phục vụ Level 3 (PI)
    List<StudentResult> allSectionCloResults = new ArrayList<>();
    Set<String> cohortStudentIds = new LinkedHashSet<>();

    if (!sections.isEmpty()) {
      List<String> sectionIds =
          sections.stream().map(CourseSection::getId).filter(Objects::nonNull).toList();
      List<String> syllabusIds =
          sections.stream()
              .map(CourseSection::getSyllabusId)
              .filter(Objects::nonNull)
              .distinct()
              .toList();

      Map<String, Syllabus> syllabusMap =
          syllabusIds.isEmpty()
              ? Map.of()
              : syllabusRepository.findAllById(syllabusIds).stream()
                  .collect(Collectors.toMap(Syllabus::getId, Function.identity(), (a, b) -> a));

      Map<String, List<Clo>> closBySyllabusId =
          syllabusMap.isEmpty()
              ? Map.of()
              : cloRepository.findBySyllabusIdInOrderByCodeAsc(syllabusMap.keySet()).stream()
                  .collect(Collectors.groupingBy(Clo::getSyllabusId));

      List<Enrollment> allEnrollments =
          sectionIds.isEmpty()
              ? List.of()
              : filterEnrollmentsByCohort(
                  enrollmentRepository.findBySectionIdInAndStatus(
                      sectionIds, EnrollmentStatus.ENROLLED),
                  request.getCohorts());
      Map<String, List<Enrollment>> enrollmentsBySectionId =
          allEnrollments.stream().collect(Collectors.groupingBy(Enrollment::getSectionId));

      Map<String, List<Assessment>> assessmentsBySectionId =
          sectionIds.isEmpty()
              ? Map.of()
              : assessmentRepository.findBySectionIdInOrderByCodeAsc(sectionIds).stream()
                  .filter(
                      a ->
                          a.getStatus() == AssessmentStatus.LOCKED
                              || a.getStatus() == AssessmentStatus.SCORE_ENTERED)
                  .collect(Collectors.groupingBy(Assessment::getSectionId));

      for (int i = 0; i < sections.size(); i += SCORE_LOAD_SECTION_CHUNK_SIZE) {
        int end = Math.min(i + SCORE_LOAD_SECTION_CHUNK_SIZE, sections.size());
        List<CourseSection> chunkSections = sections.subList(i, end);
        List<String> chunkSectionIds =
            chunkSections.stream().map(CourseSection::getId).filter(Objects::nonNull).toList();
        Map<String, List<Score>> scoresBySectionId =
            chunkSectionIds.isEmpty()
                ? Map.of()
                : scoreRepository.findBySectionIdIn(chunkSectionIds).stream()
                    .collect(Collectors.groupingBy(Score::getSectionId));

        for (CourseSection section : chunkSections) {
          Syllabus syllabus =
              section.getSyllabusId() != null ? syllabusMap.get(section.getSyllabusId()) : null;
          if (syllabus == null) {
            throw new ResourceNotFoundException(
                "Không tìm thấy đề cương của lớp: " + section.getCode());
          }
          List<Clo> clos = closBySyllabusId.getOrDefault(syllabus.getId(), List.of());
          Map<String, Clo> cloMap = clos.stream().collect(Collectors.toMap(Clo::getId, c -> c));

          List<Enrollment> enrollments =
              enrollmentsBySectionId.getOrDefault(section.getId(), List.of());
          List<String> studentIds = enrollments.stream().map(Enrollment::getStudentId).toList();
          cohortStudentIds.addAll(studentIds);

          List<Assessment> assessments =
              assessmentsBySectionId.getOrDefault(section.getId(), List.of());

          List<Score> sectionScores = scoresBySectionId.getOrDefault(section.getId(), List.of());
          totalScores += sectionScores.size();
          for (Score s : sectionScores) {
            if (s.getUpdatedAt() != null
                && (lastScoreUpdatedAt == null || s.getUpdatedAt().isAfter(lastScoreUpdatedAt))) {
              lastScoreUpdatedAt = s.getUpdatedAt();
            }
          }

          // Cấp độ 1: ASSESSMENT_CLO
          Map<String, Map<String, StudentResult>> level1ByAssessmentClo =
              courseCloCalculationEngine.computeLevel1AssessmentClo(
                  run,
                  section,
                  syllabus,
                  programVersionId,
                  cloMap,
                  assessments,
                  studentIds,
                  sectionScores,
                  acc);

          // Cấp độ 2: CLO toàn học phần
          List<StudentResult> sectionCloResults =
              courseCloCalculationEngine.computeLevel2CourseClo(
                  run,
                  section,
                  syllabus,
                  programVersionId,
                  clos,
                  assessments,
                  studentIds,
                  level1ByAssessmentClo,
                  acc);
          allSectionCloResults.addAll(sectionCloResults);
        }
      }
    }

    // Cấp độ 3 & 4: PI -> PLO, gom theo programVersionId của từng sinh viên để sinh viên
    // khác khóa/khoa học chung một lớp vẫn được gán về đúng CTĐT của mình. Nếu người chạy
    // chỉ định programVersionId thì chỉ tính nhóm sinh viên đó; sinh viên chưa được gán
    // version chỉ có kết quả tới cấp CLO, không tự gán PI/PLO của version khác.
    Map<String, Set<String>> studentIdsByProgramVersionId =
        groupStudentIdsByProgramVersion(cohortStudentIds, programVersionId);
    for (Map.Entry<String, Set<String>> entry : studentIdsByProgramVersionId.entrySet()) {
      programOutcomeCalculationEngine.computeProgramLevels(
          run, request, entry.getKey(), entry.getValue(), allSectionCloResults, termMap, acc);
    }

    // Ghi hàng loạt theo từng lô lớn sau khi toàn bộ 4 cấp độ đã tính toán hợp lệ
    programOutcomeCalculationEngine.bulkInsertInBatches(acc.studentResults, StudentResult.class);
    programOutcomeCalculationEngine.bulkInsertInBatches(
        acc.aggregateResults, AggregateResult.class);

    acc.dataSnapshot =
        CalculationRun.DataSnapshot.builder()
            .totalScores(totalScores)
            .lastScoreUpdatedAt(lastScoreUpdatedAt)
            .scoreChecksum(
                "SCORES:"
                    + totalScores
                    + ":"
                    + (lastScoreUpdatedAt != null ? lastScoreUpdatedAt.toEpochMilli() : 0L))
            .build();
    return acc;
  }

  private List<CourseSection> resolveSections(CalculationRunRequest request) {
    if (request.getScope() == CalculationScope.SECTION) {
      List<String> ids = safeList(request.getSectionIds());
      if (ids.isEmpty()) {
        throw new BusinessRuleViolationException(
            "Phạm vi SECTION bắt buộc cung cấp danh sách sectionIds");
      }
      List<CourseSection> sections = courseSectionRepository.findAllById(ids);
      if (sections.size() != ids.size()) {
        throw new ResourceNotFoundException("Một hoặc nhiều lớp học phần không tồn tại");
      }
      return sections;
    }

    List<String> explicitIds = safeList(request.getSectionIds());
    List<CourseSection> candidates;
    if (!explicitIds.isEmpty()) {
      candidates = courseSectionRepository.findAllById(explicitIds);
    } else if (hasText(request.getProgramVersionId())) {
      List<String> courseIdsInPv =
          programCourseRepository
              .findByProgramVersionIdOrderBySemesterAscCourseIdAsc(
                  request.getProgramVersionId().trim())
              .stream()
              .map(ProgramCourse::getCourseId)
              .filter(Objects::nonNull)
              .distinct()
              .toList();
      candidates =
          courseIdsInPv.isEmpty()
              ? List.of()
              : courseSectionRepository.findByCourseIdIn(courseIdsInPv);
    } else {
      candidates = courseSectionRepository.findAll();
    }

    Set<String> courseFilter = new LinkedHashSet<>(safeList(request.getCourseIds()));
    return candidates.stream()
        .filter(s -> request.getTermId() == null || request.getTermId().equals(s.getTermId()))
        .filter(s -> courseFilter.isEmpty() || courseFilter.contains(s.getCourseId()))
        .toList();
  }

  private void verifyCurrentUserScopeAccess(
      CalculationRunRequest request, List<CourseSection> sections) {
    UserPrincipal principal = getCurrentUserPrincipal();
    if (principal == null || principal.getRoles() == null || principal.getRoles().isEmpty()) {
      return;
    }
    // ADMIN có quyền chạy tính toán toàn diện
    if (principal.isAdmin()) {
      return;
    }

    boolean isPm = principal.isFacultyManager();
    boolean isLecturer = Role.hasRole(principal.getRoles(), Role.LECTURER);

    if (isLecturer && !isPm) {
      if (request.getScope() != CalculationScope.SECTION) {
        throw new AccessDeniedException(
            "Giảng viên chỉ có quyền kích hoạt tính toán phạm vi lớp học phần (SECTION)");
      }
      if (hasText(request.getProgramVersionId())) {
        throw new AccessDeniedException(
            "Giảng viên không được chỉ định phiên bản CTĐT khi tính toán");
      }
      for (CourseSection section : sections) {
        if (!scopeAuthorizationService.canAccessLoadedSection(principal, section, AccessType.WRITE)
            && !scopeAuthorizationService.canAccessLoadedSection(
                principal, section, AccessType.READ)) {
          throw new AccessDeniedException(
              "Giảng viên không phụ trách lớp học phần: " + section.getCode());
        }
      }
      return;
    }

    if (isPm) {
      if (principal.getFacultyId() == null) {
        throw new AccessDeniedException("Tài khoản Quản lý CTĐT chưa được gán Khoa");
      }
      if (request.getScope() == CalculationScope.SECTION) {
        for (CourseSection section : sections) {
          if (!scopeAuthorizationService.canAccessLoadedSection(
              principal, section, AccessType.READ)) {
            throw new AccessDeniedException(
                "Không có quyền chạy tính toán trên lớp: " + section.getCode());
          }
        }
        if (hasText(request.getProgramVersionId())
            && !scopeAuthorizationService.canAccessProgramVersion(
                principal, request.getProgramVersionId(), AccessType.READ)) {
          throw new AccessDeniedException("Không có quyền truy cập phiên bản CTĐT này");
        }
      } else {
        if (!hasText(request.getProgramVersionId())) {
          throw new BusinessRuleViolationException(
              "Phạm vi " + request.getScope() + " bắt buộc chỉ định programVersionId");
        }
        if (!scopeAuthorizationService.canAccessProgramVersion(
            principal, request.getProgramVersionId(), AccessType.READ)) {
          throw new AccessDeniedException(
              "Không có quyền kích hoạt tính toán cho phiên bản CTĐT này");
        }
      }
    }
  }

  private Map<String, Set<String>> groupStudentIdsByProgramVersion(
      Set<String> cohortStudentIds, String requestedProgramVersionId) {
    if (cohortStudentIds == null || cohortStudentIds.isEmpty()) {
      return Map.of();
    }
    Map<String, Student> studentsById = new HashMap<>();
    for (Student student : studentRepository.findAllById(cohortStudentIds)) {
      if (student.getId() != null) {
        studentsById.put(student.getId(), student);
      }
    }
    Map<String, Set<String>> grouped = new LinkedHashMap<>();
    for (String studentId : cohortStudentIds) {
      String pvId =
          studentsById.containsKey(studentId)
              ? studentsById.get(studentId).getProgramVersionId()
              : null;
      if (pvId == null || pvId.isBlank()) {
        continue;
      }
      if (requestedProgramVersionId != null
          && !requestedProgramVersionId.isBlank()
          && !pvId.equals(requestedProgramVersionId.trim())) {
        continue;
      }
      grouped.computeIfAbsent(pvId, k -> new LinkedHashSet<>()).add(studentId);
    }
    return grouped;
  }

  private String resolveProgramVersionId(CalculationRunRequest request) {
    if (request.getProgramVersionId() != null && !request.getProgramVersionId().isBlank()) {
      return request.getProgramVersionId();
    }
    return null;
  }

  private List<Enrollment> filterEnrollmentsByCohort(
      List<Enrollment> enrollments, List<String> cohorts) {
    if (enrollments == null || enrollments.isEmpty() || cohorts == null || cohorts.isEmpty()) {
      return enrollments != null ? enrollments : List.of();
    }
    Set<String> cohortSet = new LinkedHashSet<>(cohorts);
    List<String> studentIds =
        enrollments.stream()
            .map(Enrollment::getStudentId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
    if (studentIds.isEmpty()) {
      return List.of();
    }
    Map<String, Student> students =
        studentRepository.findAllById(studentIds).stream()
            .collect(Collectors.toMap(Student::getId, s -> s));
    return enrollments.stream()
        .filter(
            e -> {
              Student s = students.get(e.getStudentId());
              return s != null && s.getCohort() != null && cohortSet.contains(s.getCohort());
            })
        .toList();
  }

  private String buildLockKey(
      CalculationRunRequest request, String programVersionId, List<CourseSection> sections) {
    List<String> secIds =
        sections.stream().map(CourseSection::getId).sorted(Comparator.naturalOrder()).toList();
    List<String> cohorts = safeList(request.getCohorts()).stream().sorted().toList();
    return request.getScope().name()
        + ":"
        + (programVersionId != null ? programVersionId : "NONE")
        + ":"
        + String.join(",", secIds)
        + ":"
        + String.join(",", cohorts)
        + ":"
        + (request.getTermId() != null ? request.getTermId() : "NONE");
  }

  static UserPrincipal getCurrentUserPrincipal() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth != null && auth.getPrincipal() instanceof UserPrincipal principal) {
      return principal;
    }
    return null;
  }

  static boolean hasText(String value) {
    return value != null && !value.isBlank();
  }

  static <T> List<T> safeList(List<T> list) {
    return list != null ? list : Collections.emptyList();
  }
}
