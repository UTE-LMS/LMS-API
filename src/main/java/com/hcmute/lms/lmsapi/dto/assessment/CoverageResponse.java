package com.hcmute.lms.lmsapi.dto.assessment;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.hcmute.lms.lmsapi.dto.section.SectionCloWeightTotalResponse;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Độ phủ của bài đánh giá theo CLO và mức Bloom (NEW-01/AC-6). {@code percentage} là phần trăm
 * 0-100 so với tổng điểm {@code totalItemsSum}. Phần tử không khai báo mức Bloom không nằm trong
 * {@code byBloom}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CoverageResponse {

  private Double totalItemsSum;
  private List<ByClo> byClo;
  private List<ByBloom> byBloom;

  @JsonInclude(JsonInclude.Include.NON_NULL)
  private ChapterCoverageResponse chapterCoverage;

  /**
   * Tổng trọng số CLO toàn lớp do backend cộng sẵn (chỉ có ở endpoint /coverage khi bài là bản
   * lớp); null ở các đường đọc khác để không phá hợp đồng cũ.
   */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  private List<SectionCloWeightTotalResponse> sectionCloWeightTotals;

  /**
   * Trọng số gợi ý cho từng CLO của bài (ADR 0028); chỉ có ở endpoint /coverage khi bài là bản lớp
   * còn DRAFT. Chỉ để gợi ý: giảng viên phải tự áp dụng rồi lưu.
   */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  private List<CloWeightSuggestionResponse> cloWeightSuggestions;

  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class ByClo {
    private String cloId;

    /** Mã CLO (CLO1...) để màn hình duyệt dễ đọc; chỉ có ở endpoint /coverage. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String cloCode;

    private Double points;
    private Double percentage;
  }

  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class ByBloom {
    private Integer bloomLevel;
    private Integer questionCount;
    private Double points;
    private Double percentage;
  }
}
