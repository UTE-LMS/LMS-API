package com.hcmute.lms.lmsapi.dto.section;

import com.hcmute.lms.lmsapi.dto.assessment.AssessmentResponse;
import com.hcmute.lms.lmsapi.dto.syllabus.CloResponse;
import com.hcmute.lms.lmsapi.dto.syllabus.CourseResponse;
import com.hcmute.lms.lmsapi.dto.syllabus.SyllabusChapterResponse;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Không gian làm việc danh sách bài đánh giá của một lớp đã ghép sẵn trong một lần gọi: thông tin
 * lớp, bài của lớp, khung theo đề cương (chỉ khi người gọi có quyền READ trên đề cương, nếu không
 * danh sách rỗng), chương và CLO của đề cương cùng metadata học phần. Giúp màn danh sách bài không
 * phải gọi tuần tự section → syllabusId rồi mới bắn 4-5 request song song.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SectionAssessmentsWorkspaceResponse {

  private SectionResponse section;
  private List<AssessmentResponse> assessments;
  private List<AssessmentResponse> templates;
  private List<SyllabusChapterResponse> chapters;
  private List<CloResponse> clos;
  private CourseResponse course;
}
