package com.hcmute.lms.lmsapi.document;

import com.hcmute.lms.lmsapi.enums.ResultStatus;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

/**
 * Kết quả đạt từng CLO của một sinh viên trong một bài kiểm tra (collection assessment_clo_results,
 * ADR 0024). Tự động tính lại khi xác nhận import điểm để hiển thị ngay trong bài kiểm tra và tái
 * sử dụng khi chạy đo lường CLO -> PI -> PLO.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "assessment_clo_results")
@CompoundIndexes({
  @CompoundIndex(
      name = "uniq_assessment_clo_result",
      def = "{'sectionId': 1, 'assessmentId': 1, 'cloId': 1, 'studentId': 1}",
      unique = true),
  @CompoundIndex(name = "acr_section_assessment_idx", def = "{'sectionId': 1, 'assessmentId': 1}")
})
public class AssessmentCloResult {

  @Id private String id;

  @Field(name = "sectionId", targetType = FieldType.OBJECT_ID)
  private String sectionId;

  @Field(name = "assessmentId", targetType = FieldType.OBJECT_ID)
  private String assessmentId;

  @Field(name = "cloId", targetType = FieldType.OBJECT_ID)
  private String cloId;

  @Field(name = "studentId", targetType = FieldType.OBJECT_ID)
  private String studentId;

  @Field("status")
  private ResultStatus status;

  @Field("value")
  private Double value;

  @Field("passThreshold")
  private Double passThreshold;

  @Field("passed")
  private Boolean passed;

  @Builder.Default
  @Field("inputs")
  private List<ScoreInput> inputs = new ArrayList<>();

  /** Tham chiếu tới từng bản ghi điểm câu hỏi (scores._id) để truy vết ngược. */
  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class ScoreInput {
    @Field(name = "refId", targetType = FieldType.OBJECT_ID)
    private String refId;

    @Field("normalizedValue")
    private Double normalizedValue;

    @Field("weight")
    private Double weight;
  }
}
