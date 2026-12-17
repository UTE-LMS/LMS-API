package com.hcmute.lms.lmsapi.util;

import java.util.List;

/**
 * Tiện ích giới hạn số lượng phần tử lỗi/cảnh báo trả về trực tiếp trong phản hồi import đồng bộ để
 * tránh payload quá lớn gây chậm giao diện.
 */
public final class ImportErrorLimitUtils {

  public static final int MAX_RETURNED_ERRORS = 100;

  private ImportErrorLimitUtils() {}

  public static <T> List<T> truncate(List<T> errors) {
    if (errors == null || errors.isEmpty()) {
      return List.of();
    }
    if (errors.size() <= MAX_RETURNED_ERRORS) {
      return List.copyOf(errors);
    }
    return List.copyOf(errors.subList(0, MAX_RETURNED_ERRORS));
  }

  public static boolean isTruncated(List<?> errors) {
    return errors != null && errors.size() > MAX_RETURNED_ERRORS;
  }

  public static int totalCount(List<?> errors) {
    return errors != null ? errors.size() : 0;
  }
}
