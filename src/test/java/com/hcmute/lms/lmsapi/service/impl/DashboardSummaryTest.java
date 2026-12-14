package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.AggregateResult;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.calculation.DashboardSummaryResponse;
import com.hcmute.lms.lmsapi.enums.CalculationScope;
import com.hcmute.lms.lmsapi.enums.CalculationStatus;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.repository.AggregateResultRepository;
import com.hcmute.lms.lmsapi.repository.CalculationRunRepository;
import com.hcmute.lms.lmsapi.repository.CourseRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.ProgramRepository;
import com.hcmute.lms.lmsapi.repository.ProgramVersionRepository;
import com.hcmute.lms.lmsapi.repository.StudentResultRepository;
import com.hcmute.lms.lmsapi.service.ScopeAuthorizationService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;

@ExtendWith(MockitoExtension.class)
@DisplayName("Dashboard summary (#7): đếm theo phạm vi + latest SUCCESS + aggregates theo level")
class DashboardSummaryTest {

  private static final String RUN_OLD = "671dcba5f123456789abc601";
  private static final String RUN_NEW = "671dcba5f123456789abc602";
  private static final String RUN_FAILED = "671dcba5f123456789abc603";

  @Mock private CalculationRunRepository runRepository;
  @Mock private StudentResultRepository studentResultRepository;
  @Mock private AggregateResultRepository aggregateResultRepository;
  @Mock private CourseSectionRepository sectionRepository;
  @Mock private CourseRepository courseRepository;
  @Mock private ProgramVersionRepository programVersionRepository;
  @Mock private ProgramRepository programRepository;
  @Mock private ScopeAuthorizationService scopeAuthorizationService;
  @Mock private MongoTemplate mongoTemplate;
  @Mock private CalculationResponseAssembler responseAssembler;

  private CalculationQueryHelper helper;

  @BeforeEach
  void setUp() {
    helper =
        new CalculationQueryHelper(
            runRepository,
            studentResultRepository,
            aggregateResultRepository,
            sectionRepository,
            courseRepository,
            programVersionRepository,
            programRepository,
            scopeAuthorizationService,
            mongoTemplate,
            responseAssembler);
  }

  private CalculationRun run(String id, CalculationStatus status, Instant startedAt) {
    return CalculationRun.builder()
        .id(id)
        .scope(CalculationScope.PROGRAM)
        .status(status)
        .startedAt(startedAt)
        .build();
  }

  private AggregateResult aggregate(String id, String runId, ResultLevel level) {
    return AggregateResult.builder().id(id).runId(runId).level(level).build();
  }

  @Test
  @DisplayName(
      "ADMIN: sectionCount toàn hệ thống, đếm trạng thái, chọn SUCCESS mới nhất, aggregates tách theo level")
  void adminSummary_picksLatestSuccessAndSplitsByLevel() {
    UserPrincipal admin =
        UserPrincipal.builder().id("671dcba5f123456789abc900").roles(List.of(Role.ADMIN)).build();
    when(sectionRepository.count()).thenReturn(7L);
    when(runRepository.findAllByOrderByStartedAtDesc())
        .thenReturn(
            List.of(
                run(RUN_OLD, CalculationStatus.SUCCESS, Instant.parse("2026-01-01T00:00:00Z")),
                run(RUN_FAILED, CalculationStatus.FAILED, Instant.parse("2026-02-01T00:00:00Z")),
                run(RUN_NEW, CalculationStatus.SUCCESS, Instant.parse("2026-03-01T00:00:00Z"))));
    when(studentResultRepository.countByRunId(RUN_NEW)).thenReturn(10L);
    when(aggregateResultRepository.countByRunId(RUN_NEW)).thenReturn(4L);
    when(aggregateResultRepository.findByRunId(RUN_NEW))
        .thenReturn(
            List.of(
                aggregate("a1", RUN_NEW, ResultLevel.CLO),
                aggregate("a2", RUN_NEW, ResultLevel.PI),
                aggregate("a3", RUN_NEW, ResultLevel.PLO),
                aggregate("a4", RUN_NEW, ResultLevel.ASSESSMENT_CLO)));
    when(responseAssembler.toRunResponses(any(), any(), any()))
        .thenReturn(
            List.of(
                com.hcmute.lms.lmsapi.dto.calculation.CalculationRunResponse.builder()
                    .id(RUN_NEW)
                    .status(CalculationStatus.SUCCESS)
                    .build()));
    when(responseAssembler.toAggregateResponses(any()))
        .thenAnswer(
            inv -> {
              List<AggregateResult> in = inv.getArgument(0);
              return in.stream()
                  .map(
                      r ->
                          com.hcmute.lms.lmsapi.dto.calculation.AggregateResultResponse.builder()
                              .id(r.getId())
                              .level(r.getLevel())
                              .build())
                  .toList();
            });

    DashboardSummaryResponse summary;
    try (MockedStatic<CalculationServiceImpl> ms =
        mockStatic(CalculationServiceImpl.class, org.mockito.Mockito.CALLS_REAL_METHODS)) {
      ms.when(CalculationServiceImpl::getCurrentUserPrincipal).thenReturn(admin);
      summary = helper.getDashboardSummary();
    }

    assertThat(summary.getSectionCount()).isEqualTo(7L);
    assertThat(summary.getTotalRuns()).isEqualTo(3L);
    assertThat(summary.getSuccessfulRuns()).isEqualTo(2L);
    assertThat(summary.getFailedRuns()).isEqualTo(1L);
    assertThat(summary.getLatestSuccessfulRun()).isNotNull();
    assertThat(summary.getLatestSuccessfulRun().getId()).isEqualTo(RUN_NEW);
    assertThat(summary.getAggregatesByClo()).hasSize(1);
    assertThat(summary.getAggregatesByPi()).hasSize(1);
    assertThat(summary.getAggregatesByPlo()).hasSize(1);
    assertThat(summary.getAggregatesByAssessmentClo()).hasSize(1);
  }

