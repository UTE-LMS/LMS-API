package com.hcmute.lms.lmsapi.document;

import com.hcmute.lms.lmsapi.enums.StudentStatus;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "students")
public class Student {

  @Id private String id;

  /** Định danh Khoa quản lý sinh viên (collection faculties). */
  @Indexed
  @Field(name = "facultyId", targetType = FieldType.OBJECT_ID)
  private String facultyId;

  /** Mã số sinh viên (duy nhất toàn hệ thống). */
  @Indexed(unique = true)
  @Field("studentCode")
  private String studentCode;

  /** Họ và tên sinh viên (bắt buộc). */
  @Field("fullName")
  private String fullName;

  /** Khóa/niên khóa (bắt buộc). */
  @Field("cohort")
  private String cohort;

  /**
   * Phiên bản CTĐT của sinh viên (collection program_versions). Nguồn để đo cấp PI/PLO đúng cho
   * khóa/khoa của sinh viên khi nhiều khóa học chung một lớp. {@code null} cho dữ liệu cũ chưa gán:
   * chỉ tính tới cấp CLO, không tự gán PI/PLO của version khác.
   */
  @Indexed
  @Field(name = "programVersionId", targetType = FieldType.OBJECT_ID)
  private String programVersionId;

  @Builder.Default
  @Field("status")
  private StudentStatus status = StudentStatus.ACTIVE;

  @CreatedDate
  @Field("createdAt")
  private Instant createdAt;

  @LastModifiedDate
  @Field("updatedAt")
  private Instant updatedAt;
}
