package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.enums.CalculationStatus;
import com.hcmute.lms.lmsapi.repository.CalculationRunRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Thu hồi các lượt tính toán bị kẹt ở trạng thái {@code PENDING} / {@code PROCESSING} khi ứng dụng
 * khởi động lại hoặc khi lượt tính chạy vượt quá ngưỡng thời gian cho phép, giải phóng {@code
 * lockKey}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CalculationStaleRunRecovery {

  static final List<CalculationStatus> RUNNING_STATUSES =
      List.of(CalculationStatus.PENDING, CalculationStatus.PROCESSING);

  static final String STARTUP_RECOVERY_ERROR =
      "Hệ thống khởi động lại trong lúc đang tính toán đo lường; vui lòng chạy lại.";

  private final CalculationRunRepository calculationRunRepository;

  @Value("${app.calculation.stale-processing-minutes:30}")
  private long staleProcessingMinutes = 30L;

  void setStaleProcessingMinutes(long staleProcessingMinutes) {
    this.staleProcessingMinutes = staleProcessingMinutes;
  }

  @EventListener(ApplicationReadyEvent.class)
  void onApplicationReady() {
    recoverOrphanedRunsOnStartup();
  }

  public int recoverOrphanedRunsOnStartup() {
    List<CalculationRun> orphaned = calculationRunRepository.findByStatusIn(RUNNING_STATUSES);
    return markRunsFailed(orphaned, STARTUP_RECOVERY_ERROR, Instant.now());
  }

  @Scheduled(fixedDelayString = "${app.calculation.stale-check-interval-ms:300000}")
  public int recoverStaleProcessingRuns() {
    long thresholdMinutes = Math.max(1L, staleProcessingMinutes);
    Instant now = Instant.now();
    Instant cutoff = now.minus(Duration.ofMinutes(thresholdMinutes));
    List<CalculationRun> stale =
        calculationRunRepository.findByStatusInAndStartedAtBefore(RUNNING_STATUSES, cutoff);
    String message =
        "Lượt tính toán vượt quá thời gian xử lý cho phép ("
            + thresholdMinutes
            + " phút); vui lòng chạy lại.";
    return markRunsFailed(stale, message, now);
  }

  private int markRunsFailed(List<CalculationRun> runs, String errorMessage, Instant finishedAt) {
    if (runs == null || runs.isEmpty()) {
      return 0;
    }
    for (CalculationRun run : runs) {
      run.setStatus(CalculationStatus.FAILED);
      run.setErrorMessage(errorMessage);
      run.setFinishedAt(finishedAt);
    }
    calculationRunRepository.saveAll(runs);
    log.warn("Recovered {} stuck calculation run(s) -> FAILED: {}", runs.size(), errorMessage);
    return runs.size();
  }
}
