package com.hcmute.lms.lmsapi.service;

import com.hcmute.lms.lmsapi.dto.program.ProgramCsvImportResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import org.springframework.web.multipart.MultipartFile;

public interface ProgramImportService {

  AssessmentScoreTemplate generateTemplateCsv();

  default AssessmentScoreTemplate generateTemplateXlsx() {
    return generateTemplateCsv();
  }

  default ProgramCsvImportResponse importProgramCsv(
      String programId, String version, MultipartFile file, String actorId) {
    return importProgramCsv(programId, version, null, null, null, file, actorId);
  }

  ProgramCsvImportResponse previewProgramCsv(
      String programId,
      String version,
      Integer totalCredits,
      Double durationYears,
      String applicableCohort,
      MultipartFile file);

  ProgramCsvImportResponse importProgramCsv(
      String programId,
      String version,
      Integer totalCredits,
      Double durationYears,
      String applicableCohort,
      MultipartFile file,
      String actorId);
}
