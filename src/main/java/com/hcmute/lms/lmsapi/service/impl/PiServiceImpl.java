package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Course;
import com.hcmute.lms.lmsapi.document.Pi;
import com.hcmute.lms.lmsapi.document.ProgramVersion;
import com.hcmute.lms.lmsapi.dto.program.PiRequest;
import com.hcmute.lms.lmsapi.dto.program.PiResponse;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.ProgramVersionStatus;
import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ErrorCode;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.mapper.PiMapper;
import com.hcmute.lms.lmsapi.repository.CourseRepository;
import com.hcmute.lms.lmsapi.repository.PiRepository;
import com.hcmute.lms.lmsapi.repository.PloRepository;
import com.hcmute.lms.lmsapi.repository.ProgramReferenceRepository;
import com.hcmute.lms.lmsapi.repository.ProgramVersionRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.service.PiService;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class PiServiceImpl implements PiService {

  private final PiRepository piRepository;
  private final PloRepository ploRepository;
  private final CourseRepository courseRepository;
  private final ProgramVersionRepository programVersionRepository;
  private final ProgramReferenceRepository programReferenceRepository;
  private final PiMapper piMapper;

  @Autowired(required = false)
  private AuditService auditService;

  @Override
  public List<PiResponse> getPis(String programVersionId) {
    requireDraftableVersion(programVersionId, false);
    List<Pi> pis = piRepository.findByProgramVersionIdOrderByCodeAsc(programVersionId);
    return enrichCourses(pis, piMapper.toResponseList(pis));
  }

  @Override
  public PiResponse getPi(String programVersionId, String id) {
    requireDraftableVersion(programVersionId, false);
    Pi pi = requirePi(programVersionId, id);
    return enrichCourses(List.of(pi), List.of(piMapper.toResponse(pi))).get(0);
  }

  @Override
  public PiResponse createPi(String programVersionId, PiRequest request) {
    requireDraftableVersion(programVersionId, true);
    requirePloInVersion(request.getPloId(), programVersionId);

    String code = request.getCode().trim();
    if (piRepository.existsByProgramVersionIdAndCode(programVersionId, code)) {
      throw conflict(code);
    }

    Pi pi =
        Pi.builder()
            .programVersionId(programVersionId)
            .ploId(request.getPloId())
            .code(code)
            .nameOriginalTerm(request.getNameOriginalTerm())
            .contentOriginal(request.getContentOriginal())
            .contentShort(request.getContentShort())
            .capabilityLevelRaw(request.getCapabilityLevelRaw())
            .weight(request.getWeight())
            .passThreshold(request.getPassThreshold())
            .reviewNote(request.getReviewNote())
            .build();

    try {
      pi = piRepository.save(pi);
    } catch (DuplicateKeyException ex) {
      log.warn("Duplicate PI code on create: {} - {}", programVersionId, code);
      throw conflict(code);
    }
    AuditLogHelper.record(auditService, AuditAction.CREATE, "pis", pi.getId(), null, pi, null);
    return piMapper.toResponse(pi);
  }

  @Override
  public PiResponse updatePi(String programVersionId, String id, PiRequest request) {
    requireDraftableVersion(programVersionId, true);
    Pi pi = requirePi(programVersionId, id);
    requirePloInVersion(request.getPloId(), programVersionId);

    String code = request.getCode().trim();
    if (!code.equals(pi.getCode())
        && piRepository.existsByProgramVersionIdAndCodeAndIdNot(programVersionId, code, id)) {
      throw conflict(code);
    }

    pi.setPloId(request.getPloId());
    pi.setCode(code);
    pi.setNameOriginalTerm(request.getNameOriginalTerm());
    pi.setContentOriginal(request.getContentOriginal());
    pi.setContentShort(request.getContentShort());
    pi.setCapabilityLevelRaw(request.getCapabilityLevelRaw());
    pi.setWeight(request.getWeight());
    pi.setPassThreshold(request.getPassThreshold());
    pi.setReviewNote(request.getReviewNote());

    try {
      pi = piRepository.save(pi);
    } catch (DuplicateKeyException ex) {
      log.warn("Duplicate PI code on update: {} - {}", programVersionId, code);
      throw conflict(code);
    }
    AuditLogHelper.record(auditService, AuditAction.UPDATE, "pis", pi.getId(), null, pi, null);
    return piMapper.toResponse(pi);
  }

  @Override
  public void deletePi(String programVersionId, String id) {
    requireDraftableVersion(programVersionId, true);
    Pi pi = requirePi(programVersionId, id);

    if (programReferenceRepository.existsPiReference(pi.getId())) {
      throw new BusinessRuleViolationException(
          "PI_REFERENCED",
          "Không thể xóa PI khi vẫn còn học phần, CLO hoặc câu hỏi/đề đánh giá tham chiếu");
    }
    piRepository.delete(pi);
    AuditLogHelper.record(auditService, AuditAction.DELETE, "pis", id, pi, null, null);
  }

  private ProgramVersion requireDraftableVersion(String programVersionId, boolean requireDraft) {
    ObjectIdUtils.requireValid(programVersionId, "programVersionId");
    ProgramVersion programVersion =
        programVersionRepository
            .findById(programVersionId)
            .orElseThrow(
                () -> new ResourceNotFoundException("ProgramVersion", "id", programVersionId));
    if (requireDraft
        && (programVersion.getStatus() == ProgramVersionStatus.ACTIVE
            || programVersion.getStatus() == ProgramVersionStatus.ARCHIVED)) {
      throw new BusinessRuleViolationException(
          "PROGRAM_VERSION_LOCKED",
          "Không thể sửa nội dung PI khi phiên bản chương trình đào tạo đang ở trạng thái "
              + programVersion.getStatus()
              + " (hãy import phiên bản CTĐT mới)");
    }
    return programVersion;
  }

  private Pi requirePi(String programVersionId, String id) {
    ObjectIdUtils.requireValid(id, "id");
    return piRepository
        .findByIdAndProgramVersionId(id, programVersionId)
        .orElseThrow(() -> new ResourceNotFoundException("PI", "id", id));
  }

  private void requirePloInVersion(String ploId, String programVersionId) {
    ObjectIdUtils.requireValid(ploId, "ploId");
    if (ploRepository.findByIdAndProgramVersionId(ploId, programVersionId).isEmpty()) {
      throw new BusinessRuleViolationException(
          "PI_PLO_MISMATCH", "PLO không tồn tại trong phiên bản chương trình đào tạo: " + ploId);
    }
  }

  private List<PiResponse> enrichCourses(List<Pi> pis, List<PiResponse> responses) {
    if (responses == null || responses.isEmpty()) {
      return responses;
    }
    Set<String> allCourseIds = new LinkedHashSet<>();
    for (Pi pi : pis) {
      if (pi != null && pi.getCourseIds() != null) {
        for (String courseId : pi.getCourseIds()) {
          if (courseId != null && !courseId.isBlank()) {
            allCourseIds.add(courseId);
          }
        }
      }
    }

    Map<String, Course> coursesById =
        allCourseIds.isEmpty()
            ? Collections.emptyMap()
            : courseRepository.findAllById(allCourseIds).stream()
                .collect(Collectors.toMap(Course::getId, Function.identity(), (a, b) -> a));

    int count = Math.min(pis.size(), responses.size());
    for (int i = 0; i < count; i++) {
      Pi pi = pis.get(i);
      PiResponse response = responses.get(i);
      if (response == null) {
        continue;
      }
      List<String> rawIds = pi != null && pi.getCourseIds() != null ? pi.getCourseIds() : List.of();
      List<String> uniqueIds =
          rawIds.stream().filter(id -> id != null && !id.isBlank()).distinct().toList();
      response.setCourseIds(uniqueIds);
      List<PiResponse.CourseSummary> summaries =
          uniqueIds.stream()
              .map(coursesById::get)
              .filter(Objects::nonNull)
              .map(
                  course ->
                      PiResponse.CourseSummary.builder()
                          .id(course.getId())
                          .code(course.getCode())
                          .name(course.getName())
                          .build())
              .sorted(
                  Comparator.comparing(
                      PiResponse.CourseSummary::getCode,
                      Comparator.nullsLast(String::compareToIgnoreCase)))
              .toList();
      response.setCourses(summaries);
    }
    return responses;
  }

  private AppException conflict(String code) {
    return new AppException(
        ErrorCode.CONFLICT,
        HttpStatus.CONFLICT,
        "Mã PI đã tồn tại trong phiên bản chương trình đào tạo: " + code);
  }
}
