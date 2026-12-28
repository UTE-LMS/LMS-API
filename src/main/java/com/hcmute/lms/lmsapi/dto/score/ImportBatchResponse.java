package com.hcmute.lms.lmsapi.dto.score;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.hcmute.lms.lmsapi.enums.ImportBatchStatus;
import com.hcmute.lms.lmsapi.enums.ImportSourceSystem;
import com.hcmute.lms.lmsapi.enums.ReimportPolicy;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Lô nhập điểm trả về cho UI (F05b, v0.7). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ImportBatchResponse {

  private String id;
  private String sectionId;
  private String assessmentId;
  private String fileName;
  private String fileChecksum;
  private String fileRef;
  private ImportSourceSystem sourceSystem;
  private ImportColumnMappingDto columnMapping;
  private ReimportPolicy reimportPolicy;
  private String reason;
  private ImportBatchStatus status;
  private Stats stats;
  private String uploadedBy;

  /** Họ tên người tải lên lô (enrich ở service); null khi người dùng không còn tồn tại. */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  private String uploadedByName;

  private String confirmedBy;

  /**
   * Họ tên người xác nhận lô (enrich ở service); null khi chưa xác nhận hoặc người dùng không còn
   * tồn tại.
   */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  private String confirmedByName;

  private Instant confirmedAt;
  private Instant createdAt;

  /** Null cho tới khi lô được kiểm tra (validate). */
  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class Stats {

    private int totalRows;
    private int validRows;
    private int errorRows;
    private int scoreCount;

    /** Chỉ có sau khi lô được xác nhận (ADR 0027). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer insertedCount;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer overwrittenCount;
  }
}
