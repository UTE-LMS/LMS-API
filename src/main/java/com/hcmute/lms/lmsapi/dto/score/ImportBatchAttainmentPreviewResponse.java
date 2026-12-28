package com.hcmute.lms.lmsapi.dto.score;

import com.hcmute.lms.lmsapi.dto.assessment.AssessmentAttainmentSummaryResponse;
import com.hcmute.lms.lmsapi.enums.ReimportPolicy;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Mức đạt CLO dự kiến của bài nếu xác nhận lô điểm; chưa được lưu (ADR 0028). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ImportBatchAttainmentPreviewResponse {

  private String batchId;
  private String assessmentId;
  private ReimportPolicy reimportPolicy;

  /** Số ô điểm sẽ thêm mới. */
  private int newScoreCount;

  /** Số ô điểm đã có và sẽ bị ghi đè (kể cả khi giá trị không đổi). */
  private int overwrittenScoreCount;

  /** Trong số bị ghi đè, số ô có giá trị khác điểm cũ. */
  private int changedScoreCount;

  /** Tóm tắt đang lưu của bài; null khi bài chưa có kết quả nào. */
  private AssessmentAttainmentSummaryResponse current;

  /** Tóm tắt dự kiến sau khi xác nhận. */
  private AssessmentAttainmentSummaryResponse expected;
}
