package com.hcmute.lms.lmsapi.dto.calculation;

import com.hcmute.lms.lmsapi.enums.ResultStatus;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Truy vết ngược từ kết quả đạt CLO của bài kiểm tra về từng bản ghi điểm câu hỏi (ADR 0024). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentCloResultTraceResponse {

  private String id;
  private String assessmentId;
  private String assessmentCode;
  private String cloId;
  private String cloCode;
  private String studentId;
  private String studentCode;
  private ResultStatus status;
  private Double value;
  private Double passThreshold;
  private Boolean passed;
  private List<ScoreTraceItem> inputs;

  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class ScoreTraceItem {
    private String refId;
    private String label;
    private Double normalizedValue;
    private Double weight;
  }
}
