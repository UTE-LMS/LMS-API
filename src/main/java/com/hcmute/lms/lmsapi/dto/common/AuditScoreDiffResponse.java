package com.hcmute.lms.lmsapi.dto.common;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Chi tiết một ô điểm thay đổi trong nhật ký ghi đè điểm ({@code SCORE_UPDATE}). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditScoreDiffResponse {

  private String scoreId;
  private String studentId;
  private String studentCode;
  private String studentName;
  private String itemId;
  private String itemCode;
  private String cloId;
  private String cloCode;
  private Double maxScore;
  private Double beforeRawScore;
  private Double afterRawScore;
  private String beforeUpdatedBy;
  private String beforeUpdatedByName;
  private String afterUpdatedBy;
  private String afterUpdatedByName;
}
