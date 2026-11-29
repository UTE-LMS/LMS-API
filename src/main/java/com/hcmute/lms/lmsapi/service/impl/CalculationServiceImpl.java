package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AggregateResult;
import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentCloWeight;
import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.AuditEntity;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CloPiLink;
import com.hcmute.lms.lmsapi.document.Course;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Enrollment;
import com.hcmute.lms.lmsapi.document.OutcomeMapping;
import com.hcmute.lms.lmsapi.document.Pi;
import com.hcmute.lms.lmsapi.document.Plo;
import com.hcmute.lms.lmsapi.document.Program;
import com.hcmute.lms.lmsapi.document.ProgramCourse;
import com.hcmute.lms.lmsapi.document.ProgramVersion;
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
import com.hcmute.lms.lmsapi.enums.AggregateScopeType;
import com.hcmute.lms.lmsapi.enums.AssessmentStatus;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.CalculationScope;
import com.hcmute.lms.lmsapi.enums.CalculationStatus;
import com.hcmute.lms.lmsapi.enums.EnrollmentStatus;
import com.hcmute.lms.lmsapi.enums.ResultInputSourceType;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.enums.ResultStatus;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.repository.AggregateResultRepository;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CalculationRunRepository;
import com.hcmute.lms.lmsapi.repository.CloPiLinkRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.CourseRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.EnrollmentRepository;
import com.hcmute.lms.lmsapi.repository.PiRepository;
import com.hcmute.lms.lmsapi.repository.PloRepository;
import com.hcmute.lms.lmsapi.repository.ProgramCourseRepository;
import com.hcmute.lms.lmsapi.repository.ProgramRepository;
import com.hcmute.lms.lmsapi.repository.ProgramVersionRepository;
import com.hcmute.lms.lmsapi.repository.ScoreRepository;
import com.hcmute.lms.lmsapi.repository.StudentRepository;
import com.hcmute.lms.lmsapi.repository.StudentResultRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.repository.TermRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.service.CalculationService;
import com.hcmute.lms.lmsapi.service.ScopeAuthorizationService;
import com.hcmute.lms.lmsapi.util.MongoCountUtils;
import com.hcmute.lms.lmsapi.util.PageableValidationUtils;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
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
import org.bson.types.ObjectId;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.BulkOperations;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/** Triển khai engine đo lường chuẩn đầu ra 4 cấp độ (F06: ASSESSMENT_CLO -> CLO -> PI -> PLO). */
@Service
@RequiredArgsConstructor
public class CalculationServiceImpl implements CalculationService {

  private static final double WEIGHT_TOLERANCE = 1e-4;
  private static final double DEFAULT_PASS_THRESHOLD = 0.5;
  private static final int SCORE_LOAD_SECTION_CHUNK_SIZE = 25;
  private static final int BULK_INSERT_BATCH_SIZE = 2000;

  private final CalculationRunRepository calculationRunRepository;
  private final StudentResultRepository studentResultRepository;
  private final AggregateResultRepository aggregateResultRepository;
  private final CourseSectionRepository courseSectionRepository;
  private final CourseRepository courseRepository;
  private final ProgramVersionRepository programVersionRepository;
  private final ProgramRepository programRepository;
  private final SyllabusRepository syllabusRepository;
  private final AssessmentRepository assessmentRepository;
  private final EnrollmentRepository enrollmentRepository;
  private final ScoreRepository scoreRepository;
  private final CloRepository cloRepository;
  private final CloPiLinkRepository cloPiLinkRepository;
  private final PiRepository piRepository;
  private final PloRepository ploRepository;
  private final StudentRepository studentRepository;
  private final TermRepository termRepository;
  private final ProgramCourseRepository programCourseRepository;
  private final AuditService auditService;
  private final ScopeAuthorizationService scopeAuthorizationService;
  private final MongoTemplate mongoTemplate;

  @Override
  public CalculationRunResponse triggerCalculation(CalculationRunRequest request, String actorId) {
    List<CourseSection> sections = resolveSections(request);
    verifyCurrentUserScopeAccess(request, sections);

    String programVersionId = resolveProgramVersionId(request, sections);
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
      ExecutionAccumulator acc =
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
      return toRunResponses(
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

  private UserPrincipal getCurrentUserPrincipal() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth != null && auth.getPrincipal() instanceof UserPrincipal principal) {
      return principal;
    }
    return null;
  }

  @Override
  public PageResponse<CalculationRunResponse> getCalculationRuns(
      String programVersionId, int page, int size) {
    PageableValidationUtils.validate(page, size);
    Pageable pageable = PageRequest.of(page, size);

    UserPrincipal principal = getCurrentUserPrincipal();
    boolean isGlobal =
        principal == null
            || principal.getRoles() == null
            || principal.getRoles().contains(Role.ADMIN)
            || principal.getRoles().contains(Role.QA);

    Page<CalculationRun> runPage;
    if (isGlobal) {
      runPage =
          programVersionId != null && !programVersionId.isBlank()
              ? calculationRunRepository.findByProgramVersionIdOrderByStartedAtDesc(
                  programVersionId.trim(), pageable)
              : calculationRunRepository.findAllByOrderByStartedAtDesc(pageable);
    } else {
      boolean isPm = principal.getRoles().contains(Role.PROGRAM_MANAGER);
      boolean isLecturer = principal.getRoles().contains(Role.LECTURER);

      if (isLecturer && !isPm) {
        // Phương án A: Giảng viên chỉ được xem lượt tính scope = SECTION có lớp mình dạy
        if (hasText(programVersionId)) {
          throw new AccessDeniedException(
              "Giảng viên không có quyền lọc lượt tính toán theo phiên bản CTĐT");
        }
        List<String> mySectionIds =
            courseSectionRepository.findByLecturerIdsContaining(principal.getId()).stream()
                .map(CourseSection::getId)
                .toList();
        if (mySectionIds.isEmpty()) {
          return PageResponse.of(List.of(), page, size, 0);
        }
        Query query =
            Query.query(
                    Criteria.where("scope")
                        .is(CalculationScope.SECTION)
                        .and("scopeRef.sectionIds")
                        .in(mySectionIds))
                .with(pageable);
        long total = mongoTemplate.count(Query.of(query).limit(-1).skip(-1), CalculationRun.class);
        List<CalculationRun> runs = mongoTemplate.find(query, CalculationRun.class);
        runPage = new PageImpl<>(runs, pageable, total);
      } else if (isPm) {
        if (hasText(programVersionId)) {
          if (!scopeAuthorizationService.canAccessProgramVersion(
              principal, programVersionId, AccessType.READ)) {
            throw new AccessDeniedException("Không có quyền truy cập phiên bản CTĐT này");
          }
          runPage =
              calculationRunRepository.findByProgramVersionIdOrderByStartedAtDesc(
                  programVersionId.trim(), pageable);
        } else {
          String facultyId = principal.getFacultyId();
          if (facultyId == null) {
            return PageResponse.of(List.of(), page, size, 0);
          }
          List<String> programIds =
              programRepository.findByFacultyId(facultyId).stream().map(Program::getId).toList();
          List<String> pvIds =
              programIds.isEmpty()
                  ? List.of()
                  : programVersionRepository.findByProgramIdIn(programIds).stream()
                      .map(ProgramVersion::getId)
                      .toList();
          List<String> courseIds =
              courseRepository.findByFacultyId(facultyId).stream().map(Course::getId).toList();
          List<String> sectionIds =
              courseIds.isEmpty()
                  ? List.of()
                  : courseSectionRepository.findByCourseIdIn(courseIds).stream()
                      .map(CourseSection::getId)
                      .toList();

          List<Criteria> orCriteria = new ArrayList<>();
          if (!pvIds.isEmpty()) {
            orCriteria.add(Criteria.where("programVersionId").in(pvIds));
          }
          if (!sectionIds.isEmpty()) {
            orCriteria.add(
                Criteria.where("scope")
                    .is(CalculationScope.SECTION)
                    .and("scopeRef.sectionIds")
                    .in(sectionIds));
          }
          if (orCriteria.isEmpty()) {
            return PageResponse.of(List.of(), page, size, 0);
          }
          Query query =
              Query.query(new Criteria().orOperator(orCriteria.toArray(new Criteria[0])))
                  .with(pageable);
          long total =
              mongoTemplate.count(Query.of(query).limit(-1).skip(-1), CalculationRun.class);
          List<CalculationRun> runs = mongoTemplate.find(query, CalculationRun.class);
          runPage = new PageImpl<>(runs, pageable, total);
        }
      } else {
        return PageResponse.of(List.of(), page, size, 0);
      }
    }

    List<CalculationRun> pageRuns = runPage.getContent();
    List<String> pageRunIds = pageRuns.stream().map(CalculationRun::getId).toList();
    Map<String, Long> studentCounts = countByRunIds(StudentResult.class, pageRunIds);
    Map<String, Long> aggregateCounts = countByRunIds(AggregateResult.class, pageRunIds);

    List<CalculationRunResponse> content = toRunResponses(pageRuns, studentCounts, aggregateCounts);
    return PageResponse.of(
        content, runPage.getNumber(), runPage.getSize(), runPage.getTotalElements());
  }

