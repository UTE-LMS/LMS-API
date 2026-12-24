package com.hcmute.lms.lmsapi.dto.program;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PiResponse {

  private String id;
  private String programVersionId;
  private String ploId;

  /**
   * Mã PLO cha (PLO1...); null khi PI chưa gắn PLO hoặc không tra được. Chỉ điền ở response đã
   * enrich.
   */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  private String ploCode;

  /** Danh sách ID học phần gắn với PI (từ {@code pis.courseIds}). */
  private List<String> courseIds;

  /**
   * Thông tin tóm tắt các học phần gắn với PI (id, code, name). Chỉ điền ở các endpoint đọc danh
   * sách/chi tiết PI có enrich từ collection {@code courses}.
   */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  private List<CourseSummary> courses;

  private String code;
  private String nameOriginalTerm;
  private String contentOriginal;
  private String contentShort;
  private Integer capabilityLevelRaw;
  private Double weight;
  private Double passThreshold;
  private String reviewNote;

  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class CourseSummary {

    private String id;
    private String code;
    private String name;
  }
}
