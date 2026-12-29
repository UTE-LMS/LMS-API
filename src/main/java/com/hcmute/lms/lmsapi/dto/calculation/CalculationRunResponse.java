package com.hcmute.lms.lmsapi.dto.calculation;

import com.hcmute.lms.lmsapi.enums.CalculationScope;
import com.hcmute.lms.lmsapi.enums.CalculationStatus;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Thông tin phản hồi của một lượt chạy tính toán (F06). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CalculationRunResponse {
  private String id;
  private CalculationScope scope;
  private ScopeRefDto scopeRef;
  private String lockKey;
  private String programVersionId;
  private String programCode;
  private String programName;
  private String programVersion;
  private String termCode;
  @Builder.Default private List<String> sectionCodes = new ArrayList<>();
  private String courseCode;
  private String courseName;
  private List<String> syllabusIds;
  private boolean official;
  private DataSnapshotDto dataSnapshot;
  private EligibilitySummaryDto eligibilitySummary;
  private boolean stale;
  private String staleReason;
  private CalculationStatus status;
  private String errorMessage;
  private String triggeredBy;
  private Instant startedAt;
  private Instant finishedAt;
  private long studentResultCount;
  private long aggregateResultCount;

  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class ScopeRefDto {
    @Builder.Default private List<String> sectionIds = new ArrayList<>();
    @Builder.Default private List<String> courseIds = new ArrayList<>();
    @Builder.Default private List<String> cohorts = new ArrayList<>();
    private String termId;
  }

  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class DataSnapshotDto {
    private String scoreChecksum;
    private Integer totalScores;
    private Instant lastScoreUpdatedAt;
  }

  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class EligibilitySummaryDto {
    private int eligibleGraduatedCount;
    private int excludedActiveCount;
    private int excludedSuspendedCount;
    private int excludedDroppedOutCount;
    private int totalExcludedCount;
  }
}
