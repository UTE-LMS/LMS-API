package com.hcmute.lms.lmsapi.service;

import com.hcmute.lms.lmsapi.dto.AssessmentImportMetadata;
import com.hcmute.lms.lmsapi.dto.AssessmentImportPreviewResponse;
import com.hcmute.lms.lmsapi.dto.AssessmentResponse;
import com.hcmute.lms.lmsapi.dto.AssessmentScoreTemplate;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

/** Import ma trận bài đánh giá từ tệp CSV / XLSX kèm kiểm tra bao phủ CLO theo chương. */
public interface AssessmentImportService {

  AssessmentScoreTemplate generateImportTemplateCsv(String syllabusId);

  AssessmentImportPreviewResponse previewSectionImport(
      String sectionId, AssessmentImportMetadata metadata, MultipartFile file);

  AssessmentResponse importSectionAssessment(
      String sectionId, AssessmentImportMetadata metadata, MultipartFile file);

  AssessmentImportPreviewResponse previewTemplateImport(
      String syllabusId, AssessmentImportMetadata metadata, MultipartFile file);

  AssessmentResponse importTemplateAssessment(
      String syllabusId, AssessmentImportMetadata metadata, MultipartFile file);

  AssessmentImportPreviewResponse previewItemsImport(
      String assessmentId, List<String> chapterIds, MultipartFile file);

  AssessmentResponse importItemsIntoAssessment(
      String assessmentId, List<String> chapterIds, MultipartFile file);
}
