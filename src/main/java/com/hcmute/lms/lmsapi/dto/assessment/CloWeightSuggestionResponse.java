package com.hcmute.lms.lmsapi.dto.assessment;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Gợi ý trọng số W_{p,j} của bài hiện tại cho một CLO, theo dữ liệu đã lưu của lớp (ADR 0028). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CloWeightSuggestionResponse {

  private String cloId;

  /** Mã CLO; null khi CLO không còn tồn tại trong đề cương (dữ liệu cũ). */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  private String cloCode;

  /** Tổng trọng số của các bài khác trong lớp cho CLO này. */
  private Double otherWeight;

  /** Phần còn lại để đủ 100%; null khi các bài khác đã dùng hết. */
  private Double suggestedWeight;
}
