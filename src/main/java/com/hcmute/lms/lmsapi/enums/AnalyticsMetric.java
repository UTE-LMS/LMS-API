package com.hcmute.lms.lmsapi.enums;

import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.exception.ErrorCode;
import java.util.Locale;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/**
 * Chỉ số hiển thị trên biểu đồ phân tích đa chiều, khớp 1-1 với tùy chọn radio trên giao diện web
 * ({@code mean}, {@code passRate}, {@code passRateOfEnrolled}).
 */
@Getter
@RequiredArgsConstructor
public enum AnalyticsMetric {
  MEAN("mean", "Mức đạt trung bình", 2),
  PASS_RATE("passRate", "Tỷ lệ đạt / đủ dữ liệu", 0),
  PASS_RATE_OF_ENROLLED("passRateOfEnrolled", "Tỷ lệ đạt / ghi danh", 1);

  private final String queryValue;
  private final String label;
  private final int matrixRowOffset;

  /**
   * Chuẩn hóa tham số {@code metric} từ HTTP request. Trả về {@code null} khi bỏ trống (xuất đủ cả
   * 3 biểu đồ theo thứ tự trên web).
   */
  public static AnalyticsMetric fromQueryValue(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    String normalized = raw.trim().toLowerCase(Locale.ROOT);
    for (AnalyticsMetric metric : values()) {
      if (metric.queryValue.toLowerCase(Locale.ROOT).equals(normalized)
          || metric.name().toLowerCase(Locale.ROOT).equals(normalized)) {
        return metric;
      }
    }
    throw new AppException(
        ErrorCode.VALIDATION_ERROR,
        HttpStatus.BAD_REQUEST,
        "Chỉ số biểu đồ (metric) không hợp lệ: "
            + raw
            + " (chỉ nhận mean, passRate hoặc passRateOfEnrolled)");
  }
}
