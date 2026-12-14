package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Course;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Faculty;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.document.User;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentResponse;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.auth.UserResponse;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.section.SectionAssessmentsWorkspaceResponse;
import com.hcmute.lms.lmsapi.dto.section.SectionResponse;
import com.hcmute.lms.lmsapi.dto.syllabus.CloResponse;
import com.hcmute.lms.lmsapi.dto.syllabus.SyllabusChapterResponse;
import com.hcmute.lms.lmsapi.enums.AccessType;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.enums.UserStatus;
import com.hcmute.lms.lmsapi.mapper.SectionMapper;
import com.hcmute.lms.lmsapi.mapper.UserMapper;
import com.hcmute.lms.lmsapi.repository.CourseRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.FacultyRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.repository.TermRepository;
import com.hcmute.lms.lmsapi.repository.UserRepository;
import com.hcmute.lms.lmsapi.service.AssessmentService;
import com.hcmute.lms.lmsapi.service.CloService;
import com.hcmute.lms.lmsapi.service.CourseService;
import com.hcmute.lms.lmsapi.service.ScopeAuthorizationService;
import com.hcmute.lms.lmsapi.service.SyllabusChapterService;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import com.hcmute.lms.lmsapi.util.PageableValidationUtils;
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
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/** Truy vấn, lọc phạm vi và lắp ráp DTO cho lớp học phần và workspace đánh giá. */
@Component
@RequiredArgsConstructor
class SectionQueryAssembler {

  private final CourseSectionRepository sectionRepository;
  private final CourseRepository courseRepository;
  private final SyllabusRepository syllabusRepository;
  private final TermRepository termRepository;
  private final UserRepository userRepository;
  private final FacultyRepository facultyRepository;
  private final ScopeAuthorizationService scopeAuthorizationService;
  private final SectionMapper sectionMapper;
  private final UserMapper userMapper;
  private final AssessmentService assessmentService;
  private final CloService cloService;
  private final SyllabusChapterService syllabusChapterService;
  private final CourseService courseService;

  PageResponse<SectionResponse> getSections(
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

  List<UserResponse> getActiveLecturers(String facultyId) {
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

  SectionAssessmentsWorkspaceResponse getAssessmentsWorkspace(
      CourseSection section, UserPrincipal principal) {
    String syllabusId = section.getSyllabusId();

    var assessments = assessmentService.getSectionAssessments(section.getId());
    // Khung mẫu thuộc phạm vi đề cương: không có READ trên đề cương thì trả rỗng, không chặn
    // workspace.
    var templates =
        syllabusId != null
                && !syllabusId.isBlank()
                && scopeAuthorizationService.canAccessSyllabus(
                    principal, syllabusId, AccessType.READ)
            ? assessmentService.getTemplates(syllabusId)
            : List.<AssessmentResponse>of();
    var chapters =
        syllabusId != null && !syllabusId.isBlank()
            ? syllabusChapterService.getChapters(syllabusId)
            : List.<SyllabusChapterResponse>of();
    var clos =
        syllabusId != null && !syllabusId.isBlank()
            ? cloService.getClos(syllabusId)
            : List.<CloResponse>of();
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

  SectionResponse toResponse(CourseSection section) {
    return toResponse(section, loadLecturersById(List.of(section)));
  }

  SectionResponse toResponse(CourseSection section, Map<String, User> lecturersById) {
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
            .filter(SectionQueryAssembler::hasText)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    Set<String> courseIds =
        sections.stream()
            .map(CourseSection::getCourseId)
            .filter(SectionQueryAssembler::hasText)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    Set<String> syllabusIds =
        sections.stream()
            .map(CourseSection::getSyllabusId)
            .filter(SectionQueryAssembler::hasText)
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
}
