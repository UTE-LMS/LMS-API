package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Enrollment;
import com.hcmute.lms.lmsapi.document.ProgramCourse;
import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.calculation.CalculationRunRequest;
import com.hcmute.lms.lmsapi.enums.AccessType;
import com.hcmute.lms.lmsapi.enums.CalculationScope;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.ProgramCourseRepository;
import com.hcmute.lms.lmsapi.repository.StudentRepository;
import com.hcmute.lms.lmsapi.service.ScopeAuthorizationService;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/** Helper xác định phạm vi lớp, kiểm tra phân quyền chạy tính toán và gom sinh viên theo CTĐT. */
@Component
@RequiredArgsConstructor
class CalculationScopeResolver {

  private final CourseSectionRepository courseSectionRepository;
  private final ProgramCourseRepository programCourseRepository;
  private final StudentRepository studentRepository;
  private final ScopeAuthorizationService scopeAuthorizationService;

  List<CourseSection> resolveSections(CalculationRunRequest request) {
    if (request.getScope() == CalculationScope.SECTION) {
      List<String> ids = CalculationServiceImpl.safeList(request.getSectionIds());
      if (ids.isEmpty()) {
        throw new BusinessRuleViolationException(
            "Phạm vi SECTION bắt buộc cung cấp danh sách sectionIds");
      }
      List<CourseSection> sections = courseSectionRepository.findAllById(ids);
      if (sections.size() != ids.size()) {
        throw new ResourceNotFoundException("Một hoặc nhiều lớp học phần không tồn tại");
      }
      return sections;
    }

    List<String> explicitIds = CalculationServiceImpl.safeList(request.getSectionIds());
    List<CourseSection> candidates;
    if (!explicitIds.isEmpty()) {
      candidates = courseSectionRepository.findAllById(explicitIds);
    } else if (CalculationServiceImpl.hasText(request.getProgramVersionId())) {
      List<String> courseIdsInPv =
          programCourseRepository
              .findByProgramVersionIdOrderBySemesterAscCourseIdAsc(
                  request.getProgramVersionId().trim())
              .stream()
              .map(ProgramCourse::getCourseId)
              .filter(Objects::nonNull)
              .distinct()
              .toList();
      candidates =
          courseIdsInPv.isEmpty()
              ? List.of()
              : courseSectionRepository.findByCourseIdIn(courseIdsInPv);
    } else {
      candidates = courseSectionRepository.findAll();
    }

    Set<String> courseFilter =
        new LinkedHashSet<>(CalculationServiceImpl.safeList(request.getCourseIds()));
    return candidates.stream()
        .filter(s -> request.getTermId() == null || request.getTermId().equals(s.getTermId()))
        .filter(s -> courseFilter.isEmpty() || courseFilter.contains(s.getCourseId()))
        .toList();
  }

  void verifyCurrentUserScopeAccess(
      CalculationRunRequest request, List<CourseSection> sections, UserPrincipal principal) {
    if (principal == null || principal.getRoles() == null || principal.getRoles().isEmpty()) {
      return;
    }
    if (principal.isAdmin()) {
      return;
    }

    boolean isPm = principal.isFacultyManager();
    boolean isLecturer = Role.hasRole(principal.getRoles(), Role.LECTURER);

    if (isLecturer && !isPm) {
      if (request.getScope() != CalculationScope.SECTION) {
        throw new AccessDeniedException(
            "Giảng viên chỉ có quyền kích hoạt tính toán phạm vi lớp học phần (SECTION)");
      }
      if (CalculationServiceImpl.hasText(request.getProgramVersionId())) {
        throw new AccessDeniedException(
            "Giảng viên không được chỉ định phiên bản CTĐT khi tính toán");
      }
      for (CourseSection section : sections) {
        if (!scopeAuthorizationService.canAccessLoadedSection(principal, section, AccessType.WRITE)
            && !scopeAuthorizationService.canAccessLoadedSection(
                principal, section, AccessType.READ)) {
          throw new AccessDeniedException(
              "Giảng viên không phụ trách lớp học phần: " + section.getCode());
        }
      }
      return;
    }

    if (isPm) {
      if (principal.getFacultyId() == null) {
        throw new AccessDeniedException("Tài khoản Quản lý CTĐT chưa được gán Khoa");
      }
      if (request.getScope() == CalculationScope.SECTION) {
        for (CourseSection section : sections) {
          if (!scopeAuthorizationService.canAccessLoadedSection(
              principal, section, AccessType.READ)) {
            throw new AccessDeniedException(
                "Không có quyền chạy tính toán trên lớp: " + section.getCode());
          }
        }
        if (CalculationServiceImpl.hasText(request.getProgramVersionId())
            && !scopeAuthorizationService.canAccessProgramVersion(
                principal, request.getProgramVersionId(), AccessType.READ)) {
          throw new AccessDeniedException("Không có quyền truy cập phiên bản CTĐT này");
        }
      } else {
        if (!CalculationServiceImpl.hasText(request.getProgramVersionId())) {
          throw new BusinessRuleViolationException(
              "Phạm vi " + request.getScope() + " bắt buộc chỉ định programVersionId");
        }
        if (!scopeAuthorizationService.canAccessProgramVersion(
            principal, request.getProgramVersionId(), AccessType.READ)) {
          throw new AccessDeniedException(
              "Không có quyền kích hoạt tính toán cho phiên bản CTĐT này");
        }
      }
    }
  }

