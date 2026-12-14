package com.hcmute.lms.lmsapi.dto.section;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Yêu cầu tạo năm học mới (tự động sinh 3 học kỳ HK1, HK2, HK3). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AcademicYearCreateRequest {

  @NotBlank(message = "Năm học không được để trống")
  @Pattern(
      regexp = "^\\d{4}-\\d{4}$",
      message = "Năm học phải theo định dạng YYYY-YYYY (ví dụ: 2025-2026)")
  private String academicYear;
}
