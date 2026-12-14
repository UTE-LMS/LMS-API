package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.enums.AssessmentStatus;
import com.hcmute.lms.lmsapi.enums.SectionStatus;
import com.hcmute.lms.lmsapi.enums.TermStatus;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.repository.TermRepository;

/** Kiểm tra các quy tắc khóa trạng thái khi nhập hoặc sửa/ghi đè điểm (F05b). */
final class ScoreModificationGuard {

  private ScoreModificationGuard() {}

  static void verifyScoreEntryAllowed(
      CourseSection section, Assessment assessment, TermRepository termRepository) {
    if (section.getStatus() == SectionStatus.LOCKED) {
      throw new BusinessRuleViolationException(
          "SECTION_SCORE_LOCKED",
          "Lớp [" + section.getCode() + "] đang LOCKED, không cho phép nhập/sửa điểm");
    }
    Term term =
        termRepository
            .findById(section.getTermId())
            .orElseThrow(
                () ->
                    new BusinessRuleViolationException(
                        "Học kỳ của lớp không tồn tại: " + section.getTermId()));
    if (term.getStatus() == TermStatus.SCORE_LOCKED) {
      throw new BusinessRuleViolationException(
          "TERM_SCORE_LOCKED",
          "Học kỳ [" + term.getCode() + "] đang SCORE_LOCKED, không cho phép nhập/sửa điểm");
    }
    if (term.getStatus() == TermStatus.CLOSED) {
      throw new BusinessRuleViolationException(
          "TERM_CLOSED",
          "Học kỳ [" + term.getCode() + "] đang CLOSED, không cho phép nhập/sửa điểm");
    }
    if (term.getStatus() != TermStatus.OPEN) {
      throw new BusinessRuleViolationException(
          "Học kỳ ["
              + term.getCode()
              + "] đang "
              + term.getStatus()
              + ", không cho phép nhập/sửa điểm");
    }
    if (assessment.getStatus() != AssessmentStatus.LOCKED
        && assessment.getStatus() != AssessmentStatus.SCORE_ENTERED) {
      throw new BusinessRuleViolationException(
          "ASSESSMENT_NOT_LOCKED",
          "Chỉ cho phép nhập/sửa điểm khi bài đánh giá ở trạng thái LOCKED hoặc SCORE_ENTERED, hiện là "
              + assessment.getStatus());
    }
  }
}
