package com.hcmute.lms.lmsapi.dto.section;

import com.hcmute.lms.lmsapi.enums.EnrollmentStatus;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EnrollmentResponse {

  private String id;
  private String sectionId;
  private String studentId;
  private String studentCode;
  private String studentName;
  private String cohort;
  private EnrollmentStatus status;
  private Instant enrolledAt;
}
