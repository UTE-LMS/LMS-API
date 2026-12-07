package com.hcmute.lms.lmsapi.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("TermOrderingUtils Unit Tests")
class TermOrderingUtilsTest {

  @Test
  @DisplayName(
      "parseStartYear: hợp lệ với YYYY-YYYY liên tiếp; sai định dạng hoặc lệch năm ném 422")
  void parseStartYear_validAndInvalidCases() {
    assertThat(TermOrderingUtils.parseStartYear("2025-2026")).isEqualTo(2025);
    assertThat(TermOrderingUtils.parseStartYear(" 2026-2027 ")).isEqualTo(2026);

    assertThatThrownBy(() -> TermOrderingUtils.parseStartYear(null))
        .isInstanceOf(BusinessRuleViolationException.class);
    assertThatThrownBy(() -> TermOrderingUtils.parseStartYear("2025/2026"))
        .isInstanceOf(BusinessRuleViolationException.class);
    assertThatThrownBy(() -> TermOrderingUtils.parseStartYear("2025-2027"))
        .isInstanceOf(BusinessRuleViolationException.class);
    assertThatThrownBy(() -> TermOrderingUtils.parseStartYear("2026-2025"))
        .isInstanceOf(BusinessRuleViolationException.class);
  }

  @Test
  @DisplayName("computeSortOrder & buildTermCode sinh đúng chuẩn học kỳ")
  void computeSortOrderAndBuildTermCode() {
    assertThat(TermOrderingUtils.computeSortOrder(2025, 1)).isEqualTo(20251);
    assertThat(TermOrderingUtils.computeSortOrder(2025, 2)).isEqualTo(20252);
    assertThat(TermOrderingUtils.computeSortOrder(2025, 3)).isEqualTo(20253);
    assertThat(TermOrderingUtils.buildTermCode(" 2025-2026 ", 1)).isEqualTo("2025-2026-HK1");
  }

  @Test
  @DisplayName("compare: sắp xếp đúng theo sortOrder và fallback khi thiếu sortOrder")
  void compare_ordersBySortOrderAndFallback() {
    Term hk1 =
        Term.builder()
            .id("1")
            .code("2025-2026-HK1")
            .academicYear("2025-2026")
            .semester(1)
            .sortOrder(20251)
            .build();
    Term hk2 =
        Term.builder()
            .id("2")
            .code("2025-2026-HK2")
            .academicYear("2025-2026")
            .semester(2)
            .sortOrder(20252)
            .build();
    Term nextYearHk1 =
        Term.builder()
            .id("3")
            .code("2026-2027-HK1")
            .academicYear("2026-2027")
            .semester(1)
            .sortOrder(20261)
            .build();

    assertThat(TermOrderingUtils.compare(hk1, hk2)).isNegative();
    assertThat(TermOrderingUtils.compare(hk2, hk1)).isPositive();
    assertThat(TermOrderingUtils.compare(hk2, nextYearHk1)).isNegative();
    assertThat(TermOrderingUtils.compare(hk1, hk1)).isZero();
    assertThat(TermOrderingUtils.compare(null, hk1)).isNegative();
    assertThat(TermOrderingUtils.compare(hk1, null)).isPositive();

    Term noSort1 =
        Term.builder().id("a").code("2025-2026-HK1").academicYear("2025-2026").semester(1).build();
    Term noSort2 =
        Term.builder().id("b").code("2025-2026-HK3").academicYear("2025-2026").semester(3).build();
    assertThat(TermOrderingUtils.compare(noSort1, noSort2)).isNegative();
  }
}
