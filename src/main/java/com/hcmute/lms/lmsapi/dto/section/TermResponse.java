package com.hcmute.lms.lmsapi.dto.section;

import com.hcmute.lms.lmsapi.enums.TermStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TermResponse {

  private String id;
  private String code;
  private String academicYear;
  private Integer semester;
  private Integer sortOrder;
  private TermStatus status;
}
