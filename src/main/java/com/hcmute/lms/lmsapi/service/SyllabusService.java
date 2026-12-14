package com.hcmute.lms.lmsapi.service;

import com.hcmute.lms.lmsapi.dto.syllabus.SyllabusDetailResponse;
import com.hcmute.lms.lmsapi.dto.syllabus.SyllabusRequest;
import com.hcmute.lms.lmsapi.dto.syllabus.SyllabusResponse;
import com.hcmute.lms.lmsapi.enums.SyllabusStatus;
import java.util.Collection;
import java.util.List;

public interface SyllabusService {

  List<SyllabusResponse> getSyllabi(String courseId);

  default List<SyllabusResponse> getSyllabi(
      String courseId, SyllabusStatus status, String effectiveFromTermId, String search) {
    return getSyllabi(courseId);
  }

  default List<SyllabusResponse> getSyllabiByProgramVersion(
      String programVersionId,
      String courseId,
      SyllabusStatus status,
      String effectiveFromTermId,
      String search) {
    return List.of();
  }

  SyllabusResponse getSyllabus(String id);

  /**
   * Chi tiết đề cương đã ghép sẵn (syllabus + clos + chapters + khối theo từng phiên bản CTĐT). Khi
   * {@code programVersionIds} rỗng/null, tự suy ra từ các liên kết CLO–PI của đề cương.
   */
  SyllabusDetailResponse getSyllabusDetail(String id, Collection<String> programVersionIds);

  SyllabusResponse createSyllabus(String courseId, SyllabusRequest request);

  SyllabusResponse updateStatus(String id, SyllabusStatus newStatus);
}
