package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.AuditEntity;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.dto.calculation.CalculationRunRequest;
import com.hcmute.lms.lmsapi.dto.calculation.CalculationRunResponse;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.CalculationScope;
import com.hcmute.lms.lmsapi.enums.CalculationStatus;
import com.hcmute.lms.lmsapi.enums.StudentStatus;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.repository.AssessmentCloResultRepository;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CalculationRunRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.EnrollmentRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.repository.TermRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("CalculationServiceImpl Hybrid Async Unit Tests (F06)")
class CalculationServiceImplTest {

  private static final String RUN_ID = "671dcba5f123456789abcd01";
  private static final String PV_ID = "671dcba5f123456789abcd02";
  private static final String SEC_ID = "671dcba5f123456789abcd03";
  private static final String ACTOR_ID = "671dcba5f123456789abcd04";
  private static final String SYLLABUS_ID = "671dcba5f123456789abcd05";

  @Mock private CalculationRunRepository calculationRunRepository;
  @Mock private SyllabusRepository syllabusRepository;
  @Mock private AssessmentRepository assessmentRepository;
  @Mock private AssessmentCloResultRepository assessmentCloResultRepository;
  @Mock private AssessmentAttainmentProcessor assessmentAttainmentProcessor;
  @Mock private EnrollmentRepository enrollmentRepository;
  @Mock private CloRepository cloRepository;
  @Mock private TermRepository termRepository;
  @Mock private AuditService auditService;
  @Mock private CourseCloCalculationEngine courseCloCalculationEngine;
  @Mock private ProgramOutcomeCalculationEngine programOutcomeCalculationEngine;
  @Mock private CalculationPersistenceHelper calculationPersistenceHelper;
  @Mock private CalculationScopeResolver calculationScopeResolver;
  @Mock private CalculationQueryHelper calculationQueryHelper;
  @Mock private CalculationResponseAssembler responseAssembler;

  private ExecutorService executor;
  private CalculationServiceImpl service;

  @BeforeEach
  void setUp() {
    executor = Executors.newSingleThreadExecutor();
    service =
        new CalculationServiceImpl(
            calculationRunRepository,
            syllabusRepository,
            assessmentRepository,
            assessmentCloResultRepository,
            assessmentAttainmentProcessor,
            enrollmentRepository,
            cloRepository,
            termRepository,
            auditService,
            courseCloCalculationEngine,
            programOutcomeCalculationEngine,
            calculationPersistenceHelper,
            calculationScopeResolver,
            calculationQueryHelper,
            responseAssembler,
            executor);
    service.setSyncWaitMs(5000L);

    lenient()
        .when(responseAssembler.toRunResponses(anyList(), anyMap(), anyMap()))
        .thenAnswer(
            inv -> {
              List<CalculationRun> runs = inv.getArgument(0);
              Map<String, Long> sCounts = inv.getArgument(1);
              Map<String, Long> aCounts = inv.getArgument(2);
              return runs.stream()
                  .map(
                      r ->
                          CalculationRunResponse.builder()
                              .id(r.getId())
                              .scope(r.getScope())
                              .lockKey(r.getLockKey())
                              .status(r.getStatus())
                              .errorMessage(r.getErrorMessage())
                              .eligibilitySummary(
                                  r.getEligibilitySummary() != null
                                      ? CalculationRunResponse.EligibilitySummaryDto.builder()
                                          .eligibleGraduatedCount(
                                              r.getEligibilitySummary().getEligibleGraduatedCount())
                                          .excludedActiveCount(
                                              r.getEligibilitySummary().getExcludedActiveCount())
                                          .excludedSuspendedCount(
                                              r.getEligibilitySummary().getExcludedSuspendedCount())
                                          .excludedDroppedOutCount(
                                              r.getEligibilitySummary()
                                                  .getExcludedDroppedOutCount())
                                          .totalExcludedCount(
                                              r.getEligibilitySummary().getExcludedActiveCount()
                                                  + r.getEligibilitySummary()
                                                      .getExcludedSuspendedCount()
                                                  + r.getEligibilitySummary()
                                                      .getExcludedDroppedOutCount())
                                          .build()
                                      : null)
                              .startedAt(r.getStartedAt())
                              .finishedAt(r.getFinishedAt())
                              .studentResultCount(sCounts.getOrDefault(r.getId(), 0L))
                              .aggregateResultCount(aCounts.getOrDefault(r.getId(), 0L))
                              .build())
                  .toList();
            });
  }

  @AfterEach
  void tearDown() {
    executor.shutdownNow();
  }

  private CalculationRunRequest sampleRequest() {
    return CalculationRunRequest.builder()
        .scope(CalculationScope.SECTION)
        .sectionIds(List.of(SEC_ID))
        .programVersionId(PV_ID)
        .build();
  }

