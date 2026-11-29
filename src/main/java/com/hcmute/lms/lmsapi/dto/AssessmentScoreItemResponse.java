package com.hcmute.lms.lmsapi.dto;

import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.Score;
import com.hcmute.lms.lmsapi.document.Student;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** DTO trả về chi tiết điểm theo từng sinh viên, câu hỏi và CLO của một bài đánh giá. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentScoreItemResponse {

  private String id;
  private String sectionId;
  private String assessmentId;
  private String studentId;
  private String studentCode;
  private String studentName;
  private String itemId;
  private String itemCode;
  private Integer bloomLevel;
  private String cloId;
  private String cloCode;
  private Double rawScore;
  private Double maxScore;
  private String importBatchId;
  private Integer sourceRow;
  private Instant updatedAt;

  /** Tạo DTO từ bản ghi điểm kèm thông tin sinh viên, câu hỏi và mã CLO liên quan. */
  public static AssessmentScoreItemResponse from(
      Score score, Student student, AssessmentItem item, String cloCode) {
    return AssessmentScoreItemResponse.builder()
        .id(score.getId())
        .sectionId(score.getSectionId())
        .assessmentId(score.getAssessmentId())
        .studentId(score.getStudentId())
        .studentCode(student != null ? student.getStudentCode() : null)
        .studentName(student != null ? student.getFullName() : null)
        .itemId(score.getItemId())
        .itemCode(item != null ? item.getCode() : null)
        .bloomLevel(item != null ? item.getBloomLevel() : null)
        .cloId(score.getCloId())
        .cloCode(cloCode)
        .rawScore(score.getRawScore())
        .maxScore(score.getMaxScore())
        .importBatchId(score.getImportBatchId())
        .sourceRow(score.getSourceRow())
        .updatedAt(score.getUpdatedAt())
        .build();
  }
}
