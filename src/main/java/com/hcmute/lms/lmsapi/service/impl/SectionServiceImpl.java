package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Course;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.document.User;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.auth.UserResponse;
import com.hcmute.lms.lmsapi.dto.common.CsvImportResultResponse;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.section.SectionAssessmentsWorkspaceResponse;
import com.hcmute.lms.lmsapi.dto.section.SectionRequest;
import com.hcmute.lms.lmsapi.dto.section.SectionResponse;
import com.hcmute.lms.lmsapi.dto.section.SectionStatusUpdateRequest;
import com.hcmute.lms.lmsapi.dto.section.SectionUpdateRequest;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.enums.SectionStatus;
import com.hcmute.lms.lmsapi.enums.SyllabusStatus;
import com.hcmute.lms.lmsapi.enums.TermStatus;
import com.hcmute.lms.lmsapi.enums.UserStatus;
import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ErrorCode;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.mapper.SectionMapper;
import com.hcmute.lms.lmsapi.repository.CourseRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.repository.TermRepository;
import com.hcmute.lms.lmsapi.repository.UserRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.service.SectionService;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
public class SectionServiceImpl implements SectionService {

  private final CourseSectionRepository sectionRepository;
  private final CourseRepository courseRepository;
  private final SyllabusRepository syllabusRepository;
  private final TermRepository termRepository;
  private final UserRepository userRepository;
  private final SectionMapper sectionMapper;
  private final SectionImportHelper sectionImportHelper;
  private final SectionQueryAssembler queryAssembler;

  @Autowired(required = false)
  private AuditService auditService;

  @Override
  public PageResponse<SectionResponse> getSections(
      UserPrincipal principal,
      String academicYear,
      String termId,
      String courseId,
      List<String> lecturerIds,
      String search,
      int page,
      int size) {
    return queryAssembler.getSections(
        principal, academicYear, termId, courseId, lecturerIds, search, page, size);
  }

  @Override
  public List<UserResponse> getActiveLecturers(String facultyId) {
    return queryAssembler.getActiveLecturers(facultyId);
  }

  @Override
  public SectionResponse getSection(String id) {
    CourseSection section = requireSection(id);
    return queryAssembler.toResponse(section);
  }

  @Override
  public SectionAssessmentsWorkspaceResponse getAssessmentsWorkspace(
      String sectionId, UserPrincipal principal) {
    CourseSection section = requireSection(sectionId);
    return queryAssembler.getAssessmentsWorkspace(section, principal);
  }

  @Override
  public SectionResponse createSection(SectionRequest request) {
    String code = request.getCode().trim();
    if (sectionRepository.existsByCode(code)) {
      throw conflict(String.format("Mã lớp học phần [%s] đã tồn tại trong hệ thống", code));
    }

    // US-19/AC-2: mọi tham chiếu trong body phải tồn tại và nhất quán, sai thì 422
    Course course =
        courseRepository
            .findById(request.getCourseId())
            .orElseThrow(
                () ->
                    new BusinessRuleViolationException(
                        "Học phần không tồn tại: " + request.getCourseId()));
    Syllabus syllabus = validateSyllabus(request.getSyllabusId(), request.getCourseId());
    Term term = validateTermOpen(request.getTermId());
    ValidatedLecturers validated = validateLecturers(request.getLecturerIds());

    CourseSection section = sectionMapper.toDocument(request, validated.ids());
    try {
      CourseSection saved = sectionRepository.save(section);
      log.info("Mở lớp học phần id=[{}] mã [{}]", saved.getId(), saved.getCode());
      AuditLogHelper.record(
          auditService, AuditAction.CREATE, "course_sections", saved.getId(), null, saved, null);
      return sectionMapper.toResponse(
          saved,
          validated.users(),
          Map.of(term.getId(), term),
          Map.of(course.getId(), course),
          Map.of(syllabus.getId(), syllabus));
    } catch (DuplicateKeyException ex) {
      throw conflict(String.format("Mã lớp học phần [%s] đã tồn tại trong hệ thống", code));
    }
  }

  @Override
  public SectionResponse updateLecturers(String id, SectionUpdateRequest request) {
    CourseSection section = requireSection(id);
    ValidatedLecturers validated = validateLecturers(request.getLecturerIds());
    section.setLecturerIds(validated.ids());
    CourseSection saved = sectionRepository.save(section);
    log.info("Cập nhật giảng viên phụ trách lớp id=[{}] mã [{}]", saved.getId(), saved.getCode());
    AuditLogHelper.record(
        auditService, AuditAction.UPDATE, "course_sections", saved.getId(), null, saved, null);
    return queryAssembler.toResponse(saved, validated.users());
  }

  @Override
  public SectionResponse updateStatus(
      String id, SectionStatusUpdateRequest request, String actorUsername) {
    return updateStatus(id, request, actorUsername, true);
  }

