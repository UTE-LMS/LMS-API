package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Course;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Faculty;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.document.User;
import com.hcmute.lms.lmsapi.dto.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.CsvImportResultResponse;
import com.hcmute.lms.lmsapi.dto.PageResponse;
import com.hcmute.lms.lmsapi.dto.SectionAssessmentsWorkspaceResponse;
import com.hcmute.lms.lmsapi.dto.SectionRequest;
import com.hcmute.lms.lmsapi.dto.SectionResponse;
import com.hcmute.lms.lmsapi.dto.SectionStatusUpdateRequest;
import com.hcmute.lms.lmsapi.dto.SectionUpdateRequest;
import com.hcmute.lms.lmsapi.dto.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.UserResponse;
import com.hcmute.lms.lmsapi.enums.AccessType;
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
import com.hcmute.lms.lmsapi.mapper.UserMapper;
import com.hcmute.lms.lmsapi.repository.CourseRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.FacultyRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.repository.TermRepository;
import com.hcmute.lms.lmsapi.repository.UserRepository;
import com.hcmute.lms.lmsapi.service.AssessmentService;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.service.CloService;
import com.hcmute.lms.lmsapi.service.CourseService;
import com.hcmute.lms.lmsapi.service.ScopeAuthorizationService;
import com.hcmute.lms.lmsapi.service.SectionService;
import com.hcmute.lms.lmsapi.service.SyllabusChapterService;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import com.hcmute.lms.lmsapi.util.PageableValidationUtils;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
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
  private final FacultyRepository facultyRepository;
  private final ScopeAuthorizationService scopeAuthorizationService;
  private final SectionMapper sectionMapper;
  private final UserMapper userMapper;
  private final SectionImportHelper sectionImportHelper;
  private final AssessmentService assessmentService;
  private final CloService cloService;
  private final SyllabusChapterService syllabusChapterService;
  private final CourseService courseService;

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
    String term = normalizeFilter(termId, "termId");
    String course = normalizeFilter(courseId, "courseId");
    String cleanAcademicYear =
        academicYear != null && !academicYear.isBlank() ? academicYear.trim() : null;
    Set<String> lecturerFilter = normalizeLecturerIds(lecturerIds);
    PageableValidationUtils.validate(page, size);

    if (!lecturerFilter.isEmpty()
        && principal != null
        && !principal.isAdmin()
        && !principal.isFacultyManager()) {
      boolean requestsOtherLecturer =
          lecturerFilter.stream().anyMatch(id -> !Objects.equals(principal.getId(), id));
      if (requestsOtherLecturer) {
        throw new AccessDeniedException(
            "Giảng viên chỉ được lọc danh sách lớp học phần của chính mình");
      }
    }

    List<CourseSection> candidates;
    if (term != null && course != null) {
      candidates = sectionRepository.findByTermIdAndCourseId(term, course);
    } else if (term != null) {
      candidates = sectionRepository.findByTermId(term);
    } else if (cleanAcademicYear != null) {
      List<String> yearTermIds =
          termRepository.findByAcademicYearOrderBySemesterAsc(cleanAcademicYear).stream()
              .map(Term::getId)
              .toList();
      if (yearTermIds.isEmpty()) {
        return PageResponse.slice(List.of(), page, size, this::toResponses);
      }
      candidates =
          course != null
              ? sectionRepository.findByTermIdInAndCourseId(yearTermIds, course)
              : sectionRepository.findByTermIdIn(yearTermIds);
    } else if (course != null) {
      candidates = sectionRepository.findByCourseId(course);
    } else if (!lecturerFilter.isEmpty()) {
      candidates = sectionRepository.findByLecturerIdsIn(lecturerFilter);
    } else {
      candidates = sectionRepository.findAll();
    }

    String keyword =
        search != null && !search.isBlank() ? search.trim().toLowerCase(Locale.ROOT) : null;

    // US-19/AC-4: chỉ trả về lớp mà người gọi được đọc (giảng viên: lớp mình) hoặc quản lý được
    List<CourseSection> visible =
        candidates.stream()
            .filter(
                s ->
                    scopeAuthorizationService.canAccessLoadedSection(principal, s, AccessType.READ)
                        || scopeAuthorizationService.canManageCourseSections(
                            principal, s.getCourseId()))
            .filter(
                s ->
                    lecturerFilter.isEmpty()
                        || (s.getLecturerIds() != null
                            && s.getLecturerIds().stream().anyMatch(lecturerFilter::contains)))
            .filter(
                s ->
                    keyword == null
                        || (s.getCode() != null
                            && s.getCode().toLowerCase(Locale.ROOT).contains(keyword)))
            .sorted(Comparator.comparing(CourseSection::getCode))
            .toList();
    return PageResponse.slice(visible, page, size, this::toResponses);
  }

  @Override
  public List<UserResponse> getActiveLecturers(String facultyId) {
    String cleanFacultyId = normalizeFilter(facultyId, "facultyId");
    List<User> lecturers =
        userRepository.findByRolesContainingAndStatus(Role.LECTURER, UserStatus.ACTIVE);
    List<User> sorted =
        lecturers.stream()
            .filter(u -> cleanFacultyId == null || Objects.equals(u.getFacultyId(), cleanFacultyId))
            .sorted(
                Comparator.comparing(
                        (User u) -> u.getFullName() != null ? u.getFullName() : "",
                        String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(
                        u -> u.getUsername() != null ? u.getUsername() : "",
                        String.CASE_INSENSITIVE_ORDER))
            .toList();
    Set<String> facultyIds =
        sorted.stream()
            .map(User::getFacultyId)
            .filter(id -> id != null && !id.isBlank())
            .collect(Collectors.toCollection(LinkedHashSet::new));
    Map<String, Faculty> facultyMap =
        facultyIds.isEmpty() || facultyRepository == null
            ? Map.of()
            : facultyRepository.findAllById(facultyIds).stream()
                .collect(Collectors.toMap(Faculty::getId, Function.identity(), (a, b) -> a));
    return userMapper.toResponseList(sorted, facultyMap);
  }

  @Override
  public SectionResponse getSection(String id) {
    CourseSection section = requireSection(id);
    return toResponse(section);
  }

  @Override
  public SectionAssessmentsWorkspaceResponse getAssessmentsWorkspace(
      String sectionId, UserPrincipal principal) {
    CourseSection section = requireSection(sectionId);
    String syllabusId = section.getSyllabusId();

    var assessments = assessmentService.getSectionAssessments(sectionId);
    // Khung mẫu thuộc phạm vi đề cương: không có READ trên đề cương thì trả rỗng, không chặn
    // workspace.
    var templates =
        syllabusId != null
                && !syllabusId.isBlank()
                && scopeAuthorizationService.canAccessSyllabus(
                    principal, syllabusId, AccessType.READ)
            ? assessmentService.getTemplates(syllabusId)
            : List.<com.hcmute.lms.lmsapi.dto.AssessmentResponse>of();
    var chapters =
        syllabusId != null && !syllabusId.isBlank()
            ? syllabusChapterService.getChapters(syllabusId)
            : List.<com.hcmute.lms.lmsapi.dto.SyllabusChapterResponse>of();
    var clos =
        syllabusId != null && !syllabusId.isBlank()
            ? cloService.getClos(syllabusId)
            : List.<com.hcmute.lms.lmsapi.dto.CloResponse>of();
    var course =
        section.getCourseId() != null && !section.getCourseId().isBlank()
            ? courseService.getCourseById(section.getCourseId())
            : null;

    return SectionAssessmentsWorkspaceResponse.builder()
        .section(toResponse(section))
        .assessments(assessments)
        .templates(templates)
        .chapters(chapters)
        .clos(clos)
        .course(course)
        .build();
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
    return toResponse(saved, validated.users());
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
      return toResponse(section);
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
    return toResponse(saved);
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

  private SectionResponse toResponse(CourseSection section) {
    return toResponse(section, loadLecturersById(List.of(section)));
  }

  private SectionResponse toResponse(CourseSection section, Map<String, User> lecturersById) {
    Map<String, Term> termsById =
        hasText(section.getTermId())
            ? termRepository
                .findById(section.getTermId())
                .map(t -> Map.of(t.getId(), t))
                .orElseGet(Map::of)
            : Map.of();
    Map<String, Course> coursesById =
        hasText(section.getCourseId())
            ? courseRepository
                .findById(section.getCourseId())
                .map(c -> Map.of(c.getId(), c))
                .orElseGet(Map::of)
            : Map.of();
    Map<String, Syllabus> syllabiById =
        hasText(section.getSyllabusId())
            ? syllabusRepository
                .findById(section.getSyllabusId())
                .map(s -> Map.of(s.getId(), s))
                .orElseGet(Map::of)
            : Map.of();
    return sectionMapper.toResponse(section, lecturersById, termsById, coursesById, syllabiById);
  }

  private List<SectionResponse> toResponses(List<CourseSection> sections) {
    if (sections == null || sections.isEmpty()) {
      return List.of();
    }
    Map<String, User> lecturersById = loadLecturersById(sections);
    Set<String> termIds =
        sections.stream()
            .map(CourseSection::getTermId)
            .filter(SectionServiceImpl::hasText)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    Set<String> courseIds =
        sections.stream()
            .map(CourseSection::getCourseId)
            .filter(SectionServiceImpl::hasText)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    Set<String> syllabusIds =
        sections.stream()
            .map(CourseSection::getSyllabusId)
            .filter(SectionServiceImpl::hasText)
            .collect(Collectors.toCollection(LinkedHashSet::new));

    Map<String, Term> termsById =
        termIds.isEmpty()
            ? Map.of()
            : termRepository.findAllById(termIds).stream()
                .collect(Collectors.toMap(Term::getId, Function.identity(), (a, b) -> a));
    Map<String, Course> coursesById =
        courseIds.isEmpty()
            ? Map.of()
            : courseRepository.findAllById(courseIds).stream()
                .collect(Collectors.toMap(Course::getId, Function.identity(), (a, b) -> a));
    Map<String, Syllabus> syllabiById =
        syllabusIds.isEmpty()
            ? Map.of()
            : syllabusRepository.findAllById(syllabusIds).stream()
                .collect(Collectors.toMap(Syllabus::getId, Function.identity(), (a, b) -> a));

    return sectionMapper.toResponseList(
        sections, lecturersById, termsById, coursesById, syllabiById);
  }

  private static boolean hasText(String value) {
    return value != null && !value.isBlank();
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

  private Map<String, User> loadLecturersById(List<CourseSection> sections) {
    Set<String> allIds = new LinkedHashSet<>();
    for (CourseSection section : sections) {
      if (section.getLecturerIds() != null) {
        for (String lecturerId : section.getLecturerIds()) {
          if (lecturerId != null && !lecturerId.isBlank()) {
            allIds.add(lecturerId);
          }
        }
      }
    }
    if (allIds.isEmpty()) {
      return Map.of();
    }
    return userRepository.findAllById(allIds).stream()
        .collect(Collectors.toMap(User::getId, Function.identity(), (first, second) -> first));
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

  private String normalizeFilter(String value, String fieldName) {
    if (value == null || value.isBlank()) {
      return null;
    }
    String trimmed = value.trim();
    ObjectIdUtils.requireValid(trimmed, fieldName);
    return trimmed;
  }

  private Set<String> normalizeLecturerIds(List<String> rawLecturerIds) {
    if (rawLecturerIds == null || rawLecturerIds.isEmpty()) {
      return Set.of();
    }
    Set<String> normalized = new LinkedHashSet<>();
    for (String entry : rawLecturerIds) {
      if (entry == null) {
        continue;
      }
      for (String part : entry.split(",", -1)) {
        String trimmed = part.trim();
        if (trimmed.isEmpty()) {
          continue;
        }
        ObjectIdUtils.requireValid(trimmed, "lecturerIds");
        normalized.add(trimmed);
      }
    }
    return normalized;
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
