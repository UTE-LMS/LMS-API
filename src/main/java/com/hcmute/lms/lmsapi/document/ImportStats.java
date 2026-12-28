package com.hcmute.lms.lmsapi.document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Thống kê lô nhập (import_batches.stats). {@code scoreCount} là số bản ghi scores sẽ/đã ghi. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ImportStats {

  private int totalRows;
  private int validRows;
  private int errorRows;
  private int scoreCount;

  /** Số điểm lô thêm mới; chỉ có sau khi xác nhận (null với lô xác nhận trước ADR 0027). */
  private Integer insertedCount;

  /**
   * Số điểm lô ghi đè, mỗi điểm đều đã lưu giá trị cũ ở {@code scores.previousVersions}; null với
   * lô xác nhận trước ADR 0027 (không biết đủ giá trị cũ nên không gỡ được lô ghi đè đó).
   */
  private Integer overwrittenCount;
}
