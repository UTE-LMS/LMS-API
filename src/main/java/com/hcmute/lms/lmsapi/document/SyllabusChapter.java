package com.hcmute.lms.lmsapi.document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

/** Chương của đề cương học phần, gắn tập CLO được giảng dạy và kiểm tra trong chương đó. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "syllabus_chapters")
@CompoundIndexes({
  @CompoundIndex(
      name = "syllabus_chapters_syllabus_code_idx",
      def = "{'syllabusId': 1, 'code': 1}",
      unique = true),
  @CompoundIndex(
      name = "syllabus_chapters_syllabus_order_idx",
      def = "{'syllabusId': 1, 'orderIndex': 1}")
})
public class SyllabusChapter {

  @Id private String id;

  @Field(name = "syllabusId", targetType = FieldType.OBJECT_ID)
  private String syllabusId;

  /** Mã chương duy nhất trong đề cương (ví dụ: CH1, CH2). */
  @Field("code")
  private String code;

  /** Tên chương (ví dụ: Chương 1: Tổng quan về dữ liệu lớn). */
  @Field("title")
  private String title;

  /** Mô tả ngắn nội dung chương (tùy chọn). */
  @Field("description")
  private String description;

  /** Thứ tự hiển thị của chương (bắt đầu từ 1). */
  @Field("orderIndex")
  private Integer orderIndex;

  /** Danh sách CLO được gán cho chương này (đều phải thuộc cùng syllabusId). */
  @Builder.Default
  @Field(name = "cloIds", targetType = FieldType.OBJECT_ID)
  private List<String> cloIds = new ArrayList<>();

  @CreatedDate
  @Field("createdAt")
  private Instant createdAt;

  @LastModifiedDate
  @Field("updatedAt")
  private Instant updatedAt;
}
