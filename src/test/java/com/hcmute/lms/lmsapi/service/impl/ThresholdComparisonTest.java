package com.hcmute.lms.lmsapi.service.impl;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ThresholdComparisonTest {
  @Test
  void acceptsEqualityAndFloatingPointError() {
    assertTrue(ThresholdComparison.meetsThreshold(0.7, 0.7));
    assertTrue(ThresholdComparison.meetsThreshold(0.6999999999999998, 0.7));
    assertTrue(ThresholdComparison.meetsThreshold(0.7 + 1e-8, 0.7));
    assertTrue(ThresholdComparison.meetsThreshold(0.7 - 0.5e-12, 0.7));
  }

  @Test
  void rejectsValuesOutsideTolerance() {
    assertFalse(ThresholdComparison.meetsThreshold(0.7 - 2e-12, 0.7));
    assertFalse(ThresholdComparison.meetsThreshold(0.69, 0.7));
    assertFalse(ThresholdComparison.meetsThreshold(Double.NaN, 0.7));
  }
}
