package com.hcmute.lms.lmsapi.service;

import com.hcmute.lms.lmsapi.dto.assessment.AssessmentImportMetadata;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentImportPreviewResponse;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

/** Import ma trận bài đánh giá từ tệp CSV / XLSX kèm kiểm tra bao phủ CLO theo chương. */
public interface AssessmentImportService {

  default AssessmentScoreTemplate generateImportTemplateCsv(String syllabusId) {
    return generateImportTemplateCsv(syllabusId, null, "items");
  }

  AssessmentScoreTemplate generateImportTemplateCsv(
      String syllabusId, List<String> chapterIds, String part);

  AssessmentScoreTemplate generateImportTemplateXlsx(String syllabusId, List<String> chapterIds);

  default AssessmentImportPreviewResponse previewSectionImport(
      String sectionId, AssessmentImportMetadata metadata, MultipartFile file) {
    return previewSectionImport(sectionId, metadata, file, null);
  }

  AssessmentImportPreviewResponse previewSectionImport(
      String sectionId,
      AssessmentImportMetadata metadata,
      MultipartFile file,
      MultipartFile cloWeightsFile);

  default AssessmentResponse importSectionAssessment(
      String sectionId, AssessmentImportMetadata metadata, MultipartFile file) {
    return importSectionAssessment(sectionId, metadata, file, null);
  }

  AssessmentResponse importSectionAssessment(
      String sectionId,
      AssessmentImportMetadata metadata,
      MultipartFile file,
      MultipartFile cloWeightsFile);

  default AssessmentImportPreviewResponse previewTemplateImport(
      String syllabusId, AssessmentImportMetadata metadata, MultipartFile file) {
    return previewTemplateImport(syllabusId, metadata, file, null);
  }

  AssessmentImportPreviewResponse previewTemplateImport(
      String syllabusId,
      AssessmentImportMetadata metadata,
      MultipartFile file,
      MultipartFile cloWeightsFile);

  default AssessmentResponse importTemplateAssessment(
      String syllabusId, AssessmentImportMetadata metadata, MultipartFile file) {
    return importTemplateAssessment(syllabusId, metadata, file, null);
  }

  AssessmentResponse importTemplateAssessment(
      String syllabusId,
      AssessmentImportMetadata metadata,
      MultipartFile file,
      MultipartFile cloWeightsFile);

  default AssessmentImportPreviewResponse previewItemsImport(
      String assessmentId, List<String> chapterIds, MultipartFile file) {
    return previewItemsImport(assessmentId, chapterIds, file, null);
  }

  AssessmentImportPreviewResponse previewItemsImport(
      String assessmentId,
      List<String> chapterIds,
      MultipartFile file,
      MultipartFile cloWeightsFile);

  default AssessmentResponse importItemsIntoAssessment(
      String assessmentId, List<String> chapterIds, MultipartFile file) {
    return importItemsIntoAssessment(assessmentId, chapterIds, file, null);
  }

  AssessmentResponse importItemsIntoAssessment(
      String assessmentId,
      List<String> chapterIds,
      MultipartFile file,
      MultipartFile cloWeightsFile);
}