  private void stubPreFlight(boolean lockExists) {
    CourseSection section =
        CourseSection.builder().id(SEC_ID).code("SEC-01").syllabusId(SYLLABUS_ID).build();
    when(calculationScopeResolver.resolveSections(any())).thenReturn(List.of(section));
    doNothing().when(calculationScopeResolver).verifyCurrentUserScopeAccess(any(), any(), any());
    when(calculationScopeResolver.resolveProgramVersionId(any())).thenReturn(PV_ID);
    when(calculationScopeResolver.buildLockKey(any(), eq(PV_ID), any())).thenReturn("LOCK-1");
    when(calculationRunRepository.existsByLockKeyAndStatusIn(
            "LOCK-1", CalculationStaleRunRecovery.RUNNING_STATUSES))
        .thenReturn(lockExists);
  }

  private void stubSaveEcho() {
    when(calculationRunRepository.save(any(CalculationRun.class)))
        .thenAnswer(
            inv -> {
              CalculationRun r = inv.getArgument(0);
              if (r.getId() == null) {
                r.setId(RUN_ID);
              }
              return r;
            });
  }

  @Test
  @DisplayName("Fast completion within syncWaitMs returns SUCCESS and records explicit audit")
  void triggerCalculation_FastSuccess_ReturnsSuccessAndAuditsExplicitActor() {
    stubPreFlight(false);
    stubSaveEcho();
    when(syllabusRepository.findAllById(any()))
        .thenReturn(List.of(Syllabus.builder().id(SYLLABUS_ID).build()));
    when(calculationScopeResolver.resolveProgramStudentEligibility(any(), eq(PV_ID)))
        .thenReturn(
            new CalculationScopeResolver.ProgramStudentEligibility(
                Map.of(), List.of(), CalculationRun.EligibilitySummary.builder().build()));

    CalculationRunResponse res = service.triggerCalculation(sampleRequest(), ACTOR_ID);

    assertThat(res.getId()).isEqualTo(RUN_ID);
    assertThat(res.getStatus()).isEqualTo(CalculationStatus.SUCCESS);
    assertThat(res.getFinishedAt()).isNotNull();
    verify(auditService)
        .record(
            eq(AuditAction.RUN_CALCULATION),
            any(AuditEntity.class),
            isNull(),
            any(),
            any(),
            eq(ACTOR_ID),
            isNull());
  }

  @Test
  @DisplayName("Timeout returns PROCESSING immediately and background worker completes SUCCESS")
  void triggerCalculation_Timeout_ReturnsProcessingThenCompletesInBackground() throws Exception {
    service.setSyncWaitMs(40L);
    stubPreFlight(false);
    when(calculationScopeResolver.resolveProgramStudentEligibility(any(), eq(PV_ID)))
        .thenReturn(
            new CalculationScopeResolver.ProgramStudentEligibility(
                Map.of(), List.of(), CalculationRun.EligibilitySummary.builder().build()));

    CountDownLatch workerStarted = new CountDownLatch(1);
    CountDownLatch releaseWorker = new CountDownLatch(1);
    CountDownLatch workerDone = new CountDownLatch(1);

    when(syllabusRepository.findAllById(any()))
        .thenAnswer(
            inv -> {
              workerStarted.countDown();
              if (!releaseWorker.await(5, TimeUnit.SECONDS)) {
                throw new AssertionError("Timed out waiting for test latch");
              }
              return List.of(Syllabus.builder().id(SYLLABUS_ID).build());
            });
    when(calculationRunRepository.save(any(CalculationRun.class)))
        .thenAnswer(
            inv -> {
              CalculationRun r = inv.getArgument(0);
              if (r.getId() == null) {
                r.setId(RUN_ID);
              }
              if (r.getStatus() == CalculationStatus.SUCCESS) {
                workerDone.countDown();
              }
              return r;
            });

    CalculationRunResponse immediate = service.triggerCalculation(sampleRequest(), ACTOR_ID);

    assertThat(immediate.getId()).isEqualTo(RUN_ID);
    assertThat(immediate.getStatus()).isEqualTo(CalculationStatus.PROCESSING);
    assertThat(immediate.getStudentResultCount()).isZero();
    assertThat(immediate.getAggregateResultCount()).isZero();

    assertThat(workerStarted.await(2, TimeUnit.SECONDS)).isTrue();
    releaseWorker.countDown();
    assertThat(workerDone.await(3, TimeUnit.SECONDS)).isTrue();
  }

  @Test
  @DisplayName("Business exception in background marks run FAILED with original Vietnamese message")
  void triggerCalculation_DomainFailure_MarksFailedWithDomainMessage() {
    stubPreFlight(false);
    stubSaveEcho();
    when(enrollmentRepository.findBySectionIdInAndStatus(anyList(), any()))
        .thenThrow(new BusinessRuleViolationException("Thiếu ngưỡng đạt CLO"));

    CalculationRunResponse res = service.triggerCalculation(sampleRequest(), ACTOR_ID);

    assertThat(res.getStatus()).isEqualTo(CalculationStatus.FAILED);
    assertThat(res.getErrorMessage()).isEqualTo("Thiếu ngưỡng đạt CLO");
    assertThat(res.getFinishedAt()).isNotNull();
    verify(auditService, never())
        .record(any(), any(), any(), any(), any(), any(String.class), any());
  }

