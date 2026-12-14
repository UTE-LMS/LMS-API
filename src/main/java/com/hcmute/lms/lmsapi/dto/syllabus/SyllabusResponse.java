package com.hcmute.lms.lmsapi.dto.syllabus;

import com.hcmute.lms.lmsapi.enums.SyllabusStatus;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SyllabusResponse {

  private String id;
  private String courseId;
  private String courseCode;
  private String courseName;
  private String version;
  private String effectiveFromTermId;
  private String effectiveFromTermCode;
  private String effectiveToTermId;
  private String effectiveToTermCode;
  private SyllabusStatus status;
  private Map<String, Object> extra;
}
