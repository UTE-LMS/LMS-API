package com.hcmute.lms.lmsapi.document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Định danh đối tượng/collection chịu tác động trong nhật ký kiểm toán.
 *
 * <p>Spring Data coi thuộc tính tên {@code id} là khóa nên lưu thành {@code entity._id}, và đổi
 * chuỗi ObjectId hợp lệ thành ObjectId. Truy vấn qua {@code AuditLog.class} viết {@code entity.id}
 * vẫn đúng vì được đổi tên tương ứng; chỉ mục và truy vấn trực tiếp vào MongoDB phải dùng {@code
 * entity._id}: { 'entity.collection': 1, 'entity._id': 1, at: -1 }.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditEntity {

  /** Tên collection (ví dụ: "scores", "assessments", "plos", "terms") */
  private String collection;

  /** ID của bản ghi mục tiêu (chuỗi biểu diễn ObjectId hoặc mã) */
  private String id;
}
