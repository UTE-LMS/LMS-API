package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Course;
import com.hcmute.lms.lmsapi.document.ProgramCourse;
import com.hcmute.lms.lmsapi.document.User;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.syllabus.CourseImportResultResponse;
import com.hcmute.lms.lmsapi.dto.syllabus.CourseRequest;
import com.hcmute.lms.lmsapi.dto.syllabus.CourseResponse;
import com.hcmute.lms.lmsapi.dto.syllabus.CourseUpdateRequest;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.ProgramVersionStatus;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.enums.UserStatus;
import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ErrorCode;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.mapper.CourseMapper;
import com.hcmute.lms.lmsapi.repository.CourseRepository;
import com.hcmute.lms.lmsapi.repository.FacultyRepository;
import com.hcmute.lms.lmsapi.repository.ProgramCourseRepository;
import com.hcmute.lms.lmsapi.repository.ProgramVersionRepository;
import com.hcmute.lms.lmsapi.repository.UserRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.service.CourseService;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import com.hcmute.lms.lmsapi.util.PageableValidationUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.types.ObjectId;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
public class CourseServiceImpl implements CourseService {

  private final CourseRepository courseRepository;
  private final FacultyRepository facultyRepository;
  private final ProgramCourseRepository programCourseRepository;
  private final ProgramVersionRepository programVersionRepository;
  private final CourseMapper courseMapper;
  private final MongoTemplate mongoTemplate;
  private final CourseImportHelper courseImportHelper;

  @Autowired(required = false)
  private AuditService auditService;

  @Autowired(required = false)
  private UserRepository userRepository;

  @Override
  public PageResponse<CourseResponse> getCourses(
      int page, int size, String search, String facultyId) {
    return getCourses(page, size, search, facultyId, null);
  }

