package com.hcmute.lms.lmsapi.dto.assessment;

import com.hcmute.lms.lmsapi.enums.AssessmentPhase;
import com.hcmute.lms.lmsapi.enums.AssessmentScope;
import com.hcmute.lms.lmsapi.enums.AssessmentType;
import java.time.Instant;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Kết quả kiểm tra trước (preview) khi import ma trận bài đánh giá từ tệp CSV / XLSX. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentImportPreviewResponse {

  private String syllabusId;
  private String sectionId;
  private AssessmentScope scope;
  private String code;
  private String name;
  private AssessmentType type;
  private AssessmentPhase phase;
  private Instant scheduledAt;
  private List<String> chapterIds;
  private List<AssessmentItemDto> items;
  private List<AssessmentCloWeightDto> cloWeights;
  private CoverageResponse coverageSummary;
  private ChapterCoverageResponse chapterCoverage;
  private List<String> warnings;
}
