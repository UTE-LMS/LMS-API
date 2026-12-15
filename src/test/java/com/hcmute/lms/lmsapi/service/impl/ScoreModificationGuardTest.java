package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.enums.AssessmentStatus;
import com.hcmute.lms.lmsapi.enums.SectionStatus;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ScoreModificationGuard Unit Tests")
class ScoreModificationGuardTest {

  private CourseSection section(SectionStatus status) {
    return CourseSection.builder().code("SEC-01").status(status).build();
  }

  private Assessment assessment(AssessmentStatus status) {
    return Assessment.builder().status(status).build();
  }

  @Test
  @DisplayName("Cho phép nhập/sửa điểm khi lớp OPEN và bài LOCKED")
  void allowsScoreEntryWhenSectionOpenAndAssessmentLocked() {
    assertThatCode(
            () ->
                ScoreModificationGuard.verifyScoreEntryAllowed(
                    section(SectionStatus.OPEN), assessment(AssessmentStatus.LOCKED)))
        .doesNotThrowAnyException();
  }

  @Test
  @DisplayName("Cho phép nhập/sửa điểm khi lớp CLOSED và bài SCORE_ENTERED")
  void allowsScoreEntryWhenSectionClosedAndAssessmentScoreEntered() {
    assertThatCode(
            () ->
                ScoreModificationGuard.verifyScoreEntryAllowed(
                    section(SectionStatus.CLOSED), assessment(AssessmentStatus.SCORE_ENTERED)))
        .doesNotThrowAnyException();
  }

  @Test
  @DisplayName("Chặn nhập/sửa điểm khi lớp LOCKED")
  void blocksScoreEntryWhenSectionLocked() {
    assertThatThrownBy(
            () ->
                ScoreModificationGuard.verifyScoreEntryAllowed(
                    section(SectionStatus.LOCKED), assessment(AssessmentStatus.LOCKED)))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("SECTION_SCORE_LOCKED");
  }

  @Test
  @DisplayName("Chặn nhập/sửa điểm khi bài đánh giá DRAFT")
  void blocksScoreEntryWhenAssessmentDraft() {
    assertThatThrownBy(
            () ->
                ScoreModificationGuard.verifyScoreEntryAllowed(
                    section(SectionStatus.OPEN), assessment(AssessmentStatus.DRAFT)))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("ASSESSMENT_NOT_LOCKED");
  }
}