  @Override
  public CalculationRunResponse getCalculationRun(String runId) {
    CalculationRun run =
        calculationRunRepository
            .findById(runId)
            .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lượt tính: " + runId));
    UserPrincipal principal = getCurrentUserPrincipal();
    if (!scopeAuthorizationService.canAccessCalculationRun(principal, run)) {
      throw new AccessDeniedException("Không có quyền truy cập lượt tính toán này");
    }
    return toRunResponses(
            List.of(run),
            Map.of(runId, studentResultRepository.countByRunId(runId)),
            Map.of(runId, aggregateResultRepository.countByRunId(runId)))
        .get(0);
  }

  private Map<String, Long> countByRunIds(Class<?> documentClass, List<String> runIds) {
    return MongoCountUtils.countByObjectIdField(mongoTemplate, documentClass, "runId", runIds);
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
    PageableValidationUtils.validate(page, size);
    CalculationRun run =
        calculationRunRepository
            .findById(runId)
            .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lượt tính: " + runId));

    UserPrincipal principal = getCurrentUserPrincipal();
    List<String> mySectionIds = validateResultsAccess(principal, run, level, sectionId);

    List<StudentResult> results;
    if (studentId != null && !studentId.isBlank()) {
      results =
          studentResultRepository.findByRunIdAndStudentId(runId, studentId.trim()).stream()
              .filter(r -> level == null || level == r.getLevel())
              .filter(r -> sectionId == null || sectionId.equals(r.getSectionId()))
              .filter(r -> assessmentId == null || assessmentId.equals(r.getAssessmentId()))
              .toList();
    } else if (level != null && sectionId != null && assessmentId != null) {
      results =
          studentResultRepository.findByRunIdAndLevelAndSectionIdAndAssessmentId(
              runId, level, sectionId, assessmentId);
    } else if (level != null && sectionId != null) {
      results = studentResultRepository.findByRunIdAndLevelAndSectionId(runId, level, sectionId);
    } else if (level != null) {
      results = studentResultRepository.findByRunIdAndLevel(runId, level);
    } else {
      results = studentResultRepository.findByRunId(runId);
    }

    // Lọc theo chuẩn đích danh và theo Đạt / Chưa đạt (kết quả thiếu dữ liệu không có passed)
    if (subjectId != null && !subjectId.isBlank()) {
      results = results.stream().filter(r -> subjectId.trim().equals(r.getSubjectId())).toList();
    }
    if (passed != null) {
      results = results.stream().filter(r -> passed.equals(r.getPassed())).toList();
    }

    // Nếu là Giảng viên và không lọc đích danh sectionId, giới hạn trong các lớp mình phụ trách
    if (!mySectionIds.isEmpty() && !hasText(sectionId)) {
      results =
          results.stream()
              .filter(r -> r.getSectionId() != null && mySectionIds.contains(r.getSectionId()))
              .filter(
                  r ->
                      r.getLevel() == ResultLevel.ASSESSMENT_CLO || r.getLevel() == ResultLevel.CLO)
              .toList();
    }

    return PageResponse.slice(results, page, size, this::toStudentResultResponses);
  }

  private List<String> validateResultsAccess(
      UserPrincipal principal, CalculationRun run, ResultLevel level, String sectionId) {
    if (!scopeAuthorizationService.canAccessCalculationRun(principal, run)) {
      throw new AccessDeniedException("Không có quyền truy cập kết quả của lượt tính toán này");
    }

    boolean isGlobal =
        principal == null
            || principal.getRoles() == null
            || principal.getRoles().contains(Role.ADMIN)
            || principal.getRoles().contains(Role.QA);

    if (isGlobal) {
      return List.of();
    }

    boolean isPm = principal.getRoles().contains(Role.PROGRAM_MANAGER);
    boolean isLecturer = principal.getRoles().contains(Role.LECTURER);
    if (isLecturer && !isPm) {
      if (run.getScope() != CalculationScope.SECTION) {
        throw new AccessDeniedException(
            "Giảng viên không có quyền xem kết quả của lượt tính cấp CTĐT");
      }
      if (level == ResultLevel.PI || level == ResultLevel.PLO) {
        throw new AccessDeniedException("Giảng viên không có quyền xem kết quả cấp PI/PLO");
      }
      List<String> mySectionIds =
          courseSectionRepository.findByLecturerIdsContaining(principal.getId()).stream()
              .map(CourseSection::getId)
              .toList();
      if (hasText(sectionId) && !mySectionIds.contains(sectionId.trim())) {
        throw new AccessDeniedException("Giảng viên không phụ trách lớp học phần: " + sectionId);
      }
      return mySectionIds;
    } else if (isPm) {
      if (hasText(sectionId)
          && !scopeAuthorizationService.canAccessSection(principal, sectionId, AccessType.READ)) {
        throw new AccessDeniedException("Không có quyền truy cập lớp học phần: " + sectionId);
      }
    }
    return List.of();
  }

