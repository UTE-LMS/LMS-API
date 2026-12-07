package com.hcmute.lms.lmsapi.repository;

import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.enums.StudentStatus;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface StudentRepositoryCustom {

  default Page<Student> searchStudents(
      String search, String cohort, StudentStatus status, Pageable pageable) {
    return searchStudents(search, cohort, status, null, null, pageable);
  }

  Page<Student> searchStudents(
      String search,
      String cohort,
      StudentStatus status,
      String facultyId,
      Set<String> allowedStudentIds,
      Pageable pageable);
}
