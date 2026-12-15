package com.hcmute.lms.lmsapi.dto.section;

import com.hcmute.lms.lmsapi.enums.TermStatus;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TermStatusUpdateRequest {

  @NotNull(message = "Trạng thái học kỳ không được để trống")
  private TermStatus status;

  /** Lý do tùy chọn ghi audit log khi đổi trạng thái học kỳ (OPEN ↔ CLOSED). */
  private String reason;
}
