package com.hcmute.lms.lmsapi.service;

import com.hcmute.lms.lmsapi.dto.SyllabusChapterResponse;
import java.util.List;

public interface SyllabusChapterService {

  List<SyllabusChapterResponse> getChapters(String syllabusId);
}
