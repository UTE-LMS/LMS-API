package com.hcmute.lms.lmsapi.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Yêu cầu tạo hoặc cập nhật một chương của đề cương kèm danh sách CLO được gán. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SyllabusChapterRequest {

  @NotBlank(message = "Mã chương không được để trống")
  @Pattern(
      regexp = "^[A-Za-z0-9._-]{1,40}$",
      message = "Mã chương chỉ gồm chữ cái, số, dấu chấm, gạch ngang, gạch dưới (1-40 ký tự)")
  private String code;

  @NotBlank(message = "Tên chương không được để trống")
  @Size(max = 255, message = "Tên chương tối đa 255 ký tự")
  private String title;

  @Size(max = 1000, message = "Mô tả chương tối đa 1000 ký tự")
  private String description;

  @Min(value = 1, message = "Thứ tự chương phải lớn hơn hoặc bằng 1")
  private Integer orderIndex;

  private List<
          @Pattern(regexp = "^[0-9a-fA-F]{24}$", message = "ID CLO phải là ObjectId 24 ký tự hex")
          String>
      cloIds;
}
