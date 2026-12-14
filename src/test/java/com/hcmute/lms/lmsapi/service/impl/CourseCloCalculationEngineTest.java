package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CloMeasurement;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("CourseCloCalculationEngine — Kiểm tra ngưỡng đạt passThreshold")
class CourseCloCalculationEngineTest {

  @Test
  @DisplayName(
      "Rule 02: CLO thiếu measurement hoặc passThreshold phải ném BusinessRuleViolationException")
  void extractCloThreshold_missingOrInvalid_throws() {
    Clo noMeasurement = Clo.builder().code("CLO1").build();
    assertThatThrownBy(() -> CourseCloCalculationEngine.extractCloThreshold(noMeasurement))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("CLO1");

    Clo zeroThreshold =
        Clo.builder()
            .code("CLO2")
            .measurement(CloMeasurement.builder().defaultPassThreshold(0.0).build())
            .build();
    assertThatThrownBy(() -> CourseCloCalculationEngine.extractCloThreshold(zeroThreshold))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("CLO2");
  }

  @Test
  @DisplayName("Trích xuất đúng passThreshold hợp lệ trong (0, 1]")
  void extractCloThreshold_valid_returnsValue() {
    Clo valid =
        Clo.builder()
            .code("CLO1")
            .measurement(CloMeasurement.builder().defaultPassThreshold(0.65).build())
            .build();
    assertThat(CourseCloCalculationEngine.extractCloThreshold(valid)).isEqualTo(0.65);
  }
}
