package com.hcmute.lms.lmsapi.dto.assessment;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Kết quả kiểm tra mức độ bao phủ CLO theo các chương mà bài đánh giá gắn vào (quy tắc Superset:
 * tập CLO trong câu hỏi phải chứa toàn bộ CLO của các chương đã chọn; nếu thiếu vẫn cho lưu kèm
 * cảnh báo).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChapterCoverageResponse {

  private List<ChapterBrief> chapters;
  private List<String> requiredCloIds;
  private List<String> requiredCloCodes;
  private List<String> coveredCloIds;
  private List<String> coveredCloCodes;
  private List<String> missingCloIds;
  private List<String> missingCloCodes;
  private boolean covered;
  private List<String> warnings;

  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class ChapterBrief {
    private String id;
    private String code;
    private String title;
    private List<String> cloIds;
    private List<String> cloCodes;
  }
}
