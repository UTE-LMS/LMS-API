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
import com.hcmute.lms.lmsapi.dto.calculation.StudentResultResponse;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.enums.AssessmentStatus;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.CalculationStatus;
import com.hcmute.lms.lmsapi.enums.EnrollmentStatus;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.enums.ResultStatus;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/**
 * Triển khai engine đo lường chuẩn đầu ra 3 cấp độ chính thức (F06: CLO -> PI -> PLO, ADR 0024).
 */
@Service
@RequiredArgsConstructor
public class CalculationServiceImpl implements CalculationService {

  private static final int SCORE_LOAD_SECTION_CHUNK_SIZE = 25;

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

  @Override
  public CalculationRunResponse triggerCalculation(CalculationRunRequest request, String actorId) {
    List<CourseSection> sections = calculationScopeResolver.resolveSections(request);
    calculationScopeResolver.verifyCurrentUserScopeAccess(
        request, sections, getCurrentUserPrincipal());

    String programVersionId = calculationScopeResolver.resolveProgramVersionId(request);
    String lockKey = calculationScopeResolver.buildLockKey(request, programVersionId, sections);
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
      run.setStatus(CalculationStatus.SUCCESS);
      run.setFinishedAt(Instant.now());
      CalculationRun savedRun = calculationRunRepository.save(run);
      auditService.record(
          AuditAction.RUN_CALCULATION,
          new AuditEntity("calculation_runs", savedRun.getId()),
          null,
          Map.of("scope", savedRun.getScope().name(), "status", savedRun.getStatus().name()),
          "Chạy đo lường chuẩn đầu ra 3 cấp độ (CLO -> PI -> PLO)");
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
              : calculationScopeResolver.filterEnrollmentsByCohort(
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

    // Cấp độ 3 & 4: PI -> PLO, gom theo programVersionId của từng sinh viên để sinh viên
    // khác khóa/khoa học chung một lớp vẫn được gán về đúng CTĐT của mình. Nếu người chạy
    // chỉ định programVersionId thì chỉ tính nhóm sinh viên đó; sinh viên chưa được gán
    // version chỉ có kết quả tới cấp CLO, không tự gán PI/PLO của version khác.
    List<String> cohorts = safeList(request.getCohorts());
    String cohortLabel = cohorts.isEmpty() ? null : String.join(",", cohorts);
    Map<String, Set<String>> studentIdsByProgramVersionId =
        calculationScopeResolver.groupStudentIdsByProgramVersion(
            cohortStudentIds, programVersionId);
    for (Map.Entry<String, Set<String>> entry : studentIdsByProgramVersionId.entrySet()) {
      CalculationPersistenceHelper.ProgramCalculationInputs inputs =
          calculationPersistenceHelper.loadProgramCalculationInputs(
              entry.getKey(), allSectionCloResults);
      programOutcomeCalculationEngine.computeProgramLevels(
          run,
          request.getScope(),
          request.getTermId(),
          cohortLabel,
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
