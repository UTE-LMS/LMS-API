package com.hcmute.lms.lmsapi.service;

import com.hcmute.lms.lmsapi.dto.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.CsvImportResultResponse;
import com.hcmute.lms.lmsapi.dto.PageResponse;
import com.hcmute.lms.lmsapi.dto.StudentBatchStatusUpdateRequest;
import com.hcmute.lms.lmsapi.dto.StudentBatchStatusUpdateResponse;
import com.hcmute.lms.lmsapi.dto.StudentResponse;
import com.hcmute.lms.lmsapi.dto.StudentStatusUpdateRequest;
import com.hcmute.lms.lmsapi.dto.UserPrincipal;
import com.hcmute.lms.lmsapi.enums.StudentStatus;
import org.springframework.web.multipart.MultipartFile;

/** Quản lý danh sách sinh viên và cập nhật trạng thái hàng loạt theo phạm vi phân quyền. */
public interface StudentService {

  default PageResponse<StudentResponse> getStudents(
      int page, int size, String search, String cohort, StudentStatus status) {
    return getStudents(page, size, search, cohort, status, null, null);
  }

  PageResponse<StudentResponse> getStudents(
      int page,
      int size,
      String search,
      String cohort,
      StudentStatus status,
      String facultyId,
      UserPrincipal principal);

  default StudentResponse updateStudentStatus(String id, StudentStatusUpdateRequest request) {
    return updateStudentStatus(id, request, null);
  }

  StudentResponse updateStudentStatus(
      String id, StudentStatusUpdateRequest request, UserPrincipal principal);

  default StudentBatchStatusUpdateResponse updateStudentsStatusBatch(
      StudentBatchStatusUpdateRequest request) {
    return updateStudentsStatusBatch(request, null);
  }

  StudentBatchStatusUpdateResponse updateStudentsStatusBatch(
      StudentBatchStatusUpdateRequest request, UserPrincipal principal);

  AssessmentScoreTemplate generateTemplateCsv();

  default CsvImportResultResponse importStudents(MultipartFile file) {
    return importStudents(file, null);
  }

  CsvImportResultResponse importStudents(MultipartFile file, UserPrincipal principal);

  AssessmentScoreTemplate generateStatusTemplateCsv();

  default CsvImportResultResponse importStudentStatuses(MultipartFile file) {
    return importStudentStatuses(file, null);
  }

  CsvImportResultResponse importStudentStatuses(MultipartFile file, UserPrincipal principal);
}
