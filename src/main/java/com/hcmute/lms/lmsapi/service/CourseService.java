package com.hcmute.lms.lmsapi.service;

import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.syllabus.CourseImportResultResponse;
import com.hcmute.lms.lmsapi.dto.syllabus.CourseRequest;
import com.hcmute.lms.lmsapi.dto.syllabus.CourseResponse;
import com.hcmute.lms.lmsapi.dto.syllabus.CourseUpdateRequest;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

public interface CourseService {

  default PageResponse<CourseResponse> getCourses(int page, int size, String search) {
    return getCourses(page, size, search, null);
  }

  PageResponse<CourseResponse> getCourses(int page, int size, String search, String facultyId);

  default PageResponse<CourseResponse> getCourses(
      int page, int size, String search, String facultyId, Boolean isActive) {
    return getCourses(page, size, search, facultyId);
  }

  CourseResponse getCourseById(String id);

  CourseResponse createCourse(CourseRequest request);

  default CourseResponse createCourse(CourseRequest request, UserPrincipal principal) {
    return createCourse(request);
  }

  CourseResponse updateCourse(String id, CourseUpdateRequest request);

  default CourseResponse updateCourse(
      String id, CourseUpdateRequest request, UserPrincipal principal) {
    return updateCourse(id, request);
  }

  void deleteCourse(String id);

  CourseResponse updateSyllabusLecturers(String id, List<String> lecturerIds);

  default CourseImportResultResponse importCourses(MultipartFile file) {
    return importCourses(file, null);
  }

  default CourseImportResultResponse importCourses(MultipartFile file, String facultyId) {
    return importCourses(file, facultyId, false);
  }

  CourseImportResultResponse importCourses(
      MultipartFile file, String facultyId, boolean allowRowFacultyCode);

  default CourseImportResultResponse importCourses(
      MultipartFile file, String facultyId, UserPrincipal principal) {
    return importCourses(file, facultyId, principal == null || principal.isAdmin());
  }

  AssessmentScoreTemplate generateTemplateCsv();
}
