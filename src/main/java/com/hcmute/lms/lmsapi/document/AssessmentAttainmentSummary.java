package com.hcmute.lms.lmsapi.document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

/**
 * Tóm tắt mức độ đạt từng CLO của bài kiểm tra, nhúng trực tiếp trong document {@link Assessment}
 * (ADR 0024).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentAttainmentSummary {

  @Field("calculatedAt")
  private Instant calculatedAt;

  @Field("enrolledCount")
  private int enrolledCount;

  @Builder.Default
  @Field("byClo")
  private List<CloAttainment> byClo = new ArrayList<>();

  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class CloAttainment {
    @Field(name = "cloId", targetType = FieldType.OBJECT_ID)
    private String cloId;

    @Field("passed")
    private int passed;

    @Field("failed")
    private int failed;

    @Field("insufficientData")
    private int insufficientData;

    @Field("mean")
    private Double mean;

    @Field("passRate")
    private Double passRate;

    @Field("passThreshold")
    private Double passThreshold;

    @Field("dataCompleteness")
    private Double dataCompleteness;
  }
}
