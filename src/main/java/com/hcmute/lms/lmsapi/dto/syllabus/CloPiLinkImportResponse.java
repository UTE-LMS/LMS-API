package com.hcmute.lms.lmsapi.dto.syllabus;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Kết quả xem trước hoặc nhập hàng loạt ánh xạ CLO – PI từ tệp CSV/XLSX. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CloPiLinkImportResponse {

  private String syllabusId;
  private String programVersionId;
  private int linkCount;
  private boolean preview;
  private List<String> warnings;
  private List<CloPiLinkResponse> links;
}
