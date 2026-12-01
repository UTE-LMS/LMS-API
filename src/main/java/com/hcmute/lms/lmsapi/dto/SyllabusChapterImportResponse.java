package com.hcmute.lms.lmsapi.dto;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Kết quả import danh sách chương của đề cương từ tệp CSV/XLSX. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SyllabusChapterImportResponse {

  private String syllabusId;
  private int totalRows;
  private int importedCount;
  private int updatedCount;
  private List<String> warnings;
  private List<SyllabusChapterResponse> chapters;
}
