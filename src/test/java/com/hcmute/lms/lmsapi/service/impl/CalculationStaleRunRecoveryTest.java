package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.enums.CalculationStatus;
import com.hcmute.lms.lmsapi.repository.CalculationRunRepository;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("CalculationStaleRunRecovery Unit Tests (F06)")
class CalculationStaleRunRecoveryTest {

  @Mock private CalculationRunRepository calculationRunRepository;

  private CalculationStaleRunRecovery recovery;

  @BeforeEach
  void setUp() {
    recovery = new CalculationStaleRunRecovery(calculationRunRepository);
    recovery.setStaleProcessingMinutes(30L);
  }

  @Test
  @DisplayName("Startup recovery marks orphaned PENDING/PROCESSING runs as FAILED")
  void recoverOrphanedRunsOnStartup_MarksFailed() {
    CalculationRun r1 =
        CalculationRun.builder().id("r1").status(CalculationStatus.PROCESSING).build();
    CalculationRun r2 = CalculationRun.builder().id("r2").status(CalculationStatus.PENDING).build();
    when(calculationRunRepository.findByStatusIn(CalculationStaleRunRecovery.RUNNING_STATUSES))
        .thenReturn(List.of(r1, r2));

    int count = recovery.recoverOrphanedRunsOnStartup();

    assertThat(count).isEqualTo(2);
    assertThat(r1.getStatus()).isEqualTo(CalculationStatus.FAILED);
    assertThat(r2.getStatus()).isEqualTo(CalculationStatus.FAILED);
    assertThat(r1.getErrorMessage()).isEqualTo(CalculationStaleRunRecovery.STARTUP_RECOVERY_ERROR);
    assertThat(r1.getFinishedAt()).isNotNull();
    verify(calculationRunRepository).saveAll(List.of(r1, r2));
  }

  @Test
  @DisplayName("Startup recovery returns 0 and skips saveAll when no orphaned runs exist")
  void recoverOrphanedRunsOnStartup_Empty() {
    when(calculationRunRepository.findByStatusIn(CalculationStaleRunRecovery.RUNNING_STATUSES))
        .thenReturn(List.of());

    assertThat(recovery.recoverOrphanedRunsOnStartup()).isZero();
    verify(calculationRunRepository, never()).saveAll(any());
  }

  @Test
  @DisplayName("Scheduled stale check marks runs older than threshold as FAILED")
  void recoverStaleProcessingRuns_MarksTimedOutRunsFailed() {
    CalculationRun stale =
        CalculationRun.builder()
            .id("stale-1")
            .status(CalculationStatus.PROCESSING)
            .startedAt(Instant.now().minusSeconds(3600))
            .build();
    when(calculationRunRepository.findByStatusInAndStartedAtBefore(
            eq(CalculationStaleRunRecovery.RUNNING_STATUSES), any(Instant.class)))
        .thenReturn(List.of(stale));

    int count = recovery.recoverStaleProcessingRuns();

    assertThat(count).isEqualTo(1);
    assertThat(stale.getStatus()).isEqualTo(CalculationStatus.FAILED);
    assertThat(stale.getErrorMessage()).contains("30 phút");
    assertThat(stale.getFinishedAt()).isNotNull();
    verify(calculationRunRepository).saveAll(List.of(stale));
  }
}
