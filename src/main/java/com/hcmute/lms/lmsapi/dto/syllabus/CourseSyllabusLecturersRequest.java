package com.hcmute.lms.lmsapi.dto.syllabus;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Yêu cầu chỉ định danh sách giảng viên biên soạn đề cương cho một học phần. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CourseSyllabusLecturersRequest {

  @NotNull(message = "Danh sách lecturerIds không được null")
  private List<
          @NotBlank(message = "ID giảng viên không được để trống")
          @Pattern(
              regexp = "^[0-9a-fA-F]{24}$",
              message = "ID giảng viên phải là ObjectId 24 ký tự hex")
          String>
      lecturerIds;
}
