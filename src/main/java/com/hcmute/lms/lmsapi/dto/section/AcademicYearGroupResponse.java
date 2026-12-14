package com.hcmute.lms.lmsapi.dto.section;

import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Phản hồi phân cấp một năm học cùng danh sách các học kỳ trực thuộc. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AcademicYearGroupResponse {

  private String academicYear;

  @Builder.Default private List<TermResponse> terms = new ArrayList<>();
}
