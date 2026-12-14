package com.hcmute.lms.lmsapi.dto.assessment;

import com.hcmute.lms.lmsapi.enums.AssessmentPhase;
import com.hcmute.lms.lmsapi.enums.AssessmentType;
import java.time.Instant;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Thông tin định danh bài đánh giá đi kèm khi import ma trận từ tệp CSV / XLSX. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentImportMetadata {
  private String code;
  private String name;
  private AssessmentType type;
  private AssessmentPhase phase;
  private Instant scheduledAt;
  private List<String> chapterIds;
}