  @Test
  @DisplayName(
      "Chưa có SUCCESS nào trong phạm vi -> latestSuccessfulRun null, aggregates rỗng (không lỗi)")
  void noSuccessRun_returnsNullLatestAndEmptyAggregates() {
    UserPrincipal admin =
        UserPrincipal.builder().id("671dcba5f123456789abc900").roles(List.of(Role.ADMIN)).build();
    when(sectionRepository.count()).thenReturn(1L);
    when(runRepository.findAllByOrderByStartedAtDesc())
        .thenReturn(
            List.of(
                run(RUN_FAILED, CalculationStatus.FAILED, Instant.parse("2026-01-01T00:00:00Z"))));

    DashboardSummaryResponse summary;
    try (MockedStatic<CalculationServiceImpl> ms =
        mockStatic(CalculationServiceImpl.class, org.mockito.Mockito.CALLS_REAL_METHODS)) {
      ms.when(CalculationServiceImpl::getCurrentUserPrincipal).thenReturn(admin);
      summary = helper.getDashboardSummary();
    }

    assertThat(summary.getLatestSuccessfulRun()).isNull();
    assertThat(summary.getAggregatesByClo()).isEmpty();
    assertThat(summary.getSuccessfulRuns()).isZero();
  }

  @Test
  @DisplayName("LECTURER-only: chỉ đếm lớp mình phụ trách, không có lớp nào thì summary rỗng")
  void lecturerWithoutSections_returnsEmptySummary() {
    UserPrincipal lecturer =
        UserPrincipal.builder()
            .id("671dcba5f123456789abc901")
            .roles(List.of(Role.LECTURER))
            .build();
    when(sectionRepository.findByLecturerIdsContaining(lecturer.getId())).thenReturn(List.of());

    DashboardSummaryResponse summary;
    try (MockedStatic<CalculationServiceImpl> ms =
        mockStatic(CalculationServiceImpl.class, org.mockito.Mockito.CALLS_REAL_METHODS)) {
      ms.when(CalculationServiceImpl::getCurrentUserPrincipal).thenReturn(lecturer);
      summary = helper.getDashboardSummary();
    }

    assertThat(summary.getSectionCount()).isZero();
    assertThat(summary.getTotalRuns()).isZero();
    assertThat(summary.getLatestSuccessfulRun()).isNull();
  }

  @Test
  @DisplayName("LECTURER-only có lớp: sectionCount = số lớp mình dạy")
  void lecturerWithSections_countsOwnSections() {
    UserPrincipal lecturer =
        UserPrincipal.builder()
            .id("671dcba5f123456789abc901")
            .roles(List.of(Role.LECTURER))
            .build();
    when(sectionRepository.findByLecturerIdsContaining(lecturer.getId()))
        .thenReturn(
            List.of(
                CourseSection.builder().id("s1").code("SEC-01").build(),
                CourseSection.builder().id("s2").code("SEC-02").build()));
    when(mongoTemplate.find(any(org.springframework.data.mongodb.core.query.Query.class), any()))
        .thenReturn(List.of());

    DashboardSummaryResponse summary;
    try (MockedStatic<CalculationServiceImpl> ms =
        mockStatic(CalculationServiceImpl.class, org.mockito.Mockito.CALLS_REAL_METHODS)) {
      ms.when(CalculationServiceImpl::getCurrentUserPrincipal).thenReturn(lecturer);
      summary = helper.getDashboardSummary();
    }

    assertThat(summary.getSectionCount()).isEqualTo(2L);
    assertThat(summary.getTotalRuns()).isZero();
  }
}
