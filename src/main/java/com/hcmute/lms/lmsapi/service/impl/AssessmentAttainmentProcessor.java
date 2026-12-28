package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Enrollment;
import com.hcmute.lms.lmsapi.document.Score;
import com.hcmute.lms.lmsapi.enums.EnrollmentStatus;
import com.hcmute.lms.lmsapi.repository.AssessmentCloResultRepository;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.EnrollmentRepository;
import com.hcmute.lms.lmsapi.repository.ScoreRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Helper tải dữ liệu, gọi {@link CourseCloCalculationEngine} để tính mức đạt CLO của một bài kiểm
 * tra và ghi vào {@code assessment_clo_results} cùng {@code assessments.attainmentSummary} (ADR
 * 0024).
 */
@Component
@RequiredArgsConstructor
class AssessmentAttainmentProcessor {

  private final CloRepository cloRepository;
  private final EnrollmentRepository enrollmentRepository;
  private final ScoreRepository scoreRepository;
  private final AssessmentRepository assessmentRepository;
  private final AssessmentCloResultRepository assessmentCloResultRepository;
  private final CourseCloCalculationEngine courseCloCalculationEngine;

  /**
   * Chỉ đọc và tính, không ghi. Dùng chung cho lúc xác nhận nhập điểm và lúc xem trước (ADR 0028)
   * để hai nơi luôn ra cùng kết quả.
   */
  CourseCloCalculationEngine.AssessmentAttainmentComputeResult compute(
      CourseSection section,
      Assessment assessment,
      List<Score> assessmentScores,
      Instant calculatedAt) {
    Map<String, Clo> cloMap =
        cloRepository.findBySyllabusIdInOrderByCodeAsc(List.of(assessment.getSyllabusId())).stream()
            .collect(Collectors.toMap(Clo::getId, c -> c, (a, b) -> a));
    List<String> studentIds =
        enrollmentRepository
            .findBySectionIdAndStatus(section.getId(), EnrollmentStatus.ENROLLED)
            .stream()
            .map(Enrollment::getStudentId)
            .toList();
    return courseCloCalculationEngine.computeAssessmentCloAttainment(
        section, assessment, cloMap, studentIds, assessmentScores, calculatedAt);
  }

  CourseCloCalculationEngine.AssessmentAttainmentComputeResult recalculateAndSave(
      CourseSection section, Assessment assessment, Instant calculatedAt) {
    List<Score> assessmentScores =
        scoreRepository.findBySectionIdAndAssessmentId(section.getId(), assessment.getId());
    CourseCloCalculationEngine.AssessmentAttainmentComputeResult computed =
        compute(section, assessment, assessmentScores, calculatedAt);

    assessmentCloResultRepository.deleteByAssessmentId(assessment.getId());
    if (!computed.studentResults().isEmpty()) {
      assessmentCloResultRepository.insert(computed.studentResults());
    }
    assessment.setAttainmentSummary(computed.summary());
    assessmentRepository.save(assessment);
    return computed;
  }

  /** Bài không còn điểm nào: bỏ mức đạt đã tính, tức trạng thái trước lần nhập điểm đầu tiên. */
  void clearAndSave(Assessment assessment) {
    assessmentCloResultRepository.deleteByAssessmentId(assessment.getId());
    assessment.setAttainmentSummary(null);
    assessmentRepository.save(assessment);
  }
}
