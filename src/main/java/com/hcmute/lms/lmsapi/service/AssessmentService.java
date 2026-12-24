package com.hcmute.lms.lmsapi.service;

import com.hcmute.lms.lmsapi.dto.assessment.AssessmentAttainmentPageResponse;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentItemsRequest;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentRequest;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentResponse;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentUpdateRequest;
import com.hcmute.lms.lmsapi.dto.assessment.CoverageResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScorePageResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreSummaryResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.section.SectionCloWeightTotalResponse;
import java.util.List;

/** Khai báo bài đánh giá: khung theo đề cương và bản của từng lớp (ADR 0014, DB Schema v0.7). */
public interface AssessmentService {

  List<AssessmentResponse> getTemplates(String syllabusId);

  AssessmentResponse createTemplate(String syllabusId, AssessmentRequest request);

  List<AssessmentResponse> getSectionAssessments(String sectionId);

  AssessmentResponse createSectionAssessment(String sectionId, AssessmentRequest request);

  AssessmentResponse getAssessment(String id);

  AssessmentResponse updateAssessment(String id, AssessmentUpdateRequest request);

  AssessmentResponse replaceItems(String id, AssessmentItemsRequest request);

  CoverageResponse getCoverage(String id);

  /**
   * Tổng trọng số CLO toàn lớp cho một bài (backend cộng sẵn từ mọi bài SECTION cùng lớp). Bài
   * khung (SYLLABUS_TEMPLATE, không thuộc lớp) trả danh sách rỗng.
   */
  List<SectionCloWeightTotalResponse> getSectionCloWeightTotals(String assessmentId);

  AssessmentResponse lock(String id, String actorId);

  AssessmentResponse unlock(String id, String actorId);

  void deleteAssessment(String id, String actorId);

  AssessmentScoreTemplate generateScoreTemplateCsv(String id);

  /**
   * Lấy bảng điểm của bài đánh giá, phân trang theo nhóm sinh viên ({@code size} sinh viên mỗi
   * trang, {@code totalElements} = tổng số sinh viên khớp) để chế độ xem ma trận theo sinh viên
   * không bị cắt đôi dữ liệu giữa hai trang.
   */
  AssessmentScorePageResponse getAssessmentScores(String id, String search, int page, int size);

  AssessmentScorePageResponse getSectionAssessmentScores(
      String sectionId, String assessmentId, String search, int page, int size);

  AssessmentScoreSummaryResponse getAssessmentScoreSummary(String id);

  AssessmentScoreSummaryResponse getSectionAssessmentScoreSummary(
      String sectionId, String assessmentId);

  AssessmentScoreTemplate exportAssessmentScores(String id, String search);

  AssessmentScoreTemplate exportSectionAssessmentScores(
      String sectionId, String assessmentId, String search);

  AssessmentAttainmentPageResponse getAssessmentAttainment(
      String id, String cloId, Boolean passed, String search, int page, int size);

  AssessmentAttainmentPageResponse getSectionAssessmentAttainment(
      String sectionId,
      String assessmentId,
      String cloId,
      Boolean passed,
      String search,
      int page,
      int size);
}
