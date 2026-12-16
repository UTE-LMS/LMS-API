package com.hcmute.lms.lmsapi.service;

import com.hcmute.lms.lmsapi.dto.auth.FacultyRequest;
import com.hcmute.lms.lmsapi.dto.auth.FacultyResponse;
import com.hcmute.lms.lmsapi.dto.auth.FacultyStatusUpdateRequest;
import com.hcmute.lms.lmsapi.dto.auth.FacultyUpdateRequest;
import com.hcmute.lms.lmsapi.dto.common.CsvImportResultResponse;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import org.springframework.web.multipart.MultipartFile;

public interface FacultyService {

  FacultyResponse createFaculty(FacultyRequest request);

  PageResponse<FacultyResponse> getFaculties(int page, int size, String search, Boolean isActive);

  FacultyResponse getFacultyById(String id);

  FacultyResponse updateFaculty(String id, FacultyUpdateRequest request);

  FacultyResponse updateFacultyStatus(String id, FacultyStatusUpdateRequest request);

  AssessmentScoreTemplate generateTemplateCsv();

  CsvImportResultResponse importFaculties(MultipartFile file);
}
