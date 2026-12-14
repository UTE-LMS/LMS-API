package com.hcmute.lms.lmsapi.service;

import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.syllabus.SyllabusCsvImportResponse;
import org.springframework.web.multipart.MultipartFile;

public interface SyllabusImportService {

  AssessmentScoreTemplate generateTemplateCsv(String part);

  AssessmentScoreTemplate generateTemplateXlsx();

  SyllabusCsvImportResponse previewSyllabusCsv(
      String courseId,
      String version,
      String effectiveFromTermId,
      MultipartFile file,
      MultipartFile chaptersFile);

  SyllabusCsvImportResponse importSyllabusCsv(
      String courseId,
      String version,
      String effectiveFromTermId,
      MultipartFile file,
      MultipartFile chaptersFile,
      String actorId);
}