  @Test
  @DisplayName("Internal runtime exception in background marks run FAILED with sanitized message")
  void triggerCalculation_InternalFailure_MarksFailedWithSanitizedMessage() {
    stubPreFlight(false);
    stubSaveEcho();
    when(enrollmentRepository.findBySectionIdInAndStatus(anyList(), any()))
        .thenThrow(new RuntimeException("secret internal stack detail"));

    CalculationRunResponse res = service.triggerCalculation(sampleRequest(), ACTOR_ID);

    assertThat(res.getStatus()).isEqualTo(CalculationStatus.FAILED);
    assertThat(res.getErrorMessage()).doesNotContain("secret internal stack detail");
    assertThat(res.getErrorMessage()).contains("Lỗi hệ thống");
  }

  @Test
  @DisplayName("Duplicate lockKey throws BusinessRuleViolationException synchronously")
  void triggerCalculation_DuplicateLockKey_ThrowsSynchronously() {
    stubPreFlight(true);

    assertThatThrownBy(() -> service.triggerCalculation(sampleRequest(), ACTOR_ID))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("LOCK-1");
    verify(calculationRunRepository, never()).save(any());
  }

  @Test
  @DisplayName(
      "PROGRAM scope with 0 GRADUATED students marks run FAILED with status breakdown and preserves"
          + " excluded students")
  void triggerCalculation_ProgramScopeNoGraduatedStudents_MarksFailedWithBreakdown() {
    CalculationRunRequest programRequest =
        CalculationRunRequest.builder()
            .scope(CalculationScope.PROGRAM)
            .programVersionId(PV_ID)
            .build();
    stubPreFlight(false);
    stubSaveEcho();
    when(syllabusRepository.findAllById(any()))
        .thenReturn(List.of(Syllabus.builder().id(SYLLABUS_ID).build()));

    CalculationRun.EligibilitySummary summary =
        CalculationRun.EligibilitySummary.builder()
            .eligibleGraduatedCount(0)
            .excludedActiveCount(3)
            .excludedSuspendedCount(1)
            .excludedDroppedOutCount(2)
            .build();
    List<CalculationRun.ExcludedStudent> excluded =
        List.of(
            CalculationRun.ExcludedStudent.builder()
                .studentId("671dcba5f123456789abcd10")
                .programVersionId(PV_ID)
                .statusAtRun(StudentStatus.ACTIVE)
                .build());
    when(calculationScopeResolver.resolveProgramStudentEligibility(any(), eq(PV_ID)))
        .thenReturn(
            new CalculationScopeResolver.ProgramStudentEligibility(Map.of(), excluded, summary));

    CalculationRunResponse res = service.triggerCalculation(programRequest, ACTOR_ID);

    assertThat(res.getStatus()).isEqualTo(CalculationStatus.FAILED);
    assertThat(res.getErrorMessage())
        .contains("GRADUATED")
        .contains("3 đang học (ACTIVE)")
        .contains("1 bảo lưu (SUSPENDED)")
        .contains("2 thôi học (DROPPED_OUT)");
    assertThat(res.getEligibilitySummary()).isNotNull();
    assertThat(res.getEligibilitySummary().getEligibleGraduatedCount()).isZero();
    assertThat(res.getEligibilitySummary().getTotalExcludedCount()).isEqualTo(6);
    verify(calculationPersistenceHelper, never()).bulkInsertInBatches(anyList(), any());
    verify(auditService, never())
        .record(any(), any(), any(), any(), any(), any(String.class), any());
  }

  @Test
  @DisplayName("PROGRAM scope with 0 students in programVersion marks run FAILED with clear reason")
  void triggerCalculation_ProgramScopeNoStudentsAtAll_MarksFailedWithEmptyScopeReason() {
    CalculationRunRequest programRequest =
        CalculationRunRequest.builder()
            .scope(CalculationScope.PROGRAM)
            .programVersionId(PV_ID)
            .build();
    stubPreFlight(false);
    stubSaveEcho();
    when(syllabusRepository.findAllById(any()))
        .thenReturn(List.of(Syllabus.builder().id(SYLLABUS_ID).build()));
    when(calculationScopeResolver.resolveProgramStudentEligibility(any(), eq(PV_ID)))
        .thenReturn(
            new CalculationScopeResolver.ProgramStudentEligibility(
                Map.of(), List.of(), CalculationRun.EligibilitySummary.builder().build()));

    CalculationRunResponse res = service.triggerCalculation(programRequest, ACTOR_ID);

    assertThat(res.getStatus()).isEqualTo(CalculationStatus.FAILED);
    assertThat(res.getErrorMessage()).contains("không tìm thấy sinh viên nào thuộc phiên bản CTĐT");
    verify(calculationPersistenceHelper, never()).bulkInsertInBatches(anyList(), any());
  }
}
