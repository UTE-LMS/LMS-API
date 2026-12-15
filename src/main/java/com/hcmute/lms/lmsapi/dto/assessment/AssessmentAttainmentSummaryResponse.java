package com.hcmute.lms.lmsapi.dto.assessment;

import java.time.Instant;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Tóm tắt mức độ đạt từng CLO của bài kiểm tra (ADR 0024). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentAttainmentSummaryResponse {

  private Instant calculatedAt;
  private int enrolledCount;
  private List<CloAttainmentDto> byClo;

  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class CloAttainmentDto {
    private String cloId;
    private String cloCode;
    private int passed;
    private int failed;
    private int insufficientData;
    private Double mean;
    private Double passRate;
    private Double passThreshold;
    private Double dataCompleteness;
  }
}
