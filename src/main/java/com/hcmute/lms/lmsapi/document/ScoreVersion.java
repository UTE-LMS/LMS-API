package com.hcmute.lms.lmsapi.document;

import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

/**
 * Giá trị của một điểm ngay trước khi bị lần nhập OVERWRITE ghi đè (scores.previousVersions[], ADR
 * 0027). Đủ mọi trường mà lần ghi đè thay đổi để gỡ lần nhập trả điểm về đúng như cũ.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ScoreVersion {

  @Field("rawScore")
  private Double rawScore;

  @Field("maxScore")
  private Double maxScore;

  @Field(name = "importBatchId", targetType = FieldType.OBJECT_ID)
  private String importBatchId;

  @Field("sourceRow")
  private Integer sourceRow;

  @Field(name = "updatedBy", targetType = FieldType.OBJECT_ID)
  private String updatedBy;

  @Field("updatedAt")
  private Instant updatedAt;
}
