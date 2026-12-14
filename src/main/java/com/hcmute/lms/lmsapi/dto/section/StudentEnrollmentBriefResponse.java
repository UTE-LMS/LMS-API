package com.hcmute.lms.lmsapi.dto.section;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Sinh viên đã khử trùng xuất hiện trong các lớp được hỏi (batch enrollments theo nhiều sectionId).
 * Một sinh viên học đồng thời ở nhiều lớp chỉ có một mục duy nhất; {@code sectionIds} liệt kê mọi
 * lớp (trong danh sách hỏi) mà sinh viên đang ghi danh với trạng thái đã lọc.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StudentEnrollmentBriefResponse {

  private String studentId;
  private String studentCode;
  private String studentName;
  private List<String> sectionIds;
}