  @Override
  public SectionResponse updateStatus(
      String id,
      SectionStatusUpdateRequest request,
      String actorUsername,
      boolean canReopenLocked) {
    CourseSection section = requireSection(id);
    SectionStatus current = section.getStatus();
    SectionStatus target = request.getStatus();

    if (current == target) {
      return queryAssembler.toResponse(section);
    }

    if (current == SectionStatus.LOCKED) {
      if (!canReopenLocked) {
        throw new AccessDeniedException(
            "Giảng viên không có quyền mở lại lớp học phần đã khóa sổ điểm (LOCKED); vui lòng liên hệ Trưởng/Phó khoa");
      }
      // Mở lại lớp đã khóa sổ điểm phải có lý do giải trình (cùng quy tắc US-18/AC-3 của học kỳ)
      if (request.getReason() == null || request.getReason().isBlank()) {
        throw new BusinessRuleViolationException(
            "Cần nêu rõ lý do giải trình khi mở lại lớp học phần đã khóa sổ điểm");
      }
    }

    section.setStatus(target);
    CourseSection saved = sectionRepository.save(section);
    log.info(
        "Chuyển trạng thái lớp id=[{}] từ [{}] sang [{}] bởi user=[{}] lý do=[{}]",
        saved.getId(),
        current,
        target,
        actorUsername,
        request.getReason());
    AuditLogHelper.record(
        auditService,
        AuditAction.STATUS_CHANGE,
        "course_sections",
        saved.getId(),
        Map.of("status", current),
        Map.of("status", target),
        request.getReason());
    return queryAssembler.toResponse(saved);
  }

  private Syllabus validateSyllabus(String syllabusId, String courseId) {
    Syllabus syllabus =
        syllabusRepository
            .findById(syllabusId)
            .orElseThrow(
                () -> new BusinessRuleViolationException("Đề cương không tồn tại: " + syllabusId));
    if (!courseId.equals(syllabus.getCourseId())) {
      throw new BusinessRuleViolationException(
          "Đề cương [" + syllabusId + "] không thuộc học phần [" + courseId + "]");
    }
    // [ĐỀ XUẤT] plan F05a §4 quy tắc 3: chỉ mở lớp trên đề cương đã chốt
    if (syllabus.getStatus() != SyllabusStatus.CONFIRMED) {
      throw new BusinessRuleViolationException(
          "Chỉ được mở lớp trên đề cương đã chốt (CONFIRMED), đề cương hiện ở trạng thái "
              + syllabus.getStatus());
    }
    return syllabus;
  }

  private Term validateTermOpen(String termId) {
    Term term =
        termRepository
            .findById(termId)
            .orElseThrow(
                () -> new BusinessRuleViolationException("Học kỳ không tồn tại: " + termId));
    if (term.getStatus() != TermStatus.OPEN) {
      throw new BusinessRuleViolationException(
          String.format(
              "Không thể mở lớp trong học kỳ [%s] vì học kỳ đang ở trạng thái %s",
              term.getCode(), term.getStatus()));
    }
    return term;
  }

  /** Mỗi ID phải là người dùng ACTIVE có vai trò LECTURER; trả về danh sách đã khử trùng lặp. */
  private ValidatedLecturers validateLecturers(List<String> requestedIds) {
    List<String> distinctIds = new ArrayList<>(new LinkedHashSet<>(requestedIds));
    Map<String, User> found =
        userRepository.findAllById(distinctIds).stream()
            .collect(Collectors.toMap(User::getId, Function.identity(), (a, b) -> a));

    for (String lecturerId : distinctIds) {
      User user = found.get(lecturerId);
      if (user == null) {
        throw new BusinessRuleViolationException("Giảng viên không tồn tại: " + lecturerId);
      }
      if (user.getStatus() != UserStatus.ACTIVE) {
        throw new BusinessRuleViolationException(
            "Giảng viên [" + user.getUsername() + "] không ở trạng thái ACTIVE");
      }
      if (!hasLecturerRole(user)) {
        throw new BusinessRuleViolationException(
            "Người dùng [" + user.getUsername() + "] không có vai trò LECTURER");
      }
    }
    return new ValidatedLecturers(distinctIds, found);
  }

  private record ValidatedLecturers(List<String> ids, Map<String, User> users) {}

  static boolean hasLecturerRole(User user) {
    return user.getRoles() != null && user.getRoles().contains(Role.LECTURER);
  }

  private CourseSection requireSection(String id) {
    ObjectIdUtils.requireValid(id, "sectionId");
    return sectionRepository
        .findById(id)
        .orElseThrow(() -> new ResourceNotFoundException("Lớp học phần không tồn tại: " + id));
  }

  private AppException conflict(String message) {
    return new AppException(ErrorCode.CONFLICT, HttpStatus.CONFLICT, message);
  }

  @Override
  public AssessmentScoreTemplate generateTemplateCsv() {
    return sectionImportHelper.generateTemplateCsv();
  }

  @Override
  public CsvImportResultResponse importSections(MultipartFile file, UserPrincipal principal) {
    return sectionImportHelper.importSections(file, principal);
  }
}
