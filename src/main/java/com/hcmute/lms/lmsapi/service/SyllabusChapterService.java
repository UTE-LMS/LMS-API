package com.hcmute.lms.lmsapi.service;

import com.hcmute.lms.lmsapi.dto.SyllabusChapterRequest;
import com.hcmute.lms.lmsapi.dto.SyllabusChapterResponse;
import java.util.List;

public interface SyllabusChapterService {

  List<SyllabusChapterResponse> getChapters(String syllabusId);

  SyllabusChapterResponse createChapter(String syllabusId, SyllabusChapterRequest request);

  SyllabusChapterResponse updateChapter(
      String syllabusId, String chapterId, SyllabusChapterRequest request);

  void deleteChapter(String syllabusId, String chapterId);
}
