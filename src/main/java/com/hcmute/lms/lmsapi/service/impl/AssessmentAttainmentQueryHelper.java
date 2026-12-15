package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentAttainmentSummary;
import com.hcmute.lms.lmsapi.document.AssessmentCloResult;
import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentAttainmentPageResponse;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentAttainmentSummaryResponse;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentCloResultResponse;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.enums.AssessmentScope;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.mapper.AssessmentMapper;
import com.hcmute.lms.lmsapi.repository.AssessmentCloResultRepository;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.StudentRepository;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import com.hcmute.lms.lmsapi.util.PageableValidationUtils;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Helper truy vấn mức độ đạt CLO (tóm tắt + chi tiết từng sinh viên) cho bài kiểm tra. */
@Component
@RequiredArgsConstructor
class AssessmentAttainmentQueryHelper {

  private final AssessmentRepository assessmentRepository;
  private final AssessmentCloResultRepository assessmentCloResultRepository;
  private final CloRepository cloRepository;
  private final StudentRepository studentRepository;
  private final AssessmentMapper assessmentMapper;

  AssessmentAttainmentPageResponse getAssessmentAttainment(
      String assessmentId, String cloId, Boolean passed, String search, int page, int size) {
    ObjectIdUtils.requireValid(assessmentId, "assessmentId");
    Assessment assessment =
        assessmentRepository
            .findById(assessmentId)
            .orElseThrow(
                () -> new ResourceNotFoundException("Bài đánh giá không tồn tại: " + assessmentId));
    if (assessment.getScope() != AssessmentScope.SECTION || assessment.getSectionId() == null) {
      throw new ResourceNotFoundException(
          "Chỉ bài đánh giá cấp lớp học phần mới có kết quả đạt CLO: " + assessmentId);
    }
    return buildPage(assessment, cloId, passed, search, page, size);
  }

  AssessmentAttainmentPageResponse getSectionAssessmentAttainment(
      String sectionId,
      String assessmentId,
      String cloId,
      Boolean passed,
      String search,
      int page,
      int size) {
    ObjectIdUtils.requireValid(sectionId, "sectionId");
    ObjectIdUtils.requireValid(assessmentId, "assessmentId");
    Assessment assessment =
        assessmentRepository
            .findById(assessmentId)
            .orElseThrow(
                () -> new ResourceNotFoundException("Bài đánh giá không tồn tại: " + assessmentId));
    if (assessment.getScope() != AssessmentScope.SECTION
        || !sectionId.equals(assessment.getSectionId())) {
      throw new ResourceNotFoundException(
          "Bài đánh giá " + assessmentId + " không thuộc lớp " + sectionId);
    }
    return buildPage(assessment, cloId, passed, search, page, size);
  }

  private AssessmentAttainmentPageResponse buildPage(
      Assessment assessment, String cloId, Boolean passed, String search, int page, int size) {
    PageableValidationUtils.validate(page, size);

    List<AssessmentCloResult> allResults =
        assessmentCloResultRepository.findBySectionIdAndAssessmentId(
            assessment.getSectionId(), assessment.getId());

    Set<String> cloIds = new HashSet<>();
    AssessmentAttainmentSummary summary = assessment.getAttainmentSummary();
    if (summary != null && summary.getByClo() != null) {
      summary.getByClo().forEach(c -> addIfNotNull(cloIds, c.getCloId()));
    }
    allResults.forEach(r -> addIfNotNull(cloIds, r.getCloId()));

    Map<String, String> cloCodesById = new HashMap<>();
    if (!cloIds.isEmpty()) {
      cloRepository
          .findAllById(cloIds)
          .forEach(clo -> cloCodesById.put(clo.getId(), clo.getCode()));
    }

    Set<String> studentIds =
        allResults.stream()
            .map(AssessmentCloResult::getStudentId)
            .filter(id -> id != null && !id.isBlank())
            .collect(Collectors.toSet());
    Map<String, Student> studentsById =
        studentIds.isEmpty()
            ? Map.of()
            : studentRepository.findAllById(studentIds).stream()
                .collect(Collectors.toMap(Student::getId, Function.identity(), (a, b) -> a));

    String trimmedCloId = cloId != null && !cloId.isBlank() ? cloId.trim() : null;
    String normalizedSearch =
        search != null && !search.isBlank() ? search.trim().toLowerCase(Locale.ROOT) : null;

    List<AssessmentCloResult> filtered =
        allResults.stream()
            .filter(r -> trimmedCloId == null || trimmedCloId.equals(r.getCloId()))
            .filter(r -> passed == null || passed.equals(r.getPassed()))
            .filter(
                r -> {
                  if (normalizedSearch == null) {
                    return true;
                  }
                  Student student = studentsById.get(r.getStudentId());
                  if (student == null) {
                    return false;
                  }
                  String code =
                      student.getStudentCode() != null
                          ? student.getStudentCode().toLowerCase(Locale.ROOT)
                          : "";
                  String name =
                      student.getFullName() != null
                          ? student.getFullName().toLowerCase(Locale.ROOT)
                          : "";
                  return code.contains(normalizedSearch) || name.contains(normalizedSearch);
                })
            .sorted(
                Comparator.comparing(
                        (AssessmentCloResult r) -> {
                          Student s = studentsById.get(r.getStudentId());
                          return s != null && s.getStudentCode() != null ? s.getStudentCode() : "";
                        })
                    .thenComparing(r -> cloCodesById.getOrDefault(r.getCloId(), "")))
            .toList();

    AssessmentAttainmentSummaryResponse summaryResponse =
        assessmentMapper.toAttainmentSummaryResponse(summary, cloCodesById);

    PageResponse<AssessmentCloResultResponse> pagedResults =
        PageResponse.slice(
            filtered,
            page,
            size,
            batch ->
                batch.stream()
                    .map(r -> toResponse(r, studentsById.get(r.getStudentId()), cloCodesById))
                    .toList());

    return AssessmentAttainmentPageResponse.builder()
        .assessmentId(assessment.getId())
        .assessmentCode(assessment.getCode())
        .assessmentName(assessment.getName())
        .sectionId(assessment.getSectionId())
        .attainmentSummary(summaryResponse)
        .studentResults(pagedResults)
        .build();
  }

  private AssessmentCloResultResponse toResponse(
      AssessmentCloResult r, Student student, Map<String, String> cloCodesById) {
    List<AssessmentCloResultResponse.InputDto> inputs =
        r.getInputs() == null
            ? List.of()
            : r.getInputs().stream()
                .map(
                    i ->
                        AssessmentCloResultResponse.InputDto.builder()
                            .refId(i.getRefId())
                            .normalizedValue(i.getNormalizedValue())
                            .weight(i.getWeight())
                            .build())
                .toList();
    return AssessmentCloResultResponse.builder()
        .id(r.getId())
        .studentId(r.getStudentId())
        .studentCode(student != null ? student.getStudentCode() : null)
        .studentName(student != null ? student.getFullName() : null)
        .cloId(r.getCloId())
        .cloCode(cloCodesById.get(r.getCloId()))
        .status(r.getStatus())
        .value(r.getValue())
        .passThreshold(r.getPassThreshold())
        .passed(r.getPassed())
        .inputs(inputs)
        .build();
  }

  private static void addIfNotNull(Set<String> target, String value) {
    if (value != null && !value.isBlank()) {
      target.add(value);
    }
  }
}
