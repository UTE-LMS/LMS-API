package com.hcmute.lms.lmsapi.dto.calculation;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Tóm tắt dashboard trong một lần gọi: số lớp trong phạm vi của người gọi, số lượt tính theo trạng
 * thái, lượt tính SUCCESS mới nhất trong phạm vi và kết quả tổng hợp theo từng cấp độ của lượt đó.
 *
 * <p>Khi chưa có lượt SUCCESS nào trong phạm vi thì {@code latestSuccessfulRun} là null và các danh
 * sách aggregates rỗng (không phải lỗi).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardSummaryResponse {

  private long sectionCount;
  private long totalRuns;
  private long successfulRuns;
  private long failedRuns;
  private long runningRuns;

  @JsonInclude(JsonInclude.Include.NON_NULL)
  private CalculationRunResponse latestSuccessfulRun;

  private List<AggregateResultResponse> aggregatesByAssessmentClo;
  private List<AggregateResultResponse> aggregatesByClo;
  private List<AggregateResultResponse> aggregatesByPi;
  private List<AggregateResultResponse> aggregatesByPlo;
}