  Map<String, Set<String>> groupStudentIdsByProgramVersion(
      Set<String> cohortStudentIds, String requestedProgramVersionId) {
    if (cohortStudentIds == null || cohortStudentIds.isEmpty()) {
      return Map.of();
    }
    Map<String, Student> studentsById = new HashMap<>();
    for (Student student : studentRepository.findAllById(cohortStudentIds)) {
      if (student.getId() != null) {
        studentsById.put(student.getId(), student);
      }
    }
    Map<String, Set<String>> grouped = new LinkedHashMap<>();
    for (String studentId : cohortStudentIds) {
      String pvId =
          studentsById.containsKey(studentId)
              ? studentsById.get(studentId).getProgramVersionId()
              : null;
      if (pvId == null || pvId.isBlank()) {
        continue;
      }
      if (requestedProgramVersionId != null
          && !requestedProgramVersionId.isBlank()
          && !pvId.equals(requestedProgramVersionId.trim())) {
        continue;
      }
      grouped.computeIfAbsent(pvId, k -> new LinkedHashSet<>()).add(studentId);
    }
    return grouped;
  }

  String resolveProgramVersionId(CalculationRunRequest request) {
    if (request.getProgramVersionId() != null && !request.getProgramVersionId().isBlank()) {
      return request.getProgramVersionId();
    }
    return null;
  }

  List<Enrollment> filterEnrollmentsByCohort(List<Enrollment> enrollments, List<String> cohorts) {
    if (enrollments == null || enrollments.isEmpty() || cohorts == null || cohorts.isEmpty()) {
      return enrollments != null ? enrollments : List.of();
    }
    Set<String> cohortSet = new LinkedHashSet<>(cohorts);
    List<String> studentIds =
        enrollments.stream()
            .map(Enrollment::getStudentId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
    if (studentIds.isEmpty()) {
      return List.of();
    }
    Map<String, Student> students =
        studentRepository.findAllById(studentIds).stream()
            .collect(Collectors.toMap(Student::getId, s -> s));
    return enrollments.stream()
        .filter(
            e -> {
              Student s = students.get(e.getStudentId());
              return s != null && s.getCohort() != null && cohortSet.contains(s.getCohort());
            })
        .toList();
  }

  String buildLockKey(
      CalculationRunRequest request, String programVersionId, List<CourseSection> sections) {
    List<String> secIds =
        sections.stream().map(CourseSection::getId).sorted(Comparator.naturalOrder()).toList();
    List<String> cohorts =
        CalculationServiceImpl.safeList(request.getCohorts()).stream().sorted().toList();
    return request.getScope().name()
        + ":"
        + (programVersionId != null ? programVersionId : "NONE")
        + ":"
        + String.join(",", secIds)
        + ":"
        + String.join(",", cohorts)
        + ":"
        + (request.getTermId() != null ? request.getTermId() : "NONE");
  }
}
