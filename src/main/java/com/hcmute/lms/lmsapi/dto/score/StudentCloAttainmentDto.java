package com.hcmute.lms.lmsapi.dto.score;

import com.hcmute.lms.lmsapi.enums.ResultStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Mức đạt một CLO của từng sinh viên trong một bài kiểm tra, tái sử dụng từ {@code
 * assessment_clo_results} để hiển thị trực tiếp trên bảng điểm.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StudentCloAttainmentDto {

  /** ID bản ghi {@code assessment_clo_results} phục vụ truy vết ngược. */
  private String resultId;

  /** Trạng thái kết quả đo lường: COMPUTED | INSUFFICIENT_DATA | NOT_APPLICABLE. */
  private ResultStatus status;

  /** Giá trị đạt chuẩn hóa thang 0..1; null khi thiếu dữ liệu hoặc không áp dụng. */
  private Double value;

  /** Ngưỡng đạt của CLO tại thời điểm tính; null nếu chưa cấu hình. */
  private Double passThreshold;

  /** Kết luận đạt hay chưa; null khi thiếu dữ liệu hoặc không áp dụng. */
  private Boolean passed;
}
