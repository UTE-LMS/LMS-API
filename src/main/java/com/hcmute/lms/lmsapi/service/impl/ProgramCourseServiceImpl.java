package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Course;
import com.hcmute.lms.lmsapi.document.ProgramCourse;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.program.ProgramCourseCsvImportResponse;
import com.hcmute.lms.lmsapi.dto.program.ProgramCourseRequest;
import com.hcmute.lms.lmsapi.dto.program.ProgramCourseResponse;
import com.hcmute.lms.lmsapi.dto.program.ProgramCourseUpdateRequest;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.CourseCategory;
import com.hcmute.lms.lmsapi.enums.CourseType;
import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ErrorCode;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.mapper.ProgramCourseMapper;
import com.hcmute.lms.lmsapi.repository.CourseRepository;
import com.hcmute.lms.lmsapi.repository.ProgramCourseRepository;
import com.hcmute.lms.lmsapi.repository.ProgramVersionRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.service.ProgramCourseService;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import com.hcmute.lms.lmsapi.util.PageableValidationUtils;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProgramCourseServiceImpl implements ProgramCourseService {

  private final ProgramCourseRepository programCourseRepository;
  private final ProgramVersionRepository programVersionRepository;
  private final CourseRepository courseRepository;
  private final ProgramCourseMapper programCourseMapper;
  private final ProgramCourseImportHelper programCourseImportHelper;

  @Autowired(required = false)
  private AuditService auditService;

  @Override
  public PageResponse<ProgramCourseResponse> getCoursesByProgramVersion(
      String programVersionId,
      Integer semester,
      CourseType type,
      CourseCategory category,
      String search,
      int page,
      int size) {
    requireProgramVersion(programVersionId);
    PageableValidationUtils.validate(page, size);
    List<ProgramCourse> programCourses =
        programCourseRepository.findByProgramVersionIdOrderBySemesterAscCourseIdAsc(
            programVersionId);

    Set<String> allCourseIds = new LinkedHashSet<>();
    for (ProgramCourse pc : programCourses) {
      if (pc.getCourseId() != null) {
        allCourseIds.add(pc.getCourseId());
      }
      if (pc.getPrerequisiteCourseIds() != null) {
        allCourseIds.addAll(pc.getPrerequisiteCourseIds());
      }
      if (pc.getPreviousCourseIds() != null) {
        allCourseIds.addAll(pc.getPreviousCourseIds());
      }
    }
    Map<String, Course> courseMap =
        allCourseIds.isEmpty()
            ? Collections.emptyMap()
            : courseRepository.findAllById(allCourseIds).stream()
                .collect(Collectors.toMap(Course::getId, Function.identity(), (a, b) -> a));

    String query =
        search != null && !search.isBlank() ? search.trim().toLowerCase(Locale.ROOT) : null;
    List<ProgramCourseResponse> filtered =
        programCourses.stream()
            .filter(pc -> semester == null || semester.equals(pc.getSemester()))
            .filter(pc -> type == null || type == pc.getType())
            .filter(pc -> category == null || category == pc.getCategory())
            .map(
                pc ->
                    programCourseMapper.toResponse(
                        pc,
                        pc.getCourseId() != null ? courseMap.get(pc.getCourseId()) : null,
                        courseMap))
            .filter(
                resp -> {
                  if (query == null) {
                    return true;
                  }
                  if (resp.getCourse() == null) {
                    return false;
                  }
                  String code = resp.getCourse().getCode();
                  String name = resp.getCourse().getName();
                  return (code != null && code.toLowerCase(Locale.ROOT).contains(query))
                      || (name != null && name.toLowerCase(Locale.ROOT).contains(query));
                })
            .toList();
    return PageResponse.slice(filtered, page, size, Function.identity());
  }

  @Override
  public ProgramCourseResponse getProgramCourse(String programVersionId, String courseId) {
    requireProgramVersion(programVersionId);
    ObjectIdUtils.requireValid(courseId, "courseId");

    ProgramCourse programCourse =
        programCourseRepository
            .findByProgramVersionIdAndCourseId(programVersionId, courseId)
            .orElseThrow(
                () ->
                    new ResourceNotFoundException(
                        "ProgramCourse", "courseId", courseId + " in PV " + programVersionId));

    Course course = courseRepository.findById(courseId).orElse(null);
    return toEnrichedResponse(programCourse, course);
  }

  @Override
  public ProgramCourseResponse addCourseToProgramVersion(
      String programVersionId, ProgramCourseRequest request) {
    requireProgramVersion(programVersionId);
    ObjectIdUtils.requireValid(request.getCourseId(), "courseId");

    Course course =
        courseRepository
            .findById(request.getCourseId())
            .orElseThrow(
                () ->
                    new BusinessRuleViolationException(
                        "COURSE_NOT_FOUND", "Học phần không tồn tại: " + request.getCourseId()));

    if (programCourseRepository.existsByProgramVersionIdAndCourseId(
        programVersionId, request.getCourseId())) {
      throw conflict(request.getCourseId());
    }

    List<String> sanitizedPrereqs =
        validatePrerequisites(request.getCourseId(), request.getPrerequisiteCourseIds());
    List<String> sanitizedPreviousCourses =
        validatePreviousCourses(request.getCourseId(), request.getPreviousCourseIds());
    validateNoPrerequisiteAndPreviousConflict(sanitizedPrereqs, sanitizedPreviousCourses);

    Integer credits = request.getCredits() != null ? request.getCredits() : course.getCredits();

    ProgramCourse programCourse =
        ProgramCourse.builder()
            .programVersionId(programVersionId)
            .courseId(request.getCourseId())
            .semester(request.getSemester())
            .credits(credits)
            .type(request.getType())
            .category(request.getCategory())
            .prerequisiteCourseIds(sanitizedPrereqs)
            .previousCourseIds(sanitizedPreviousCourses)
            .build();

    try {
      programCourse = programCourseRepository.save(programCourse);
    } catch (DuplicateKeyException ex) {
      log.warn(
          "Duplicate program course mapping for pvId={} courseId={}",
          programVersionId,
          request.getCourseId());
      throw conflict(request.getCourseId());
    }

    log.info(
        "Course {} assigned to ProgramVersion {} successfully",
        request.getCourseId(),
        programVersionId);
    AuditLogHelper.record(
        auditService,
        AuditAction.CREATE,
        "program_courses",
        programCourse.getId(),
        null,
        programCourse,
        null);
    return toEnrichedResponse(programCourse, course);
  }

  @Override
  public ProgramCourseResponse updateProgramCourse(
      String programVersionId, String courseId, ProgramCourseUpdateRequest request) {
    requireProgramVersion(programVersionId);
    ObjectIdUtils.requireValid(courseId, "courseId");

    ProgramCourse programCourse =
        programCourseRepository
            .findByProgramVersionIdAndCourseId(programVersionId, courseId)
            .orElseThrow(
                () ->
                    new ResourceNotFoundException(
                        "ProgramCourse", "courseId", courseId + " in PV " + programVersionId));

    List<String> sanitizedPrereqs =
        validatePrerequisites(courseId, request.getPrerequisiteCourseIds());
    List<String> sanitizedPreviousCourses =
        validatePreviousCourses(courseId, request.getPreviousCourseIds());
    validateNoPrerequisiteAndPreviousConflict(sanitizedPrereqs, sanitizedPreviousCourses);

    programCourse.setSemester(request.getSemester());
    programCourse.setCredits(request.getCredits());
    programCourse.setType(request.getType());
    programCourse.setCategory(request.getCategory());
    programCourse.setPrerequisiteCourseIds(sanitizedPrereqs);
    programCourse.setPreviousCourseIds(sanitizedPreviousCourses);

    programCourse = programCourseRepository.save(programCourse);
    Course course = courseRepository.findById(courseId).orElse(null);

    log.info("ProgramCourse mapping updated for pvId={} courseId={}", programVersionId, courseId);
    AuditLogHelper.record(
        auditService,
        AuditAction.UPDATE,
        "program_courses",
        programCourse.getId(),
        null,
        programCourse,
        null);
    return toEnrichedResponse(programCourse, course);
  }

  private ProgramCourseResponse toEnrichedResponse(ProgramCourse programCourse, Course course) {
    Set<String> relatedIds = new LinkedHashSet<>();
    if (programCourse.getPrerequisiteCourseIds() != null) {
      relatedIds.addAll(programCourse.getPrerequisiteCourseIds());
    }
    if (programCourse.getPreviousCourseIds() != null) {
      relatedIds.addAll(programCourse.getPreviousCourseIds());
    }
    Map<String, Course> relatedCoursesById =
        relatedIds.isEmpty()
            ? Map.of()
            : courseRepository.findAllById(relatedIds).stream()
                .collect(Collectors.toMap(Course::getId, Function.identity(), (a, b) -> a));
    return programCourseMapper.toResponse(programCourse, course, relatedCoursesById);
  }

  @Override
  public void removeCourseFromProgramVersion(String programVersionId, String courseId) {
    requireProgramVersion(programVersionId);
    ObjectIdUtils.requireValid(courseId, "courseId");

    if (!programCourseRepository.existsByProgramVersionIdAndCourseId(programVersionId, courseId)) {
      throw new ResourceNotFoundException(
          "ProgramCourse", "courseId", courseId + " in PV " + programVersionId);
    }

    programCourseRepository.deleteByProgramVersionIdAndCourseId(programVersionId, courseId);
    log.info("Course {} removed from ProgramVersion {}", courseId, programVersionId);
    AuditLogHelper.record(
        auditService,
        AuditAction.DELETE,
        "program_courses",
        programVersionId + ":" + courseId,
        null,
        null,
        null);
  }

  private void requireProgramVersion(String programVersionId) {
    ObjectIdUtils.requireValid(programVersionId, "programVersionId");
    if (!programVersionRepository.existsById(programVersionId)) {
      throw new BusinessRuleViolationException(
          "PROGRAM_VERSION_NOT_FOUND",
          "Phiên bản chương trình đào tạo không tồn tại: " + programVersionId);
    }
  }

  private List<String> validatePrerequisites(String courseId, List<String> prerequisiteCourseIds) {
    if (prerequisiteCourseIds == null || prerequisiteCourseIds.isEmpty()) {
      return new ArrayList<>();
    }

    List<String> distinctPrereqs = new ArrayList<>(new LinkedHashSet<>(prerequisiteCourseIds));

    for (String prereqId : distinctPrereqs) {
      ObjectIdUtils.requireValid(prereqId, "prerequisiteCourseId");

      if (prereqId.equals(courseId)) {
        throw new BusinessRuleViolationException(
            "PREREQUISITE_SELF_REFERENCE",
            "Học phần không thể là học phần tiên quyết của chính nó: " + prereqId);
      }

      if (!courseRepository.existsById(prereqId)) {
        throw new BusinessRuleViolationException(
            "PREREQUISITE_NOT_FOUND", "Học phần tiên quyết không tồn tại: " + prereqId);
      }
    }

    return distinctPrereqs;
  }

  private List<String> validatePreviousCourses(String courseId, List<String> previousCourseIds) {
    if (previousCourseIds == null || previousCourseIds.isEmpty()) {
      return new ArrayList<>();
    }

    List<String> distinctPrevious = new ArrayList<>(new LinkedHashSet<>(previousCourseIds));

    for (String prevId : distinctPrevious) {
      ObjectIdUtils.requireValid(prevId, "previousCourseId");

      if (prevId.equals(courseId)) {
        throw new BusinessRuleViolationException(
            "PREVIOUS_COURSE_SELF_REFERENCE",
            "Học phần không thể là học phần học trước của chính nó: " + prevId);
      }

      if (!courseRepository.existsById(prevId)) {
        throw new BusinessRuleViolationException(
            "PREVIOUS_COURSE_NOT_FOUND", "Học phần học trước không tồn tại: " + prevId);
      }
    }

    return distinctPrevious;
  }

  static void validateNoPrerequisiteAndPreviousConflict(
      List<String> prerequisiteCourseIds, List<String> previousCourseIds) {
    if (prerequisiteCourseIds == null || previousCourseIds == null) {
      return;
    }

    for (String prereqId : prerequisiteCourseIds) {
      if (previousCourseIds.contains(prereqId)) {
        throw new BusinessRuleViolationException(
            "PREREQUISITE_AND_PREVIOUS_CONFLICT",
            "Học phần không thể đồng thời vừa là học phần tiên quyết vừa là học phần học trước: "
                + prereqId);
      }
    }
  }

  @Override
  public AssessmentScoreTemplate generateTemplateCsv() {
    return programCourseImportHelper.generateTemplateCsv();
  }

  @Override
  public ProgramCourseCsvImportResponse importProgramCoursesCsv(
      String programVersionId, MultipartFile file) {
    return programCourseImportHelper.importProgramCoursesCsv(programVersionId, file);
  }

  private AppException conflict(String courseId) {
    return new AppException(
        ErrorCode.CONFLICT,
        HttpStatus.CONFLICT,
        "Học phần đã được gán vào phiên bản chương trình đào tạo: " + courseId);
  }
}
