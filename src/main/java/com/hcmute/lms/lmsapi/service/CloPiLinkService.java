package com.hcmute.lms.lmsapi.service;

import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.syllabus.CloPiLinkImportResponse;
import com.hcmute.lms.lmsapi.dto.syllabus.CloPiLinkRequest;
import com.hcmute.lms.lmsapi.dto.syllabus.CloPiLinkResponse;
import com.hcmute.lms.lmsapi.dto.syllabus.CloPiMatrixResponse;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

public interface CloPiLinkService {

  default List<CloPiLinkResponse> getLinks(String syllabusId) {
    return getLinks(syllabusId, null);
  }

  List<CloPiLinkResponse> getLinks(String syllabusId, String programVersionId);

  CloPiLinkResponse createLink(String syllabusId, CloPiLinkRequest request);

  void deleteLink(String id);

  CloPiMatrixResponse getMatrix(String syllabusId, String programVersionId);

  AssessmentScoreTemplate generateImportTemplateCsv(String syllabusId);

  AssessmentScoreTemplate generateImportTemplate(
      String syllabusId, String programVersionId, String format);

  CloPiLinkImportResponse previewImportLinks(
      String syllabusId, String programVersionId, MultipartFile file);

  CloPiLinkImportResponse importLinks(
      String syllabusId, String programVersionId, MultipartFile file, String actorId);
}
