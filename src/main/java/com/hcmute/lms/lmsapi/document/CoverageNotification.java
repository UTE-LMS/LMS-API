package com.hcmute.lms.lmsapi.document;

import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

/** Thông báo thiếu liên kết CLO–PI dành riêng cho một người nhận. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "notifications")
@CompoundIndexes({
  @CompoundIndex(
      name = "notification_recipient_created_idx",
      def = "{'recipientId': 1, 'createdAt': -1}"),
  @CompoundIndex(
      name = "notification_coverage_idx",
      def = "{'syllabusId': 1, 'programVersionId': 1, 'resolvedAt': 1}"),
  @CompoundIndex(name = "notification_section_open_idx", def = "{'sectionId': 1, 'resolvedAt': 1}")
})
public class CoverageNotification {
  @Id private String id;

  @Version private Long version;

  @Indexed(name = "notification_open_key_unique", unique = true, sparse = true)
  private String openKey;

  @Field(name = "recipientId", targetType = FieldType.OBJECT_ID)
  private String recipientId;

  @Field(name = "facultyId", targetType = FieldType.OBJECT_ID)
  private String facultyId;

  @Field(name = "sectionId", targetType = FieldType.OBJECT_ID)
  private String sectionId;

  @Field(name = "syllabusId", targetType = FieldType.OBJECT_ID)
  private String syllabusId;

  @Field(name = "programVersionId", targetType = FieldType.OBJECT_ID)
  private String programVersionId;

  private String type;
  private String title;
  private String message;
  private int affectedStudentCount;
  private Instant readAt;
  private Instant resolvedAt;
  private Instant createdAt;
  private Instant updatedAt;
}
