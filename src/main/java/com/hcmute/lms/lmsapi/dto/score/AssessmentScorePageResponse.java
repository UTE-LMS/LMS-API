package com.hcmute.lms.lmsapi.dto.score;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * Trang điểm theo sinh viên kèm metadata để dựng bảng điểm không cần gọi thêm section: mã lớp và
 * danh sách cột (mỗi cặp câu hỏi × CLO) do backend suy từ ma trận đã khóa của bài. Phân trang vẫn
 * theo sinh viên như {@link PageResponse} cũ.
 */
@Data
@EqualsAndHashCode(callSuper = true)
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentScorePageResponse extends PageResponse<AssessmentScoreItemResponse> {

  /** Mã lớp học phần của bài (ví dụ TEST101-01); null khi không tra được lớp. */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  private String sectionCode;

  /** Các cột điểm của bài (câu hỏi × CLO) theo thứ tự hiển thị; rỗng khi bài chưa có ma trận. */
  private List<ItemColumn> itemColumns;

  public static AssessmentScorePageResponse of(
      PageResponse<AssessmentScoreItemResponse> page,
      String sectionCode,
      List<ItemColumn> itemColumns) {
    return AssessmentScorePageResponse.builder()
        .content(page.getContent())
        .page(page.getPage())
        .size(page.getSize())
        .totalElements(page.getTotalElements())
        .totalPages(page.getTotalPages())
        .last(page.isLast())
        .sectionCode(sectionCode)
        .itemColumns(itemColumns != null ? itemColumns : List.of())
        .build();
  }

  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class ItemColumn {
    private String itemId;
    private String itemCode;
    private String cloId;

    /** Mã CLO (CLO1...); null khi CLO không còn tồn tại trong đề cương. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String cloCode;

    /** Điểm tối đa của cặp (câu hỏi, CLO) trong ma trận đã khóa. */
    private Double maxScore;
  }
}
