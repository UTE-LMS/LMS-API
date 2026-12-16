package com.hcmute.lms.lmsapi.dto.auth;

import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.enums.UserStatus;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO đại diện cho thông tin người dùng trả về qua REST API (F01 / US-02). Tuyệt đối không chứa
 * passwordHash hay tokenVersion nhằm đảm bảo an toàn thông tin theo ADR 0003.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserResponse {

  /** Định danh duy nhất của người dùng (ObjectId 24 hex chars). */
  private String id;

  /** Tên đăng nhập của người dùng (bất biến). */
  private String username;

  /** Địa chỉ email của người dùng. */
  private String email;

  /** Họ và tên đầy đủ của người dùng. */
  private String fullName;

  /** Trạng thái hoạt động của tài khoản (ACTIVE, LOCKED). */
  private UserStatus status;

  /** Định danh Khoa trực thuộc (bắt buộc cho DEAN, VICE_DEAN và LECTURER). */
  private String facultyId;

  /** Mã Khoa quản lý (nếu facultyId hợp lệ). */
  private String facultyCode;

  /** Tên Khoa quản lý (nếu facultyId hợp lệ). */
  private String facultyName;

  /** Danh sách vai trò của người dùng. */
  @Builder.Default private List<Role> roles = new ArrayList<>();

  /** Thời điểm tạo tài khoản (ISO-8601 UTC). */
  private Instant createdAt;

  /** Thời điểm cập nhật tài khoản gần nhất (ISO-8601 UTC). */
  private Instant updatedAt;
}