  private List<StudentResultResponse> toStudentResultResponses(List<StudentResult> results) {
    if (results == null || results.isEmpty()) {
      return List.of();
    }
    Map<String, String> studentRefs = loadStudentRefs(results);
    Map<String, String> subjectCodes =
        loadSubjectCodes(results.stream().map(StudentResult::getSubjectId).toList());
    ResultContext ctx =
        loadResultContext(
            results.stream().map(StudentResult::getProgramVersionId).toList(),
            results.stream().map(StudentResult::getSectionId).toList(),
            results.stream().map(StudentResult::getTermId).toList(),
            List.of(),
            results.stream().map(StudentResult::getAssessmentId).toList());
    return results.stream()
        .map(
            r -> {
              ProgramVersion pv = resolveProgramVersion(ctx, r.getProgramVersionId());
              Program program = resolveProgram(ctx, pv);
              CourseSection section = resolveSection(ctx, r.getSectionId());
              Course course = resolveCourse(ctx, section != null ? section.getCourseId() : null);
              String termId =
                  hasText(r.getTermId())
                      ? r.getTermId()
                      : (section != null ? section.getTermId() : null);
              Term term = resolveTerm(ctx, termId);
              Assessment assessment = resolveAssessment(ctx, r.getAssessmentId());
              return StudentResultResponse.builder()
                  .id(r.getId())
                  .runId(r.getRunId())
                  .level(r.getLevel())
                  .subjectId(r.getSubjectId())
                  .subjectCode(subjectCodes.get(r.getSubjectId()))
                  .sectionId(r.getSectionId())
                  .sectionCode(section != null ? section.getCode() : null)
                  .courseCode(course != null ? course.getCode() : null)
                  .courseName(course != null ? course.getName() : null)
                  .assessmentId(r.getAssessmentId())
                  .assessmentName(assessment != null ? assessment.getName() : null)
                  .assessmentType(assessment != null ? assessment.getType() : null)
                  .studentId(r.getStudentId())
                  .studentCode(studentRefs.get(r.getStudentId()))
                  .termId(r.getTermId())
                  .termCode(term != null ? term.getCode() : null)
                  .status(r.getStatus())
                  .value(r.getValue())
                  .passThreshold(r.getPassThreshold())
                  .passed(r.getPassed())
                  .completeness(r.getCompleteness())
                  .inputs(r.getInputs())
                  .programVersionId(r.getProgramVersionId())
                  .programCode(program != null ? program.getCode() : null)
                  .programName(program != null ? program.getName() : null)
                  .programVersion(pv != null ? pv.getVersion() : null)
                  .syllabusId(r.getSyllabusId())
                  .build();
            })
        .toList();
  }

  @Override
  public PageResponse<AggregateResultResponse> getAggregateResults(
      String runId, ResultLevel level, String sectionId, int page, int size) {
    PageableValidationUtils.validate(page, size);
    CalculationRun run =
        calculationRunRepository
            .findById(runId)
            .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lượt tính: " + runId));

    UserPrincipal principal = getCurrentUserPrincipal();
    List<String> mySectionIds = validateResultsAccess(principal, run, level, sectionId);

    List<AggregateResult> results;
    if (level != null) {
      results =
          aggregateResultRepository.findByRunIdAndLevel(runId, level).stream()
              .filter(r -> sectionId == null || sectionId.equals(r.getSectionId()))
              .toList();
    } else if (sectionId != null) {
      results = aggregateResultRepository.findByRunIdAndSectionId(runId, sectionId);
    } else {
      results = aggregateResultRepository.findByRunId(runId);
    }

    if (!mySectionIds.isEmpty() && !hasText(sectionId)) {
      results =
          results.stream()
              .filter(r -> r.getSectionId() != null && mySectionIds.contains(r.getSectionId()))
              .filter(
                  r ->
                      r.getLevel() == ResultLevel.ASSESSMENT_CLO || r.getLevel() == ResultLevel.CLO)
              .toList();
    }

    return PageResponse.slice(results, page, size, this::toAggregateResponses);
  }

  private List<AggregateResultResponse> toAggregateResponses(List<AggregateResult> results) {
    if (results == null || results.isEmpty()) {
      return List.of();
    }
    Map<String, String> subjectCodes =
        loadSubjectCodes(results.stream().map(AggregateResult::getSubjectId).toList());
    ResultContext ctx =
        loadResultContext(
            results.stream().map(AggregateResult::getProgramVersionId).toList(),
            results.stream().map(AggregateResult::getSectionId).toList(),
            results.stream()
                .map(r -> r.getScope() != null ? r.getScope().getTermId() : null)
                .toList(),
            List.of(),
            results.stream().map(AggregateResult::getAssessmentId).toList());
    return results.stream()
        .map(r -> toAggregateResponse(r, subjectCodes.get(r.getSubjectId()), ctx))
        .toList();
  }

