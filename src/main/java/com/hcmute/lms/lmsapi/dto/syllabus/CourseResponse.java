package com.hcmute.lms.lmsapi.dto.syllabus;

import java.util.List;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CourseResponse {

  private String id;
  private String facultyId;
  private String code;
  private String name;
  private Integer credits;
  private boolean isActive;
  private List<String> assignedLecturerIds;
  private Map<String, Object> extra;
}
