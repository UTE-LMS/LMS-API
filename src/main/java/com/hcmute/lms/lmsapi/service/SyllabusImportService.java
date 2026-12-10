package com.hcmute.lms.lmsapi.service;

import com.hcmute.lms.lmsapi.dto.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.SyllabusCsvImportResponse;
import org.springframework.web.multipart.MultipartFile;

public interface SyllabusImportService {

  AssessmentScoreTemplate generateTemplateCsv(String part);

  AssessmentScoreTemplate generateTemplateXlsx();

  SyllabusCsvImportResponse importSyllabusCsv(
      String courseId,
      String version,
      String effectiveFromTermId,
      MultipartFile file,
      MultipartFile chaptersFile,
      String actorId);

  SyllabusCsvImportResponse confirmImport(String syllabusId, String actorId);
}
