package com.hcmute.lms.lmsapi.enums;

import java.util.Collection;
import java.util.List;

/**
 * Danh mục 4 vai trò người dùng cốt lõi trong hệ thống LMS-API theo {@code doc/phan-quyen.md} và
 * ADR 0017: ADMIN, DEAN, VICE_DEAN, LECTURER.
 */
public enum Role {

  /** Quản trị viên hệ thống: toàn quyền trên toàn bộ tài nguyên (READ & WRITE). */
  ADMIN,

  /**
   * Trưởng khoa: quản lý CTĐT, học phần, đề cương, sinh viên, lớp học phần và xem báo cáo/kiểm toán
   * trong phạm vi Khoa được phân công.
   */
  DEAN,

  /**
   * Phó trưởng khoa: có cùng ma trận quyền và phạm vi Khoa như {@link #DEAN} theo bảng phân quyền.
   */
  VICE_DEAN,

  /**
   * Giảng viên: soạn đề cương cho học phần được chỉ định, giảng dạy lớp học phần được phân công,
   * soạn bài đánh giá, khóa ma trận đề, nhập điểm CSV, chạy tính toán và xem báo cáo phạm vi lớp.
   */
  LECTURER;

  private static final List<Role> FACULTY_MANAGER_ROLES = List.of(DEAN, VICE_DEAN);

  /** Vai trò quản lý cấp Khoa ({@code DEAN} hoặc {@code VICE_DEAN}). */
  public boolean isFacultyManager() {
    return this == DEAN || this == VICE_DEAN;
  }

  /**
   * Vai trò bắt buộc gắn với một Khoa cụ thể ({@code DEAN}, {@code VICE_DEAN}, {@code LECTURER}).
   */
  public boolean requiresFaculty() {
    return this == DEAN || this == VICE_DEAN || this == LECTURER;
  }

  public static boolean hasRole(Collection<Role> roles, Role target) {
    return roles != null && target != null && roles.contains(target);
  }

  public static boolean hasFacultyManager(Collection<Role> roles) {
    return roles != null && roles.stream().anyMatch(r -> r != null && r.isFacultyManager());
  }

  public static boolean requiresFaculty(Collection<Role> roles) {
    return roles != null && roles.stream().anyMatch(r -> r != null && r.requiresFaculty());
  }

  public static List<Role> facultyManagerRoles() {
    return FACULTY_MANAGER_ROLES;
  }
}
