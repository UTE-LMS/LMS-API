package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AggregateResult;
import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentCloResult;
import com.hcmute.lms.lmsapi.document.AuditEntity;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Enrollment;
import com.hcmute.lms.lmsapi.document.StudentResult;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.calculation.AggregateResultResponse;
import com.hcmute.lms.lmsapi.dto.calculation.CalculationRunRequest;
import com.hcmute.lms.lmsapi.dto.calculation.CalculationRunResponse;
import com.hcmute.lms.lmsapi.dto.calculation.ExcludedStudentResponse;
import com.hcmute.lms.lmsapi.dto.calculation.StudentResultResponse;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.enums.AssessmentStatus;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.CalculationScope;
import com.hcmute.lms.lmsapi.enums.CalculationStatus;
import com.hcmute.lms.lmsapi.enums.EnrollmentStatus;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.enums.ResultStatus;
import com.hcmute.lms.lmsapi.enums.StudentStatus;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.repository.AssessmentCloResultRepository;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CalculationRunRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.EnrollmentRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.repository.TermRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.service.CalculationService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/**
 * Triển khai engine đo lường chuẩn đầu ra 3 cấp độ chính thức (F06: CLO -> PI -> PLO, ADR 0024).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CalculationServiceImpl implements CalculationService {

  private static final int SCORE_LOAD_SECTION_CHUNK_SIZE = 25;
  private static final String GENERIC_CALCULATION_ERROR =
      "Lỗi hệ thống trong quá trình tính toán đo lường; vui lòng thử lại hoặc liên hệ quản trị viên.";

  private final CalculationRunRepository calculationRunRepository;
  private final SyllabusRepository syllabusRepository;
  private final AssessmentRepository assessmentRepository;
  private final AssessmentCloResultRepository assessmentCloResultRepository;
  private final AssessmentAttainmentProcessor assessmentAttainmentProcessor;
  private final EnrollmentRepository enrollmentRepository;
  private final CloRepository cloRepository;
  private final TermRepository termRepository;
  private final AuditService auditService;
  private final CourseCloCalculationEngine courseCloCalculationEngine;
  private final ProgramOutcomeCalculationEngine programOutcomeCalculationEngine;
  private final CalculationPersistenceHelper calculationPersistenceHelper;
  private final CalculationScopeResolver calculationScopeResolver;
  private final CalculationQueryHelper calculationQueryHelper;
  private final CalculationResponseAssembler responseAssembler;
  private final Executor calculationTaskExecutor;

  @Value("${app.calculation.sync-wait-ms:5000}")
  private long syncWaitMs = 5000L;

  void setSyncWaitMs(long syncWaitMs) {
    this.syncWaitMs = syncWaitMs;
  }

  @Override
  public CalculationRunResponse triggerCalculation(CalculationRunRequest request, String actorId) {
    List<CourseSection> sections = calculationScopeResolver.resolveSections(request);
    UserPrincipal principal = getCurrentUserPrincipal();
    calculationScopeResolver.verifyCurrentUserScopeAccess(request, sections, principal);

    String programVersionId = calculationScopeResolver.resolveProgramVersionId(request);
    String lockKey = calculationScopeResolver.buildLockKey(request, programVersionId, sections);
    if (calculationRunRepository.existsByLockKeyAndStatusIn(
        lockKey, CalculationStaleRunRecovery.RUNNING_STATUSES)) {
      throw new BusinessRuleViolationException(
          "Đang có lượt tính toán chạy cùng phạm vi (lockKey=" + lockKey + ")");
    }

    String actorFacultyId = principal != null ? principal.getFacultyId() : null;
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

    // Bản sao bất biến cho phản hồi 202 Accepted khi quá thời gian chờ, tránh data race với worker.
    CalculationRun initialSnapshot = copyRunSnapshot(run);

    CompletableFuture<CalculationRunResponse> future =
        CompletableFuture.supplyAsync(
            () ->
                runCalculationInBackground(
                    run, request, sections, programVersionId, actorId, actorFacultyId),
            calculationTaskExecutor);

    long waitMs = Math.max(0L, syncWaitMs);
    try {
      return future.get(waitMs, TimeUnit.MILLISECONDS);
    } catch (TimeoutException ex) {
      log.info(
          "Calculation run [{}] exceeded sync wait window ({} ms); continuing in background",
          initialSnapshot.getId(),
          waitMs);
      return toRunResponse(initialSnapshot, 0L, 0L);
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      log.warn(
          "Interrupted while waiting for calculation run [{}]; continuing in background",
          initialSnapshot.getId());
      return toRunResponse(initialSnapshot, 0L, 0L);
    } catch (ExecutionException ex) {
      if (ex.getCause() instanceof Error err) {
        throw err;
      }
      log.error(
          "Unexpected execution exception waiting for calculation run [{}]",
          initialSnapshot.getId(),
          ex.getCause());
      return toRunResponse(initialSnapshot, 0L, 0L);
    }
  }

  private CalculationRunResponse runCalculationInBackground(
      CalculationRun run,
      CalculationRunRequest request,
      List<CourseSection> sections,
      String programVersionId,
      String actorId,
      String actorFacultyId) {
    try {
      CourseCloCalculationEngine.CalculationAccumulator acc =
          executeFourLevelCalculation(run, request, sections, programVersionId);
      run.setStatus(CalculationStatus.SUCCESS);
      run.setFinishedAt(Instant.now());
      CalculationRun savedRun = calculationRunRepository.save(run);

      Map<String, Object> auditAfter = new LinkedHashMap<>();
      auditAfter.put("scope", savedRun.getScope().name());
      auditAfter.put("status", savedRun.getStatus().name());
      if (hasText(actorFacultyId)) {
        auditAfter.put("facultyId", actorFacultyId);
      }
      auditService.record(
          AuditAction.RUN_CALCULATION,
          new AuditEntity("calculation_runs", savedRun.getId()),
          null,
          auditAfter,
          "Chạy đo lường chuẩn đầu ra 3 cấp độ (CLO -> PI -> PLO)",
          actorId,
          null);
      return toRunResponse(savedRun, acc.studentResults.size(), acc.aggregateResults.size());
    } catch (Exception ex) {
      String userMessage = resolveUserFriendlyErrorMessage(run.getId(), ex);
      run.setStatus(CalculationStatus.FAILED);
      run.setErrorMessage(userMessage);
      run.setFinishedAt(Instant.now());
      CalculationRun failedRun = calculationRunRepository.save(run);
      return toRunResponse(failedRun, 0L, 0L);
    }
  }

  private String resolveUserFriendlyErrorMessage(String runId, Exception ex) {
    if (ex instanceof BusinessRuleViolationException
        || ex instanceof ResourceNotFoundException
        || ex instanceof IllegalArgumentException) {
      log.warn(
          "Calculation run [{}] failed due to business/input error: {}", runId, ex.getMessage());
      return hasText(ex.getMessage()) ? ex.getMessage() : GENERIC_CALCULATION_ERROR;
    }
    log.error("Calculation run [{}] failed with internal error", runId, ex);
    return GENERIC_CALCULATION_ERROR;
  }

  private CalculationRunResponse toRunResponse(
      CalculationRun run, long studentCount, long aggregateCount) {
    return responseAssembler
        .toRunResponses(
            List.of(run), Map.of(run.getId(), studentCount), Map.of(run.getId(), aggregateCount))
        .get(0);
  }

  private static CalculationRun copyRunSnapshot(CalculationRun source) {
    return CalculationRun.builder()
        .id(source.getId())
        .scope(source.getScope())
        .scopeRef(source.getScopeRef())
        .lockKey(source.getLockKey())
        .programVersionId(source.getProgramVersionId())
        .syllabusIds(
            source.getSyllabusIds() != null ? List.copyOf(source.getSyllabusIds()) : List.of())
        .official(source.isOfficial())
        .stale(source.isStale())
        .staleReason(source.getStaleReason())
        .status(source.getStatus())
        .errorMessage(source.getErrorMessage())
        .triggeredBy(source.getTriggeredBy())
        .startedAt(source.getStartedAt())
        .finishedAt(source.getFinishedAt())
        .build();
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
  public PageResponse<ExcludedStudentResponse> getExcludedStudents(
      String runId, StudentStatus status, int page, int size) {
    return calculationQueryHelper.getExcludedStudents(runId, status, page, size);
  }

  @Override
  public com.hcmute.lms.lmsapi.dto.calculation.DashboardSummaryResponse getDashboardSummary() {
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

    Set<String> termIds = new LinkedHashSet<>();
    for (CourseSection section : sections) {
      if (hasText(section.getTermId())) {
        termIds.add(section.getTermId());
      }
    }
    if (hasText(request.getTermId())) {
      termIds.add(request.getTermId());
    }
    Map<String, Term> termMap =
        termIds.isEmpty()
            ? Map.of()
            : termRepository.findAllById(termIds).stream()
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
              : enrollmentRepository.findBySectionIdInAndStatus(
                  sectionIds, EnrollmentStatus.ENROLLED);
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
        Map<String, List<AssessmentCloResult>> precomputedBySectionId =
            chunkSectionIds.isEmpty()
                ? Map.of()
                : assessmentCloResultRepository.findBySectionIdIn(chunkSectionIds).stream()
                    .collect(Collectors.groupingBy(AssessmentCloResult::getSectionId));

        for (CourseSection section : chunkSections) {
          Syllabus syllabus =
              section.getSyllabusId() != null ? syllabusMap.get(section.getSyllabusId()) : null;
          if (syllabus == null) {
            throw new ResourceNotFoundException(
                "Không tìm thấy đề cương của lớp: " + section.getCode());
          }
          List<Clo> clos = closBySyllabusId.getOrDefault(syllabus.getId(), List.of());

          List<Enrollment> enrollments =
              enrollmentsBySectionId.getOrDefault(section.getId(), List.of());
          List<String> studentIds = enrollments.stream().map(Enrollment::getStudentId).toList();
          cohortStudentIds.addAll(studentIds);

          List<Assessment> assessments =
              assessmentsBySectionId.getOrDefault(section.getId(), List.of());

          List<AssessmentCloResult> sectionAcr =
              new ArrayList<>(precomputedBySectionId.getOrDefault(section.getId(), List.of()));
          Set<String> assessmentsWithAcr = new HashSet<>();
          for (AssessmentCloResult acr : sectionAcr) {
            if (acr.getAssessmentId() != null) {
              assessmentsWithAcr.add(acr.getAssessmentId());
            }
          }

          // Tương thích ngược: bài kiểm tra đã SCORE_ENTERED từ trước khi áp dụng ADR 0024 chưa có
          // bản ghi assessment_clo_results thì tính và lưu 1 lần tại đây.
          for (Assessment assessment : assessments) {
            if (assessment.getStatus() == AssessmentStatus.SCORE_ENTERED
                && !assessmentsWithAcr.contains(assessment.getId())) {
              Instant fallbackAt = Instant.now();
              CourseCloCalculationEngine.AssessmentAttainmentComputeResult computed =
                  assessmentAttainmentProcessor.recalculateAndSave(section, assessment, fallbackAt);
              sectionAcr.addAll(computed.studentResults());
              assessmentsWithAcr.add(assessment.getId());
            }
          }

          Map<String, Map<String, AssessmentCloResult>> level1ByAssessmentClo = new HashMap<>();
          for (AssessmentCloResult acr : sectionAcr) {
            if (acr.getAssessmentId() == null
                || acr.getCloId() == null
                || acr.getStudentId() == null) {
              continue;
            }
            if (acr.getStatus() == ResultStatus.COMPUTED && acr.getInputs() != null) {
              totalScores += acr.getInputs().size();
            }
            level1ByAssessmentClo
                .computeIfAbsent(acr.getAssessmentId() + ":" + acr.getCloId(), k -> new HashMap<>())
                .put(acr.getStudentId(), acr);
          }

          for (Assessment assessment : assessments) {
            Instant calculatedAt =
                assessment.getAttainmentSummary() != null
                    ? assessment.getAttainmentSummary().getCalculatedAt()
                    : null;
            if (calculatedAt != null
                && (lastScoreUpdatedAt == null || calculatedAt.isAfter(lastScoreUpdatedAt))) {
              lastScoreUpdatedAt = calculatedAt;
            }
          }

          // Cấp độ CLO toàn học phần: tái sử dụng kết quả assessment_clo_results đã tính sẵn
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

    // Cấp độ 3 & 4: PI -> PLO, chỉ tính sinh viên đã tốt nghiệp (GRADUATED) và gom theo
    // programVersionId của từng sinh viên (ADR 0029). Vết sinh viên chưa tốt nghiệp được lưu vào
    // CalculationRun để kiểm tra/tra cứu kể cả khi lượt chạy PROGRAM bị dừng do 0 SV tốt nghiệp.
    CalculationScopeResolver.ProgramStudentEligibility eligibility =
        calculationScopeResolver.resolveProgramStudentEligibility(
            cohortStudentIds, programVersionId);
    run.setEligibilitySummary(eligibility.summary());
    run.setExcludedStudents(eligibility.excludedStudents());

    if (request.getScope() == CalculationScope.PROGRAM
        && eligibility.eligibleByProgramVersion().isEmpty()) {
      throw new BusinessRuleViolationException(
          CalculationScopeResolver.formatNoGraduatedStudentsError(eligibility.summary()));
    }

    for (Map.Entry<String, Set<String>> entry : eligibility.eligibleByProgramVersion().entrySet()) {
      CalculationPersistenceHelper.ProgramCalculationInputs inputs =
          calculationPersistenceHelper.loadProgramCalculationInputs(
              entry.getKey(), allSectionCloResults);
      programOutcomeCalculationEngine.computeProgramLevels(
          run,
          request.getScope(),
          request.getTermId(),
          null,
          entry.getKey(),
          inputs.pis(),
          inputs.plos(),
          inputs.links(),
          inputs.courseIdByCloId(),
          entry.getValue(),
          allSectionCloResults,
          termMap,
          acc);
    }

    // Ghi hàng loạt theo từng lô lớn sau khi toàn bộ 4 cấp độ đã tính toán hợp lệ
    calculationPersistenceHelper.bulkInsertInBatches(acc.studentResults, StudentResult.class);
    calculationPersistenceHelper.bulkInsertInBatches(acc.aggregateResults, AggregateResult.class);

    run.setDataSnapshot(
        CalculationRun.DataSnapshot.builder()
            .totalScores(totalScores)
            .lastScoreUpdatedAt(lastScoreUpdatedAt)
            .scoreChecksum(
                "SCORES:"
                    + totalScores
                    + ":"
                    + (lastScoreUpdatedAt != null ? lastScoreUpdatedAt.toEpochMilli() : 0L))
            .build());
    return acc;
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
