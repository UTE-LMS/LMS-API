package com.hcmute.lms.lmsapi.dto.assessment;

import com.hcmute.lms.lmsapi.enums.ResultStatus;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Kết quả đạt CLO của một sinh viên trong một bài kiểm tra (ADR 0024). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentCloResultResponse {

  private String id;
  private String studentId;
  private String studentCode;
  private String studentName;
  private String cloId;
  private String cloCode;
  private ResultStatus status;
  private Double value;
  private Double passThreshold;
  private Boolean passed;
  private List<InputDto> inputs;

  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class InputDto {
    private String refId;
    private Double normalizedValue;
    private Double weight;
  }
}
