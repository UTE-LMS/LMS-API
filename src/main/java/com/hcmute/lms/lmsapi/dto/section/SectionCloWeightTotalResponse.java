package com.hcmute.lms.lmsapi.dto.section;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Tổng tỷ lệ đóng góp của một CLO trên toàn bộ bài đánh giá (cấp lớp) do backend cộng sẵn, để màn
 * soạn/duyệt không phải tải danh sách bài của lớp rồi tự cộng ở frontend.
 *
 * <p>{@code weight} nằm trong [0, 1] theo quy ước W_{p,j} của đề cương; {@code status} phân loại
 * theo ngưỡng 1.0 (UNDER/EXACT/OVER) để UI hiển thị nhãn, không tự so sánh lại.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SectionCloWeightTotalResponse {

  private String cloId;

  /** Mã CLO (CLO1...); null khi CLO không còn tồn tại trong đề cương (dữ liệu cũ). */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  private String cloCode;

  /** Trọng số của bài hiện tại cho CLO này (0 khi bài hiện tại không khai báo CLO). */
  private Double ownWeight;

  /** Tổng trọng số toàn lớp (mọi bài SECTION của cùng lớp) cho CLO này. */
  private Double totalWeight;

  /** UNDER (tổng &lt; 1.0), EXACT (tổng ≈ 1.0) hoặc OVER (tổng &gt; 1.0). */
  private String status;
}