  private ExecutionAccumulator executeFourLevelCalculation(
      CalculationRun run,
      CalculationRunRequest request,
      List<CourseSection> sections,
      String programVersionId) {
    ExecutionAccumulator acc = new ExecutionAccumulator();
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
          // Map<(assessmentId, cloId), Map<studentId, StudentResult>>
          Map<String, Map<String, StudentResult>> level1ByAssessmentClo =
              computeLevel1AssessmentClo(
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
              computeLevel2CourseClo(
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

    // Cấp độ 3 & 4: PI -> PLO (khi có programVersionId)
    if (programVersionId != null && !programVersionId.isBlank()) {
      List<Pi> pis = piRepository.findByProgramVersionIdOrderByDisplayOrderAsc(programVersionId);
      List<StudentResult> piResults =
          computeLevel3Pi(
              run,
              request,
              programVersionId,
              pis,
              cohortStudentIds,
              allSectionCloResults,
              termMap,
              acc);
      computeLevel4Plo(run, request, programVersionId, pis, cohortStudentIds, piResults, acc);
    }

    // Ghi hàng loạt theo từng lô lớn sau khi toàn bộ 4 cấp độ đã tính toán hợp lệ
    bulkInsertInBatches(acc.studentResults, StudentResult.class);
    bulkInsertInBatches(acc.aggregateResults, AggregateResult.class);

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

  private <T> void bulkInsertInBatches(List<T> documents, Class<T> entityClass) {
    if (documents == null || documents.isEmpty()) {
      return;
    }
    for (int i = 0; i < documents.size(); i += BULK_INSERT_BATCH_SIZE) {
      int end = Math.min(i + BULK_INSERT_BATCH_SIZE, documents.size());
      mongoTemplate
          .bulkOps(BulkOperations.BulkMode.UNORDERED, entityClass)
          .insert(documents.subList(i, end))
          .execute();
    }
  }

  private Map<String, Map<String, StudentResult>> computeLevel1AssessmentClo(
      CalculationRun run,
      CourseSection section,
      Syllabus syllabus,
      String programVersionId,
      Map<String, Clo> cloMap,
      List<Assessment> assessments,
      List<String> studentIds,
      List<Score> sectionScores,
      ExecutionAccumulator acc) {
    Map<String, Map<String, StudentResult>> level1Map = new HashMap<>();
    Map<String, List<Score>> scoresByKey = new HashMap<>();
    for (Score sc : sectionScores) {
      if (sc.getAssessmentId() != null && sc.getCloId() != null && sc.getStudentId() != null) {
        scoresByKey
            .computeIfAbsent(
                sc.getAssessmentId() + ":" + sc.getCloId() + ":" + sc.getStudentId(),
                k -> new ArrayList<>())
            .add(sc);
      }
    }

    for (Assessment assessment : assessments) {
      Map<String, Double> cloMaxTotal = new LinkedHashMap<>();
      Map<String, Integer> cloItemCount = new LinkedHashMap<>();
      for (AssessmentItem item : safeList(assessment.getItems())) {
        for (OutcomeMapping mapping : safeList(item.getOutcomeMappings())) {
          cloMaxTotal.merge(mapping.getCloId(), mapping.getMaxScore(), Double::sum);
          cloItemCount.merge(mapping.getCloId(), 1, Integer::sum);
        }
      }

      for (Map.Entry<String, Double> entry : cloMaxTotal.entrySet()) {
        String cloId = entry.getKey();
        double maxTotal = entry.getValue();
        Clo clo = cloMap.get(cloId);
        if (clo == null || maxTotal <= 0.0) {
          continue;
        }
        double threshold = extractCloThreshold(clo);
        int requiredItems = cloItemCount.getOrDefault(cloId, 0);

        List<StudentResult> batchResults = new ArrayList<>();
        Map<String, StudentResult> byStudent = new HashMap<>();

        for (String studentId : studentIds) {
          List<Score> matchedScores =
              scoresByKey.getOrDefault(
                  assessment.getId() + ":" + cloId + ":" + studentId, List.of());

          StudentResult sr;
          if (!matchedScores.isEmpty()) {
            double sumScore = matchedScores.stream().mapToDouble(Score::getRawScore).sum();
            double value = clamp01(sumScore / maxTotal);
            List<StudentResult.ResultInput> inputs =
                matchedScores.stream()
                    .map(
                        sc ->
                            StudentResult.ResultInput.builder()
                                .sourceType(ResultInputSourceType.SCORE)
                                .refId(sc.getId())
                                .normalizedValue(
                                    sc.getMaxScore() != null && sc.getMaxScore() > 0
                                        ? clamp01(sc.getRawScore() / sc.getMaxScore())
                                        : 0.0)
                                .weight(sc.getMaxScore())
                                .build())
                    .toList();
            sr =
                StudentResult.builder()
                    .id(new ObjectId().toHexString())
                    .runId(run.getId())
                    .level(ResultLevel.ASSESSMENT_CLO)
                    .subjectId(cloId)
                    .sectionId(section.getId())
                    .assessmentId(assessment.getId())
                    .studentId(studentId)
                    .termId(section.getTermId())
                    .status(ResultStatus.COMPUTED)
                    .value(value)
                    .passThreshold(threshold)
                    .passed(value >= threshold)
                    .completeness(
                        StudentResult.Completeness.builder()
                            .requiredCount(requiredItems)
                            .availableCount(matchedScores.size())
                            .ratio(
                                requiredItems > 0
                                    ? Math.min(1.0, (double) matchedScores.size() / requiredItems)
                                    : 1.0)
                            .build())
                    .inputs(inputs)
                    .programVersionId(programVersionId)
                    .syllabusId(syllabus.getId())
                    .build();
          } else {
            sr =
                insufficientResult(
                    run.getId(),
                    ResultLevel.ASSESSMENT_CLO,
                    cloId,
                    section.getId(),
                    assessment.getId(),
                    studentId,
                    section.getTermId(),
                    threshold,
                    requiredItems,
                    programVersionId,
                    syllabus.getId());
          }
          batchResults.add(sr);
        }

        acc.studentResults.addAll(batchResults);
        for (StudentResult sr : batchResults) {
          byStudent.put(sr.getStudentId(), sr);
        }
        level1Map.put(assessment.getId() + ":" + cloId, byStudent);

        AggregateResult agg =
            buildAggregate(
                run.getId(),
                ResultLevel.ASSESSMENT_CLO,
                cloId,
                section.getId(),
                assessment.getId(),
                AggregateResult.Scope.builder()
                    .type(AggregateScopeType.ASSESSMENT)
                    .refId(assessment.getId())
                    .termId(section.getTermId())
                    .build(),
                studentIds.size(),
                batchResults,
                threshold,
                programVersionId);
        acc.aggregateResults.add(agg);
      }
    }
    return level1Map;
  }

  private List<StudentResult> computeLevel2CourseClo(
      CalculationRun run,
      CourseSection section,
      Syllabus syllabus,
      String programVersionId,
      List<Clo> clos,
      List<Assessment> assessments,
      List<String> studentIds,
      Map<String, Map<String, StudentResult>> level1ByAssessmentClo,
      ExecutionAccumulator acc) {
    List<StudentResult> allLevel2 = new ArrayList<>();

    for (Clo clo : clos) {
      List<AssessmentWeightPair> contributing = new ArrayList<>();
      for (Assessment assessment : assessments) {
        for (AssessmentCloWeight w : safeList(assessment.getCloWeights())) {
          if (clo.getId().equals(w.getCloId()) && w.getWeight() > 0) {
            contributing.add(new AssessmentWeightPair(assessment.getId(), w.getWeight()));
          }
        }
      }
      if (contributing.isEmpty()) {
        continue;
      }

      double weightSum = contributing.stream().mapToDouble(AssessmentWeightPair::weight).sum();
      if (Math.abs(weightSum - 1.0) > WEIGHT_TOLERANCE) {
        throw new BusinessRuleViolationException(
            "Tổng trọng số các bài đánh giá cho CLO "
                + clo.getCode()
                + " ở lớp "
                + section.getCode()
                + " phải bằng 1.0 (hiện tại: "
                + weightSum
                + ")");
      }

      double threshold = extractCloThreshold(clo);
      List<StudentResult> batchResults = new ArrayList<>();

      for (String studentId : studentIds) {
        boolean allComputed = true;
        double weightedValue = 0.0;
        int availableCount = 0;
        List<StudentResult.ResultInput> inputs = new ArrayList<>();

        for (AssessmentWeightPair pair : contributing) {
          Map<String, StudentResult> byStudent =
              level1ByAssessmentClo.getOrDefault(pair.assessmentId() + ":" + clo.getId(), Map.of());
          StudentResult l1 = byStudent.get(studentId);
          if (l1 != null && l1.getStatus() == ResultStatus.COMPUTED && l1.getValue() != null) {
            weightedValue += pair.weight() * l1.getValue();
            availableCount++;
            inputs.add(
                StudentResult.ResultInput.builder()
                    .sourceType(ResultInputSourceType.STUDENT_RESULT)
                    .refId(l1.getId())
                    .normalizedValue(l1.getValue())
                    .weight(pair.weight())
                    .build());
          } else {
            allComputed = false;
          }
        }

        StudentResult sr;
        if (allComputed) {
          double value = clamp01(weightedValue);
          sr =
              StudentResult.builder()
                  .id(new ObjectId().toHexString())
                  .runId(run.getId())
                  .level(ResultLevel.CLO)
                  .subjectId(clo.getId())
                  .sectionId(section.getId())
                  .assessmentId(null)
                  .studentId(studentId)
                  .termId(section.getTermId())
                  .status(ResultStatus.COMPUTED)
                  .value(value)
                  .passThreshold(threshold)
                  .passed(value >= threshold)
                  .completeness(
                      StudentResult.Completeness.builder()
                          .requiredCount(contributing.size())
                          .availableCount(availableCount)
                          .ratio(1.0)
                          .build())
                  .inputs(inputs)
                  .programVersionId(programVersionId)
                  .syllabusId(syllabus.getId())
                  .build();
        } else {
          sr =
              insufficientResult(
                  run.getId(),
                  ResultLevel.CLO,
                  clo.getId(),
                  section.getId(),
                  null,
                  studentId,
                  section.getTermId(),
                  threshold,
                  contributing.size(),
                  programVersionId,
                  syllabus.getId());
        }
        batchResults.add(sr);
      }

      acc.studentResults.addAll(batchResults);
      allLevel2.addAll(batchResults);

      AggregateResult agg =
          buildAggregate(
              run.getId(),
              ResultLevel.CLO,
              clo.getId(),
              section.getId(),
              null,
              AggregateResult.Scope.builder()
                  .type(AggregateScopeType.SECTION)
                  .refId(section.getId())
                  .termId(section.getTermId())
                  .build(),
              studentIds.size(),
              batchResults,
              threshold,
              programVersionId);
      acc.aggregateResults.add(agg);
    }
    return allLevel2;
  }

  private List<StudentResult> computeLevel3Pi(
      CalculationRun run,
      CalculationRunRequest request,
      String programVersionId,
      List<Pi> pis,
      Set<String> cohortStudentIds,
      List<StudentResult> allSectionCloResults,
      Map<String, Term> termMap,
      ExecutionAccumulator acc) {
    List<CloPiLink> links = cloPiLinkRepository.findByProgramVersionId(programVersionId);
    if (pis.isEmpty() || links.isEmpty() || cohortStudentIds.isEmpty()) {
      return List.of();
    }

    // Chọn lần học gần nhất (LATEST) cho mỗi cặp (studentId, cloId)
    Map<String, StudentResult> latestCloByStudentAndClo = new HashMap<>();
    for (StudentResult sr : allSectionCloResults) {
      if (sr.getStatus() != ResultStatus.COMPUTED) {
        continue;
      }
      String key = sr.getStudentId() + ":" + sr.getSubjectId();
      StudentResult existing = latestCloByStudentAndClo.get(key);
      if (existing == null || isLaterTerm(sr.getTermId(), existing.getTermId(), termMap)) {
        latestCloByStudentAndClo.put(key, sr);
      }
    }

    Map<String, List<CloPiLink>> linksByPi =
        links.stream().collect(Collectors.groupingBy(CloPiLink::getPiId));
    String cohortLabel = resolveCohortLabel(request);
    AggregateScopeType scopeType =
        request.getScope() == CalculationScope.COHORT
            ? AggregateScopeType.COHORT
            : AggregateScopeType.PROGRAM;

    List<StudentResult> allPiResults = new ArrayList<>();
    for (Pi pi : pis) {
      List<CloPiLink> piLinks = linksByPi.getOrDefault(pi.getId(), List.of());
      if (piLinks.isEmpty()) {
        continue;
      }
      double threshold =
          pi.getPassThreshold() != null ? pi.getPassThreshold() : DEFAULT_PASS_THRESHOLD;
      List<StudentResult> batchResults = new ArrayList<>();

      for (String studentId : cohortStudentIds) {
        double weightedSum = 0.0;
        double weightDenom = 0.0;
        List<StudentResult.ResultInput> inputs = new ArrayList<>();

        for (CloPiLink link : piLinks) {
          StudentResult cloRes = latestCloByStudentAndClo.get(studentId + ":" + link.getCloId());
          if (cloRes != null && cloRes.getValue() != null && link.getWeight() > 0) {
            weightedSum += link.getWeight() * cloRes.getValue();
            weightDenom += link.getWeight();
            inputs.add(
                StudentResult.ResultInput.builder()
                    .sourceType(ResultInputSourceType.STUDENT_RESULT)
                    .refId(cloRes.getId())
                    .normalizedValue(cloRes.getValue())
                    .weight(link.getWeight())
                    .build());
          }
        }

        StudentResult sr;
        if (weightDenom > 0.0) {
          double value = clamp01(weightedSum / weightDenom);
          sr =
              StudentResult.builder()
                  .id(new ObjectId().toHexString())
                  .runId(run.getId())
                  .level(ResultLevel.PI)
                  .subjectId(pi.getId())
                  .sectionId(null)
                  .assessmentId(null)
                  .studentId(studentId)
                  .termId(request.getTermId())
                  .status(ResultStatus.COMPUTED)
                  .value(value)
                  .passThreshold(threshold)
                  .passed(value >= threshold)
                  .completeness(
                      StudentResult.Completeness.builder()
                          .requiredCount(piLinks.size())
                          .availableCount(inputs.size())
                          .ratio((double) inputs.size() / piLinks.size())
                          .build())
                  .inputs(inputs)
                  .programVersionId(programVersionId)
                  .build();
        } else {
          sr =
              insufficientResult(
                  run.getId(),
                  ResultLevel.PI,
                  pi.getId(),
                  null,
                  null,
                  studentId,
                  request.getTermId(),
                  threshold,
                  piLinks.size(),
                  programVersionId,
                  null);
        }
        batchResults.add(sr);
      }

      acc.studentResults.addAll(batchResults);
      allPiResults.addAll(batchResults);

      AggregateResult agg =
          buildAggregate(
              run.getId(),
              ResultLevel.PI,
              pi.getId(),
              null,
              null,
              AggregateResult.Scope.builder()
                  .type(scopeType)
                  .refId(programVersionId)
                  .cohort(cohortLabel)
                  .termId(request.getTermId())
                  .build(),
              cohortStudentIds.size(),
              batchResults,
              threshold,
              programVersionId);
      acc.aggregateResults.add(agg);
    }
    return allPiResults;
  }

  private void computeLevel4Plo(
      CalculationRun run,
      CalculationRunRequest request,
      String programVersionId,
      List<Pi> pis,
      Set<String> cohortStudentIds,
      List<StudentResult> piResults,
      ExecutionAccumulator acc) {
    List<Plo> plos = ploRepository.findByProgramVersionIdOrderByDisplayOrderAsc(programVersionId);
    if (plos.isEmpty() || pis.isEmpty() || cohortStudentIds.isEmpty()) {
      return;
    }

    Map<String, List<Pi>> pisByPlo = pis.stream().collect(Collectors.groupingBy(Pi::getPloId));
    Map<String, StudentResult> piResByStudentAndPi = new HashMap<>();
    for (StudentResult sr : piResults) {
      if (sr.getStatus() == ResultStatus.COMPUTED) {
        piResByStudentAndPi.put(sr.getStudentId() + ":" + sr.getSubjectId(), sr);
      }
    }

    String cohortLabel = resolveCohortLabel(request);
    AggregateScopeType scopeType =
        request.getScope() == CalculationScope.COHORT
            ? AggregateScopeType.COHORT
            : AggregateScopeType.PROGRAM;

    for (Plo plo : plos) {
      List<Pi> childPis = pisByPlo.getOrDefault(plo.getId(), List.of());
      if (childPis.isEmpty()) {
        continue;
      }
      double weightSum =
          childPis.stream().mapToDouble(p -> p.getWeight() != null ? p.getWeight() : 0.0).sum();
      if (Math.abs(weightSum - 1.0) > WEIGHT_TOLERANCE) {
        throw new BusinessRuleViolationException(
            "Tổng trọng số các PI thuộc PLO "
                + plo.getCode()
                + " phải bằng 1.0 (hiện tại: "
                + weightSum
                + ")");
      }

      double threshold =
          plo.getPassThreshold() != null ? plo.getPassThreshold() : DEFAULT_PASS_THRESHOLD;
      List<StudentResult> batchResults = new ArrayList<>();

      for (String studentId : cohortStudentIds) {
        double weightedSum = 0.0;
        double weightDenom = 0.0;
        List<StudentResult.ResultInput> inputs = new ArrayList<>();

        for (Pi pi : childPis) {
          StudentResult piRes = piResByStudentAndPi.get(studentId + ":" + pi.getId());
          double w = pi.getWeight() != null ? pi.getWeight() : 0.0;
          if (piRes != null && piRes.getValue() != null && w > 0) {
            weightedSum += w * piRes.getValue();
            weightDenom += w;
            inputs.add(
                StudentResult.ResultInput.builder()
                    .sourceType(ResultInputSourceType.STUDENT_RESULT)
                    .refId(piRes.getId())
                    .normalizedValue(piRes.getValue())
                    .weight(w)
                    .build());
          }
        }

        StudentResult sr;
        if (weightDenom > 0.0) {
          double value = clamp01(weightedSum / weightDenom);
          sr =
              StudentResult.builder()
                  .id(new ObjectId().toHexString())
                  .runId(run.getId())
                  .level(ResultLevel.PLO)
                  .subjectId(plo.getId())
                  .sectionId(null)
                  .assessmentId(null)
                  .studentId(studentId)
                  .termId(request.getTermId())
                  .status(ResultStatus.COMPUTED)
                  .value(value)
                  .passThreshold(threshold)
                  .passed(value >= threshold)
                  .completeness(
                      StudentResult.Completeness.builder()
                          .requiredCount(childPis.size())
                          .availableCount(inputs.size())
                          .ratio((double) inputs.size() / childPis.size())
                          .build())
                  .inputs(inputs)
                  .programVersionId(programVersionId)
                  .build();
        } else {
          sr =
              insufficientResult(
                  run.getId(),
                  ResultLevel.PLO,
                  plo.getId(),
                  null,
                  null,
                  studentId,
                  request.getTermId(),
                  threshold,
                  childPis.size(),
                  programVersionId,
                  null);
        }
        batchResults.add(sr);
      }

      acc.studentResults.addAll(batchResults);

      AggregateResult agg =
          buildAggregate(
              run.getId(),
              ResultLevel.PLO,
              plo.getId(),
              null,
              null,
              AggregateResult.Scope.builder()
                  .type(scopeType)
                  .refId(programVersionId)
                  .cohort(cohortLabel)
                  .termId(request.getTermId())
                  .build(),
              cohortStudentIds.size(),
              batchResults,
              threshold,
              programVersionId);
      acc.aggregateResults.add(agg);
    }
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
    // ADMIN và QA có quyền chạy tính toán toàn diện
    if (principal.getRoles().contains(Role.ADMIN) || principal.getRoles().contains(Role.QA)) {
      return;
    }

    boolean isPm = principal.getRoles().contains(Role.PROGRAM_MANAGER);
    boolean isLecturer = principal.getRoles().contains(Role.LECTURER);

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

  private String resolveProgramVersionId(
      CalculationRunRequest request, List<CourseSection> sections) {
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

  private boolean isLaterTerm(
      String candidateTermId, String currentTermId, Map<String, Term> termMap) {
    if (candidateTermId == null) {
      return false;
    }
    if (currentTermId == null) {
      return true;
    }
    Term cand = termMap.get(candidateTermId);
    Term curr = termMap.get(currentTermId);
    if (cand != null
        && curr != null
        && cand.getStartDate() != null
        && curr.getStartDate() != null) {
      return cand.getStartDate().isAfter(curr.getStartDate());
    }
    return candidateTermId.compareTo(currentTermId) > 0;
  }

  private AggregateResult buildAggregate(
      String runId,
      ResultLevel level,
      String subjectId,
      String sectionId,
      String assessmentId,
      AggregateResult.Scope scope,
      int enrolledCount,
      List<StudentResult> studentResults,
      double threshold,
      String programVersionId) {
    List<StudentResult> computed =
        studentResults.stream()
            .filter(r -> r.getStatus() == ResultStatus.COMPUTED && r.getValue() != null)
            .toList();
    int passed = (int) computed.stream().filter(r -> Boolean.TRUE.equals(r.getPassed())).count();
    int failed = computed.size() - passed;
    Double mean =
        computed.isEmpty()
            ? null
            : computed.stream().mapToDouble(StudentResult::getValue).average().orElse(0.0);
    Double passRate = computed.isEmpty() ? null : (double) passed / computed.size();
    double dataCompleteness = enrolledCount > 0 ? (double) computed.size() / enrolledCount : 0.0;

    return AggregateResult.builder()
        .id(new ObjectId().toHexString())
        .runId(runId)
        .level(level)
        .subjectId(subjectId)
        .sectionId(sectionId)
        .assessmentId(assessmentId)
        .scope(scope)
        .counts(
            AggregateResult.Counts.builder()
                .enrolled(enrolledCount)
                .passed(passed)
                .failed(failed)
                .build())
        .mean(mean)
        .passRate(passRate)
        .passThreshold(threshold)
        .dataCompleteness(dataCompleteness)
        .programVersionId(programVersionId)
        .build();
  }

  private StudentResult insufficientResult(
      String runId,
      ResultLevel level,
      String subjectId,
      String sectionId,
      String assessmentId,
      String studentId,
      String termId,
      double threshold,
      int requiredCount,
      String programVersionId,
      String syllabusId) {
    return StudentResult.builder()
        .id(new ObjectId().toHexString())
        .runId(runId)
        .level(level)
        .subjectId(subjectId)
        .sectionId(sectionId)
        .assessmentId(assessmentId)
        .studentId(studentId)
        .termId(termId)
        .status(ResultStatus.INSUFFICIENT_DATA)
        .value(null)
        .passThreshold(threshold)
        .passed(null)
        .completeness(
            StudentResult.Completeness.builder()
                .requiredCount(requiredCount)
                .availableCount(0)
                .ratio(0.0)
                .build())
        .inputs(List.of())
        .programVersionId(programVersionId)
        .syllabusId(syllabusId)
        .build();
  }

  private List<CalculationRunResponse> toRunResponses(
      List<CalculationRun> runs,
      Map<String, Long> studentCounts,
      Map<String, Long> aggregateCounts) {
    if (runs == null || runs.isEmpty()) {
      return List.of();
    }
    List<String> pvIds = runs.stream().map(CalculationRun::getProgramVersionId).toList();
    List<String> sectionIds =
        runs.stream()
            .map(CalculationRun::getScopeRef)
            .filter(Objects::nonNull)
            .flatMap(ref -> safeList(ref.getSectionIds()).stream())
            .toList();
    List<String> termIds =
        runs.stream()
            .map(CalculationRun::getScopeRef)
            .filter(Objects::nonNull)
            .map(CalculationRun.ScopeRef::getTermId)
            .toList();
    List<String> courseIds =
        runs.stream()
            .map(CalculationRun::getScopeRef)
            .filter(Objects::nonNull)
            .flatMap(ref -> safeList(ref.getCourseIds()).stream())
            .toList();

    ResultContext ctx = loadResultContext(pvIds, sectionIds, termIds, courseIds, List.of());

    return runs.stream()
        .map(
            run -> {
              ProgramVersion pv = resolveProgramVersion(ctx, run.getProgramVersionId());
              Program program = resolveProgram(ctx, pv);
              CalculationRun.ScopeRef scopeRef = run.getScopeRef();
              List<String> runSectionIds =
                  scopeRef != null ? safeList(scopeRef.getSectionIds()) : List.of();
              List<CourseSection> runSections =
                  runSectionIds.stream()
                      .map(id -> resolveSection(ctx, id))
                      .filter(Objects::nonNull)
                      .toList();
              List<String> sectionCodes =
                  runSections.stream()
                      .map(CourseSection::getCode)
                      .filter(CalculationServiceImpl::hasText)
                      .toList();

              String resolvedTermId = scopeRef != null ? scopeRef.getTermId() : null;
              if (!hasText(resolvedTermId)) {
                Set<String> sectionTermIds =
                    runSections.stream()
                        .map(CourseSection::getTermId)
                        .filter(CalculationServiceImpl::hasText)
                        .collect(Collectors.toCollection(LinkedHashSet::new));
                if (sectionTermIds.size() == 1) {
                  resolvedTermId = sectionTermIds.iterator().next();
                }
              }
              Term term = resolveTerm(ctx, resolvedTermId);

              Set<String> runCourseIds =
                  scopeRef != null
                      ? safeList(scopeRef.getCourseIds()).stream()
                          .filter(CalculationServiceImpl::hasText)
                          .collect(Collectors.toCollection(LinkedHashSet::new))
                      : new LinkedHashSet<>();
              if (runCourseIds.isEmpty()) {
                runSections.stream()
                    .map(CourseSection::getCourseId)
                    .filter(CalculationServiceImpl::hasText)
                    .forEach(runCourseIds::add);
              }
              Course singleCourse =
                  runCourseIds.size() == 1
                      ? resolveCourse(ctx, runCourseIds.iterator().next())
                      : null;

              return CalculationRunResponse.builder()
                  .id(run.getId())
                  .scope(run.getScope())
                  .scopeRef(run.getScopeRef())
                  .lockKey(run.getLockKey())
                  .programVersionId(run.getProgramVersionId())
                  .programCode(program != null ? program.getCode() : null)
                  .programName(program != null ? program.getName() : null)
                  .programVersion(pv != null ? pv.getVersion() : null)
                  .termCode(term != null ? term.getCode() : null)
                  .sectionCodes(sectionCodes)
                  .courseCode(singleCourse != null ? singleCourse.getCode() : null)
                  .courseName(singleCourse != null ? singleCourse.getName() : null)
                  .syllabusIds(run.getSyllabusIds())
                  .official(run.isOfficial())
                  .dataSnapshot(run.getDataSnapshot())
                  .stale(run.isStale())
                  .staleReason(run.getStaleReason())
                  .status(run.getStatus())
                  .errorMessage(run.getErrorMessage())
                  .triggeredBy(run.getTriggeredBy())
                  .startedAt(run.getStartedAt())
                  .finishedAt(run.getFinishedAt())
                  .studentResultCount(studentCounts.getOrDefault(run.getId(), 0L))
                  .aggregateResultCount(aggregateCounts.getOrDefault(run.getId(), 0L))
                  .build();
            })
        .toList();
  }

  private AggregateResultResponse toAggregateResponse(
      AggregateResult r, String subjectCode, ResultContext ctx) {
    int enrolled =
        r.getCounts() != null && r.getCounts().getEnrolled() != null
            ? r.getCounts().getEnrolled()
            : 0;
    int passed =
        r.getCounts() != null && r.getCounts().getPassed() != null ? r.getCounts().getPassed() : 0;
    int failed =
        r.getCounts() != null && r.getCounts().getFailed() != null ? r.getCounts().getFailed() : 0;
    int evaluated = passed + failed;
    int insufficient = Math.max(0, enrolled - evaluated);
    Double passRateOfEnrolled = enrolled > 0 ? (double) passed / enrolled : null;

    ProgramVersion pv = resolveProgramVersion(ctx, r.getProgramVersionId());
    Program program = resolveProgram(ctx, pv);
    CourseSection section = resolveSection(ctx, r.getSectionId());
    Course course = resolveCourse(ctx, section != null ? section.getCourseId() : null);
    String scopeTermId = r.getScope() != null ? r.getScope().getTermId() : null;
    String resolvedTermId =
        hasText(scopeTermId) ? scopeTermId : (section != null ? section.getTermId() : null);
    Term term = resolveTerm(ctx, resolvedTermId);
    Assessment assessment = resolveAssessment(ctx, r.getAssessmentId());

    return AggregateResultResponse.builder()
        .id(r.getId())
        .runId(r.getRunId())
        .level(r.getLevel())
        .subjectId(r.getSubjectId())
        .subjectCode(subjectCode)
        .sectionId(r.getSectionId())
        .sectionCode(section != null ? section.getCode() : null)
        .courseCode(course != null ? course.getCode() : null)
        .courseName(course != null ? course.getName() : null)
        .assessmentId(r.getAssessmentId())
        .assessmentName(assessment != null ? assessment.getName() : null)
        .assessmentType(assessment != null ? assessment.getType() : null)
        .termCode(term != null ? term.getCode() : null)
        .scope(r.getScope())
        .counts(r.getCounts())
        .evaluated(evaluated)
        .insufficientData(insufficient)
        .mean(r.getMean())
        .passRate(r.getPassRate())
        .passRateOfEnrolled(passRateOfEnrolled)
        .passThreshold(r.getPassThreshold())
        .dataCompleteness(r.getDataCompleteness())
        .programVersionId(r.getProgramVersionId())
        .programCode(program != null ? program.getCode() : null)
        .programName(program != null ? program.getName() : null)
        .programVersion(pv != null ? pv.getVersion() : null)
        .build();
  }

  private ResultContext loadResultContext(
      Collection<String> rawPvIds,
      Collection<String> rawSectionIds,
      Collection<String> rawTermIds,
      Collection<String> rawCourseIds,
      Collection<String> rawAssessmentIds) {
    Set<String> pvIds = cleanIds(rawPvIds);
    Set<String> sectionIds = cleanIds(rawSectionIds);
    Set<String> termIds = cleanIds(rawTermIds);
    Set<String> courseIds = cleanIds(rawCourseIds);
    Set<String> assessmentIds = cleanIds(rawAssessmentIds);

    Map<String, CourseSection> sections =
        sectionIds.isEmpty()
            ? Map.of()
            : courseSectionRepository.findAllById(sectionIds).stream()
                .collect(Collectors.toMap(CourseSection::getId, Function.identity(), (a, b) -> a));
    for (CourseSection sec : sections.values()) {
      if (hasText(sec.getTermId())) {
        termIds.add(sec.getTermId());
      }
      if (hasText(sec.getCourseId())) {
        courseIds.add(sec.getCourseId());
      }
    }

    Map<String, ProgramVersion> pvs =
        pvIds.isEmpty()
            ? Map.of()
            : programVersionRepository.findAllById(pvIds).stream()
                .collect(Collectors.toMap(ProgramVersion::getId, Function.identity(), (a, b) -> a));
    Set<String> programIds = new LinkedHashSet<>();
    for (ProgramVersion pv : pvs.values()) {
      if (hasText(pv.getProgramId())) {
        programIds.add(pv.getProgramId());
      }
    }
    Map<String, Program> programs =
        programIds.isEmpty()
            ? Map.of()
            : programRepository.findAllById(programIds).stream()
                .collect(Collectors.toMap(Program::getId, Function.identity(), (a, b) -> a));

    Map<String, Term> terms =
        termIds.isEmpty()
            ? Map.of()
            : termRepository.findAllById(termIds).stream()
                .collect(Collectors.toMap(Term::getId, Function.identity(), (a, b) -> a));
    Map<String, Course> courses =
        courseIds.isEmpty()
            ? Map.of()
            : courseRepository.findAllById(courseIds).stream()
                .collect(Collectors.toMap(Course::getId, Function.identity(), (a, b) -> a));
    Map<String, Assessment> assessments =
        assessmentIds.isEmpty()
            ? Map.of()
            : assessmentRepository.findAllById(assessmentIds).stream()
                .collect(Collectors.toMap(Assessment::getId, Function.identity(), (a, b) -> a));

    return new ResultContext(pvs, programs, sections, terms, courses, assessments);
  }

  private static Set<String> cleanIds(Collection<String> rawIds) {
    Set<String> cleaned = new LinkedHashSet<>();
    if (rawIds != null) {
      for (String id : rawIds) {
        if (hasText(id)) {
          cleaned.add(id);
        }
      }
    }
    return cleaned;
  }

  private static boolean hasText(String value) {
    return value != null && !value.isBlank();
  }

  private ProgramVersion resolveProgramVersion(ResultContext ctx, String pvId) {
    return hasText(pvId) ? ctx.programVersions().get(pvId) : null;
  }

  private Program resolveProgram(ResultContext ctx, ProgramVersion pv) {
    return pv != null && hasText(pv.getProgramId()) ? ctx.programs().get(pv.getProgramId()) : null;
  }

  private CourseSection resolveSection(ResultContext ctx, String sectionId) {
    return hasText(sectionId) ? ctx.sections().get(sectionId) : null;
  }

  private Term resolveTerm(ResultContext ctx, String termId) {
    return hasText(termId) ? ctx.terms().get(termId) : null;
  }

  private Course resolveCourse(ResultContext ctx, String courseId) {
    return hasText(courseId) ? ctx.courses().get(courseId) : null;
  }

  private Assessment resolveAssessment(ResultContext ctx, String assessmentId) {
    return hasText(assessmentId) ? ctx.assessments().get(assessmentId) : null;
  }

  private record ResultContext(
      Map<String, ProgramVersion> programVersions,
      Map<String, Program> programs,
      Map<String, CourseSection> sections,
      Map<String, Term> terms,
      Map<String, Course> courses,
      Map<String, Assessment> assessments) {}

  private Map<String, String> loadStudentRefs(List<StudentResult> results) {
    List<String> ids = results.stream().map(StudentResult::getStudentId).distinct().toList();
    return studentRepository.findAllById(ids).stream()
        .collect(Collectors.toMap(Student::getId, Student::getStudentCode, (a, b) -> a));
  }

  private Map<String, String> loadSubjectCodes(Collection<String> subjectIds) {
    Set<String> unique = new LinkedHashSet<>(subjectIds);
    Map<String, String> codes = new HashMap<>();
    cloRepository.findAllById(unique).forEach(c -> codes.put(c.getId(), c.getCode()));
    piRepository.findAllById(unique).forEach(p -> codes.put(p.getId(), p.getCode()));
    ploRepository.findAllById(unique).forEach(p -> codes.put(p.getId(), p.getCode()));
    return codes;
  }

  private void ensureRunExists(String runId) {
    if (!calculationRunRepository.existsById(runId)) {
      throw new ResourceNotFoundException("Không tìm thấy lượt tính: " + runId);
    }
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

  private String resolveCohortLabel(CalculationRunRequest request) {
    List<String> cohorts = safeList(request.getCohorts());
    return cohorts.isEmpty() ? null : String.join(",", cohorts);
  }

  private double extractCloThreshold(Clo clo) {
    if (clo.getMeasurement() != null && clo.getMeasurement().getDefaultPassThreshold() != null) {
      return clo.getMeasurement().getDefaultPassThreshold();
    }
    return DEFAULT_PASS_THRESHOLD;
  }

  private double clamp01(double value) {
    return Math.max(0.0, Math.min(1.0, value));
  }

  private <T> List<T> safeList(List<T> list) {
    return list != null ? list : Collections.emptyList();
  }

  private record AssessmentWeightPair(String assessmentId, double weight) {}

  private static final class ExecutionAccumulator {
    final List<StudentResult> studentResults = new ArrayList<>();
    final List<AggregateResult> aggregateResults = new ArrayList<>();
    CalculationRun.DataSnapshot dataSnapshot;
  }
}