  @Override
  public PageResponse<CourseResponse> getCourses(
      int page, int size, String search, String facultyId, Boolean isActive) {
    PageableValidationUtils.validate(page, size);
    Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "code"));
    boolean hasSearch = search != null && !search.isBlank();
    boolean hasFaculty = facultyId != null && !facultyId.isBlank();

    if (isActive == null) {
      Page<Course> coursePage;
      if (hasFaculty) {
        String cleanFacultyId = facultyId.trim();
        ObjectIdUtils.requireValid(cleanFacultyId, "facultyId");
        if (hasSearch) {
          String query = search.trim();
          coursePage =
              courseRepository
                  .findByFacultyIdAndNameContainingIgnoreCaseOrFacultyIdAndCodeContainingIgnoreCase(
                      cleanFacultyId, query, cleanFacultyId, query, pageable);
        } else {
          coursePage = courseRepository.findByFacultyId(cleanFacultyId, pageable);
        }
      } else if (hasSearch) {
        String query = search.trim();
        coursePage =
            courseRepository.findByNameContainingIgnoreCaseOrCodeContainingIgnoreCase(
                query, query, pageable);
      } else {
        coursePage = courseRepository.findAll(pageable);
      }
      List<CourseResponse> content = courseMapper.toResponseList(coursePage.getContent());
      return PageResponse.of(
          content, coursePage.getNumber(), coursePage.getSize(), coursePage.getTotalElements());
    }

    List<Criteria> criteriaList = new ArrayList<>();
    criteriaList.add(Criteria.where("isActive").is(isActive));
    if (hasFaculty) {
      String cleanFacultyId = facultyId.trim();
      ObjectIdUtils.requireValid(cleanFacultyId, "facultyId");
      criteriaList.add(Criteria.where("facultyId").is(new ObjectId(cleanFacultyId)));
    }
    if (hasSearch) {
      String regex = Pattern.quote(search.trim());
      criteriaList.add(
          new Criteria()
              .orOperator(
                  Criteria.where("name").regex(regex, "i"),
                  Criteria.where("code").regex(regex, "i")));
    }

    Query query = new Query(new Criteria().andOperator(criteriaList.toArray(Criteria[]::new)));
    long total = mongoTemplate.count(Query.of(query).limit(-1).skip(-1), Course.class);
    query.with(pageable);
    List<Course> courses = mongoTemplate.find(query, Course.class);
    return PageResponse.of(
        courseMapper.toResponseList(courses),
        pageable.getPageNumber(),
        pageable.getPageSize(),
        total);
  }

  @Override
  public CourseResponse getCourseById(String id) {
    ObjectIdUtils.requireValid(id, "id");
    Course course =
        courseRepository
            .findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Course", "id", id));
    return courseMapper.toResponse(course);
  }

  @Override
  public CourseResponse createCourse(CourseRequest request) {
    return createCourse(request, null);
  }

  @Override
  public CourseResponse createCourse(CourseRequest request, UserPrincipal principal) {
    if (principal != null && !principal.isAdmin()) {
      if (principal.getFacultyId() == null) {
        throw new AccessDeniedException("Tài khoản quản lý Khoa chưa được gán vào Khoa nào");
      }
      if (request.getFacultyId() == null) {
        request.setFacultyId(principal.getFacultyId());
      }
    }
    String code = request.getCode().trim();
    if (courseRepository.existsByCode(code)) {
      throw conflict(code);
    }

    String facultyId = request.getFacultyId() != null ? request.getFacultyId().trim() : null;
    if (facultyId != null && !facultyId.isEmpty()) {
      validateActiveFaculty(facultyId);
    } else {
      facultyId = null;
    }

    Course course =
        Course.builder()
            .facultyId(facultyId)
            .code(code)
            .name(request.getName().trim())
            .credits(request.getCredits())
            .isActive(true)
            .extra(request.getExtra())
            .build();

    try {
      course = courseRepository.save(course);
    } catch (DuplicateKeyException ex) {
      log.warn("Duplicate course code on create: {}", code);
      throw conflict(code);
    }

    log.info("Course created successfully: id={}, code={}", course.getId(), course.getCode());
    AuditLogHelper.record(
        auditService, AuditAction.CREATE, "courses", course.getId(), null, course, null);
    return courseMapper.toResponse(course);
  }

  @Override
  public CourseResponse updateCourse(String id, CourseUpdateRequest request) {
    return updateCourse(id, request, null);
  }

  @Override
  public CourseResponse updateCourse(
      String id, CourseUpdateRequest request, UserPrincipal principal) {
    ObjectIdUtils.requireValid(id, "id");
    Course course =
        courseRepository
            .findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Course", "id", id));

    if (principal != null
        && !principal.isAdmin()
        && request.getFacultyId() != null
        && !request.getFacultyId().equals(course.getFacultyId())) {
      throw new AccessDeniedException(
          "Quản lý Khoa không có quyền chuyển Khoa chủ quản của học phần");
    }

    String newName = request.getName().trim();
    boolean coreContentChanged =
        !newName.equals(course.getName())
            || !java.util.Objects.equals(request.getCredits(), course.getCredits());
    if (coreContentChanged && isCourseInPublishedProgramVersions(id)) {
      throw new BusinessRuleViolationException(
          "COURSE_LOCKED_BY_PROGRAM_VERSION",
          "Không thể thay đổi tên hoặc số tín chỉ của học phần đã thuộc phiên bản CTĐT đã ban hành (ACTIVE/ARCHIVED).");
    }

    if (Boolean.FALSE.equals(request.getIsActive()) && course.isActive()) {
      ensureCourseNotInActiveProgramVersions(id);
      course.setActive(false);
    } else if (Boolean.TRUE.equals(request.getIsActive())) {
      course.setActive(true);
    }
    if (request.getFacultyId() != null && !request.getFacultyId().isBlank()) {
      String newFacultyId = request.getFacultyId().trim();
      validateActiveFaculty(newFacultyId);
      course.setFacultyId(newFacultyId);
    }

    course.setName(newName);
    course.setCredits(request.getCredits());
    course.setExtra(request.getExtra());

    course = courseRepository.save(course);
    log.info("Course updated successfully: id={}, code={}", course.getId(), course.getCode());
    AuditLogHelper.record(
        auditService, AuditAction.UPDATE, "courses", course.getId(), null, course, null);
    return courseMapper.toResponse(course);
  }

  @Override
  public void deleteCourse(String id) {
    ObjectIdUtils.requireValid(id, "id");
    if (!courseRepository.existsById(id)) {
      throw new ResourceNotFoundException("Course", "id", id);
    }

    ensureCourseNotInActiveProgramVersions(id);
    if (programCourseRepository.existsByCourseId(id)) {
      throw new BusinessRuleViolationException(
          "COURSE_IN_USE", "Không thể xóa học phần đang được gán vào chương trình đào tạo: " + id);
    }

    courseRepository.deleteById(id);
    log.info("Course deleted successfully: id={}", id);
    AuditLogHelper.record(auditService, AuditAction.DELETE, "courses", id, null, null, null);
  }

  @Override
  public CourseResponse updateSyllabusLecturers(String id, List<String> lecturerIds) {
    ObjectIdUtils.requireValid(id, "id");
    Course course =
        courseRepository
            .findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Course", "id", id));

    List<String> normalizedIds = new ArrayList<>();
    if (lecturerIds != null) {
      for (String rawId : lecturerIds) {
        if (rawId == null || rawId.isBlank()) {
          continue;
        }
        String cleanId = rawId.trim();
        ObjectIdUtils.requireValid(cleanId, "lecturerId");
        if (!normalizedIds.contains(cleanId)) {
          normalizedIds.add(cleanId);
        }
      }
    }

    if (!normalizedIds.isEmpty() && userRepository != null) {
      List<User> users = new ArrayList<>(userRepository.findAllById(normalizedIds));
      Map<String, User> userById = new HashMap<>();
      for (User u : users) {
        userById.put(u.getId(), u);
      }
      for (String lecturerId : normalizedIds) {
        User u = userById.get(lecturerId);
        if (u == null) {
          throw new ResourceNotFoundException("Không tìm thấy giảng viên: " + lecturerId);
        }
        if (u.getStatus() != UserStatus.ACTIVE) {
          throw new BusinessRuleViolationException(
              "USER_NOT_ACTIVE", "Tài khoản giảng viên đang bị khóa: " + u.getUsername());
        }
        if (!Role.hasRole(u.getRoles(), Role.LECTURER)) {
          throw new BusinessRuleViolationException(
              "USER_NOT_LECTURER",
              "Người dùng [" + u.getUsername() + "] không có vai trò LECTURER");
        }
        if (course.getFacultyId() != null
            && !course.getFacultyId().isBlank()
            && !Objects.equals(u.getFacultyId(), course.getFacultyId())) {
          throw new BusinessRuleViolationException(
              "LECTURER_FACULTY_MISMATCH",
              "Giảng viên ["
                  + u.getUsername()
                  + "] không thuộc cùng Khoa quản lý học phần ["
                  + course.getCode()
                  + "]");
        }
      }
    }

    List<String> previous =
        course.getAssignedLecturerIds() != null
            ? List.copyOf(course.getAssignedLecturerIds())
            : List.of();
    course.setAssignedLecturerIds(normalizedIds);
    course = courseRepository.save(course);
    log.info(
        "Cập nhật danh sách giảng viên biên soạn đề cương cho học phần id=[{}]: count=[{}]",
        id,
        normalizedIds.size());
    AuditLogHelper.record(
        auditService,
        AuditAction.UPDATE,
        "courses",
        course.getId(),
        Map.of(
            "facultyId",
            course.getFacultyId() != null ? course.getFacultyId() : "",
            "assignedLecturerIds",
            previous),
        Map.of(
            "facultyId",
            course.getFacultyId() != null ? course.getFacultyId() : "",
            "assignedLecturerIds",
            normalizedIds),
        "Chỉ định giảng viên biên soạn đề cương");
    return courseMapper.toResponse(course);
  }

  private void ensureCourseNotInActiveProgramVersions(String courseId) {
    List<ProgramCourse> links = programCourseRepository.findByCourseId(courseId);
    if (links.isEmpty()) {
      return;
    }
    Set<String> pvIds =
        links.stream().map(ProgramCourse::getProgramVersionId).collect(Collectors.toSet());
    if (programVersionRepository.existsByIdInAndStatus(pvIds, ProgramVersionStatus.ACTIVE)) {
      throw new BusinessRuleViolationException(
          "COURSE_IN_USE_IN_ACTIVE_PROGRAM_VERSION",
          "Học phần hiện đang được sử dụng trong phiên bản CTĐT đang ACTIVE. Vui lòng khóa phiên bản CTĐT liên quan trước khi vô hiệu hóa hoặc xóa học phần.");
    }
  }

  private boolean isCourseInPublishedProgramVersions(String courseId) {
    List<ProgramCourse> links = programCourseRepository.findByCourseId(courseId);
    if (links.isEmpty()) {
      return false;
    }
    Set<String> pvIds =
        links.stream().map(ProgramCourse::getProgramVersionId).collect(Collectors.toSet());
    return programVersionRepository.existsByIdInAndStatusIn(
        pvIds, List.of(ProgramVersionStatus.ACTIVE, ProgramVersionStatus.ARCHIVED));
  }

  private void validateActiveFaculty(String facultyId) {
    CourseImportHelper.requireActiveFaculty(facultyRepository, facultyId);
  }

  private AppException conflict(String code) {
    return new AppException(
        ErrorCode.CONFLICT, HttpStatus.CONFLICT, "Mã học phần đã tồn tại: " + code);
  }

  @Override
  public AssessmentScoreTemplate generateTemplateCsv() {
    return courseImportHelper.generateTemplateCsv();
  }

  @Override
  public CourseImportResultResponse importCourses(
      MultipartFile file, String facultyId, boolean allowRowFacultyCode) {
    return courseImportHelper.importCourses(file, facultyId, allowRowFacultyCode);
  }

  @Override
  public CourseImportResultResponse importCourses(
      MultipartFile file, String facultyId, UserPrincipal principal) {
    boolean isAdmin = principal != null && principal.isAdmin();
    String effectiveFacultyId = facultyId;
    if (principal != null && !isAdmin) {
      if (principal.getFacultyId() == null) {
        throw new AccessDeniedException("Tài khoản quản lý Khoa chưa được gán vào Khoa nào");
      }
      if (effectiveFacultyId == null) {
        effectiveFacultyId = principal.getFacultyId();
      }
    }
    return courseImportHelper.importCourses(file, effectiveFacultyId, isAdmin);
  }
}
