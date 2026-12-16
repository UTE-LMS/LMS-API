package com.hcmute.lms.lmsapi.dto.assessment;

import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Phản hồi trang mức độ đạt chuẩn đầu ra của một bài kiểm tra (ADR 0024). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentAttainmentPageResponse {

  private String assessmentId;
  private String assessmentCode;
  private String assessmentName;
  private String sectionId;
  private AssessmentAttainmentSummaryResponse attainmentSummary;
  private PageResponse<AssessmentCloResultResponse> studentResults;
}
