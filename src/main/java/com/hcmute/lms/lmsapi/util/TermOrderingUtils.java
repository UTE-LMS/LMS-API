package com.hcmute.lms.lmsapi.util;

import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import java.util.Comparator;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Tiện ích chuẩn hóa năm học, sinh mã học kỳ và so sánh thứ tự thời gian giữa các học kỳ. */
public final class TermOrderingUtils {

  public static final String ACADEMIC_YEAR_REGEX = "^(\\d{4})-(\\d{4})$";
  private static final Pattern ACADEMIC_YEAR_PATTERN = Pattern.compile(ACADEMIC_YEAR_REGEX);

  private static final Comparator<Term> FALLBACK_COMPARATOR =
      Comparator.comparing(Term::getAcademicYear, Comparator.nullsFirst(Comparator.naturalOrder()))
          .thenComparing(Term::getSemester, Comparator.nullsFirst(Comparator.naturalOrder()))
          .thenComparing(Term::getCode, Comparator.nullsFirst(Comparator.naturalOrder()))
          .thenComparing(Term::getId, Comparator.nullsFirst(Comparator.naturalOrder()));

  private TermOrderingUtils() {}

  /**
   * Kiểm tra và trích xuất năm bắt đầu từ chuỗi năm học dạng {@code YYYY-YYYY} (năm kết thúc phải
   * liền sau năm bắt đầu).
   */
  public static int parseStartYear(String academicYear) {
    if (academicYear == null) {
      throw invalidAcademicYear();
    }
    Matcher matcher = ACADEMIC_YEAR_PATTERN.matcher(academicYear.trim());
    if (!matcher.matches()) {
      throw invalidAcademicYear();
    }
    int startYear = Integer.parseInt(matcher.group(1));
    int endYear = Integer.parseInt(matcher.group(2));
    if (endYear != startYear + 1) {
      throw invalidAcademicYear();
    }
    return startYear;
  }

  /** Tính giá trị sắp xếp nguyên dương {@code startYear * 10 + semester}. */
  public static int computeSortOrder(int startYear, int semester) {
    return startYear * 10 + semester;
  }

  /** Tạo mã học kỳ chuẩn dạng {@code YYYY-(YYYY+1)-HK<semester>}. */
  public static String buildTermCode(String academicYear, int semester) {
    return academicYear.trim() + "-HK" + semester;
  }

  /**
   * So sánh thứ tự thời gian giữa hai học kỳ theo {@code sortOrder}, fallback sang {@code
   * academicYear -> semester -> code -> id} nếu thiếu {@code sortOrder}.
   */
  public static int compare(Term a, Term b) {
    if (a == b) {
      return 0;
    }
    if (a == null) {
      return -1;
    }
    if (b == null) {
      return 1;
    }
    if (a.getSortOrder() != null && b.getSortOrder() != null) {
      int cmp = Integer.compare(a.getSortOrder(), b.getSortOrder());
      if (cmp != 0) {
        return cmp;
      }
    }
    return Objects.compare(a, b, FALLBACK_COMPARATOR);
  }

  private static BusinessRuleViolationException invalidAcademicYear() {
    return new BusinessRuleViolationException(
        "Năm học không hợp lệ, phải theo định dạng YYYY-YYYY với năm kết thúc liền sau năm bắt đầu"
            + " (ví dụ: 2025-2026)");
  }
}
