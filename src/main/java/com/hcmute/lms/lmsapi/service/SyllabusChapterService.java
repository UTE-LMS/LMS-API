package com.hcmute.lms.lmsapi.service;

import com.hcmute.lms.lmsapi.dto.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.SyllabusChapterImportResponse;
import com.hcmute.lms.lmsapi.dto.SyllabusChapterRequest;
import com.hcmute.lms.lmsapi.dto.SyllabusChapterResponse;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

public interface SyllabusChapterService {

  List<SyllabusChapterResponse> getChapters(String syllabusId);

  AssessmentScoreTemplate generateImportTemplateCsv(String syllabusId);

  SyllabusChapterImportResponse importChapters(String syllabusId, MultipartFile file);

  SyllabusChapterResponse updateChapter(
      String syllabusId, String chapterId, SyllabusChapterRequest request);

  void deleteChapter(String syllabusId, String chapterId);
}
