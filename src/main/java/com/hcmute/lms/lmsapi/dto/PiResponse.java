package com.hcmute.lms.lmsapi.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PiResponse {

  private String id;
  private String programVersionId;
  private String ploId;

  /**
   * Mã PLO cha (PLO1...); null khi PI chưa gắn PLO hoặc không tra được. Chỉ điền ở response đã
   * enrich.
   */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  private String ploCode;

  private String code;
  private String nameOriginalTerm;
  private String contentOriginal;
  private String contentShort;
  private Integer capabilityLevelRaw;
  private Double targetPassRate;
  private Double weight;
  private Double passThreshold;
  private VerificationResponse verification;
  private String reviewNote;
}
