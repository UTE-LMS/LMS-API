package com.hcmute.lms.lmsapi.dto.calculation;

import com.hcmute.lms.lmsapi.enums.StudentStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Thông tin sinh viên không được đưa vào tính PI/PLO tại thời điểm chạy đo lường. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExcludedStudentResponse {
  private String studentId;
  private String studentCode;
  private String fullName;
  private String cohort;
  private String programVersionId;
  private StudentStatus statusAtRun;
  private String reason;
}
