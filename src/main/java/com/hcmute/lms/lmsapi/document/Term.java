package com.hcmute.lms.lmsapi.document;

import com.hcmute.lms.lmsapi.enums.TermStatus;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

/** Document đại diện cho học kỳ trong collection terms (§4.16 / US-18 / ADR 0018). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "terms")
@CompoundIndexes({
  @CompoundIndex(
      name = "academic_year_semester_unique_idx",
      def = "{'academicYear': 1, 'semester': 1}",
      unique = true,
      partialFilter = "{'academicYear': {'$type': 'string'}, 'semester': {'$gte': 1}}"),
  @CompoundIndex(name = "sort_order_desc_idx", def = "{'sortOrder': -1}")
})
public class Term {

  @Id private String id;

  /** Mã học kỳ (duy nhất toàn hệ thống, ví dụ 2025-2026-HK1). */
  @Indexed(unique = true)
  @Field("code")
  private String code;

  /** Niên khóa học kỳ (ví dụ 2025-2026). */
  @Field("academicYear")
  private String academicYear;

  /** Số thứ tự học kỳ trong năm học (1 = HK1, 2 = HK2, 3 = HK3). */
  @Field("semester")
  private Integer semester;

  /** Giá trị sắp xếp thứ tự thời gian giữa các học kỳ (startYear * 10 + semester). */
  @Field("sortOrder")
  private Integer sortOrder;

  /** Trạng thái học kỳ (OPEN, SCORE_LOCKED, CLOSED). */
  @Builder.Default
  @Field("status")
  private TermStatus status = TermStatus.OPEN;

  @CreatedDate
  @Field("createdAt")
  private Instant createdAt;

  @LastModifiedDate
  @Field("updatedAt")
  private Instant updatedAt;
}
