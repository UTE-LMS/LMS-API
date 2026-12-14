package com.hcmute.lms.lmsapi.service;

import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.program.ProgramRequest;
import com.hcmute.lms.lmsapi.dto.program.ProgramResponse;

public interface ProgramService {

  PageResponse<ProgramResponse> getPrograms(int page, int size);

  default PageResponse<ProgramResponse> getPrograms(
      int page, int size, String facultyId, String level, String degree, String search) {
    return getPrograms(page, size);
  }

  ProgramResponse getProgramById(String id);

  ProgramResponse createProgram(ProgramRequest request);

  default ProgramResponse createProgram(ProgramRequest request, UserPrincipal principal) {
    return createProgram(request);
  }

  ProgramResponse updateProgram(String id, ProgramRequest request);

  default ProgramResponse updateProgram(
      String id, ProgramRequest request, UserPrincipal principal) {
    return updateProgram(id, request);
  }
}
