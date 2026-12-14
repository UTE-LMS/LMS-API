package com.hcmute.lms.lmsapi.dto.calculation;

import com.hcmute.lms.lmsapi.enums.AssessmentType;
import com.hcmute.lms.lmsapi.enums.ResultInputSourceType;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.enums.ResultStatus;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Phản hồi kết quả đo lường của từng sinh viên (F06). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StudentResultResponse {
  private String id;
  private String runId;
  private ResultLevel level;
  private String subjectId;
  private String subjectCode;
  private String sectionId;
  private String sectionCode;
  private String courseCode;
  private String courseName;
  private String assessmentId;
  private String assessmentName;
  private AssessmentType assessmentType;
  private String studentId;
  private String studentCode;
  private String termId;
  private String termCode;
  private ResultStatus status;
  private Double value;
  private Double passThreshold;
  private Boolean passed;
  private CompletenessDto completeness;
  private List<ResultInputDto> inputs;
  private String programVersionId;
  private String programCode;
  private String programName;
  private String programVersion;
  private String syllabusId;

  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class CompletenessDto {
    private Integer requiredCount;
    private Integer availableCount;
    private Double ratio;
  }

  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class ResultInputDto {
    private ResultInputSourceType sourceType;
    private String refId;
    private Double normalizedValue;
    private Double weight;
  }
}
