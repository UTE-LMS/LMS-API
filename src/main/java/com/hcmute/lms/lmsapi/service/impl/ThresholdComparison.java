package com.hcmute.lms.lmsapi.service.impl;

/** So sánh ngưỡng có tính đến sai số số thực trong các phép tính mức đạt. */
final class ThresholdComparison {
  private static final double EPSILON = 1e-12;

  private ThresholdComparison() {}

  static boolean meetsThreshold(double value, double threshold) {
    return value >= threshold || threshold - value <= EPSILON;
  }
}
