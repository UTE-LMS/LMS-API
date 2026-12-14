package com.hcmute.lms.lmsapi.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.hcmute.lms.lmsapi.dto.section.AcademicYearCreateRequest;
import com.hcmute.lms.lmsapi.dto.section.TermStatusUpdateRequest;
import com.hcmute.lms.lmsapi.enums.TermStatus;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("TermValidationTest (F05a / US-18 / ADR 0018)")
class TermValidationTest {

  private static Validator validator;

  @BeforeAll
  static void setUpValidator() {
    try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
      validator = factory.getValidator();
    }
  }

  @Test
  @DisplayName("US-18: AcademicYearCreateRequest hợp lệ")
  void validAcademicYearRequest_Success() {
    AcademicYearCreateRequest req =
        AcademicYearCreateRequest.builder().academicYear("2025-2026").build();

    Set<ConstraintViolation<AcademicYearCreateRequest>> violations = validator.validate(req);
    assertThat(violations).isEmpty();
  }

  @Test
  @DisplayName("US-18: AcademicYearCreateRequest để trống academicYear bị chặn")
  void blankAcademicYear_FailsValidation() {
    AcademicYearCreateRequest req = AcademicYearCreateRequest.builder().academicYear("   ").build();
    Set<ConstraintViolation<AcademicYearCreateRequest>> violations = validator.validate(req);
    assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("academicYear"));
  }

  @Test
  @DisplayName("US-18: AcademicYearCreateRequest sai định dạng YYYY-YYYY bị chặn")
  void invalidAcademicYearPattern_FailsValidation() {
    for (String invalid : new String[] {"2025/2026", "25-26", "abc"}) {
      AcademicYearCreateRequest req =
          AcademicYearCreateRequest.builder().academicYear(invalid).build();
      Set<ConstraintViolation<AcademicYearCreateRequest>> violations = validator.validate(req);
      assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("academicYear"));
    }
  }

  @Test
  @DisplayName("US-18: TermStatusUpdateRequest để trống status bị chặn")
  void nullStatus_FailsValidation() {
    TermStatusUpdateRequest req = TermStatusUpdateRequest.builder().status(null).build();
    Set<ConstraintViolation<TermStatusUpdateRequest>> violations = validator.validate(req);
    assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("status"));
  }

  @Test
  @DisplayName("US-18: TermStatusUpdateRequest hợp lệ")
  void validStatusUpdate_Success() {
    TermStatusUpdateRequest req =
        TermStatusUpdateRequest.builder().status(TermStatus.SCORE_LOCKED).build();
    Set<ConstraintViolation<TermStatusUpdateRequest>> violations = validator.validate(req);
    assertThat(violations).isEmpty();
  }
}
