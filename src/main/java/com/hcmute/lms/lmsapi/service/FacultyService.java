package com.hcmute.lms.lmsapi.service;

import com.hcmute.lms.lmsapi.dto.auth.FacultyAssignPmRequest;
import com.hcmute.lms.lmsapi.dto.auth.FacultyRequest;
import com.hcmute.lms.lmsapi.dto.auth.FacultyResponse;
import com.hcmute.lms.lmsapi.dto.auth.FacultyStatusUpdateRequest;
import com.hcmute.lms.lmsapi.dto.auth.FacultyTransferPmRequest;
import com.hcmute.lms.lmsapi.dto.auth.FacultyUpdateRequest;
import com.hcmute.lms.lmsapi.dto.auth.UserResponse;
import com.hcmute.lms.lmsapi.dto.common.CsvImportResultResponse;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

public interface FacultyService {

  FacultyResponse createFaculty(FacultyRequest request);

  PageResponse<FacultyResponse> getFaculties(int page, int size, String search, Boolean isActive);

  FacultyResponse getFacultyById(String id);

  FacultyResponse updateFaculty(String id, FacultyUpdateRequest request);

  FacultyResponse updateFacultyStatus(String id, FacultyStatusUpdateRequest request);

  List<UserResponse> getProgramManagers(String facultyId);

  UserResponse assignProgramManager(String facultyId, FacultyAssignPmRequest request);

  void unassignProgramManager(String facultyId, String userId);

  UserResponse transferProgramManager(FacultyTransferPmRequest request);

  AssessmentScoreTemplate generateTemplateCsv();

  CsvImportResultResponse importFaculties(MultipartFile file);
}
