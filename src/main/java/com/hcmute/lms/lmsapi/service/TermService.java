package com.hcmute.lms.lmsapi.service;

import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.section.AcademicYearCreateRequest;
import com.hcmute.lms.lmsapi.dto.section.AcademicYearGroupResponse;
import com.hcmute.lms.lmsapi.dto.section.TermResponse;
import com.hcmute.lms.lmsapi.dto.section.TermStatusUpdateRequest;
import com.hcmute.lms.lmsapi.enums.TermStatus;
import java.util.List;

public interface TermService {

  PageResponse<TermResponse> getTerms(
      String search, String academicYear, TermStatus status, int page, int size);

  List<AcademicYearGroupResponse> getTermsGrouped(String search, TermStatus status);

  TermResponse getTerm(String id);

  AcademicYearGroupResponse createAcademicYear(AcademicYearCreateRequest request);

  TermResponse updateStatus(String id, TermStatusUpdateRequest request, String actorUsername);

  void deleteTerm(String id);

  void deleteAcademicYear(String academicYear);
}
