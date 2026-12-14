package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Course;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Program;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.enums.AccessType;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.repository.CloPiLinkRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.CourseRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.ProgramRepository;
import com.hcmute.lms.lmsapi.repository.ProgramVersionRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Kiểm tra quyền phạm vi đối với tài nguyên danh mục đào tạo: chương trình, phiên bản CTĐT, học
 * phần, đề cương, CLO và liên kết CLO-PI.
 */
@Component
@RequiredArgsConstructor
public class CatalogScopeChecker {

  private final CourseSectionRepository courseSectionRepository;
  private final CourseRepository courseRepository;
  private final ProgramVersionRepository programVersionRepository;
  private final ProgramRepository programRepository;
  private final SyllabusRepository syllabusRepository;
  private final CloRepository cloRepository;
  private final CloPiLinkRepository cloPiLinkRepository;

  public boolean canAccessProgram(
      UserPrincipal principal, String programId, AccessType accessType) {
    if (principal == null || programId == null || programId.isBlank() || accessType == null) {
      return false;
    }
    if (principal.getRoles() == null || principal.getRoles().isEmpty()) {
      return false;
    }
    for (Role role : principal.getRoles()) {
      if (checkProgramRole(role, principal, programId)) {
        return true;
      }
    }
    return false;
  }

  public boolean canAccessProgramVersion(
      UserPrincipal principal, String programVersionId, AccessType accessType) {
    if (principal == null
        || programVersionId == null
        || programVersionId.isBlank()
        || accessType == null) {
      return false;
    }
    return programVersionRepository
        .findById(programVersionId.trim())
        .map(version -> canAccessProgram(principal, version.getProgramId(), accessType))
        .orElse(false);
  }

  public boolean canAccessCourse(UserPrincipal principal, String courseId, AccessType accessType) {
    if (principal == null || courseId == null || courseId.isBlank() || accessType == null) {
      return false;
    }
    if (principal.getRoles() == null || principal.getRoles().isEmpty()) {
      return false;
    }
    if (principal.isAdmin()) {
      return true;
    }
    Course course = courseRepository.findById(courseId.trim()).orElse(null);
    if (course == null) {
      return false;
    }
    for (Role role : principal.getRoles()) {
      if (checkCourseRole(role, principal, course, accessType)) {
        return true;
      }
    }
    return false;
  }

  public boolean canManageProgram(UserPrincipal principal, String programId) {
    return canManageFacultyResource(
        principal, programId, id -> programRepository.findById(id).map(Program::getFacultyId));
  }

  public boolean canManageCourse(UserPrincipal principal, String courseId) {
    return canManageFacultyResource(
        principal, courseId, id -> courseRepository.findById(id).map(Course::getFacultyId));
  }

  public boolean canManageSyllabus(UserPrincipal principal, String syllabusId) {
    if (syllabusId == null || syllabusId.isBlank()) {
      return false;
    }
    return syllabusRepository
        .findById(syllabusId.trim())
        .map(s -> canManageCourse(principal, s.getCourseId()))
        .orElse(false);
  }

  public boolean canEditCourseSyllabus(UserPrincipal principal, String courseId) {
    if (principal == null
        || courseId == null
        || courseId.isBlank()
        || principal.getRoles() == null
        || principal.getRoles().isEmpty()) {
      return false;
    }
    if (canManageCourse(principal, courseId)) {
      return true;
    }
    if (!Role.hasRole(principal.getRoles(), Role.LECTURER)) {
      return false;
    }
    return courseRepository
        .findById(courseId.trim())
        .map(course -> isAssignedCourseLecturer(course, principal.getId()))
        .orElse(false);
  }

  public boolean canEditSyllabus(UserPrincipal principal, String syllabusId) {
    if (syllabusId == null || syllabusId.isBlank()) {
      return false;
    }
    return syllabusRepository
        .findById(syllabusId.trim())
        .map(s -> canEditCourseSyllabus(principal, s.getCourseId()))
        .orElse(false);
  }

  public boolean canAccessSyllabus(
      UserPrincipal principal, String syllabusId, AccessType accessType) {
    if (syllabusId == null || syllabusId.isBlank() || accessType == null) {
      return false;
    }
    if (accessType == AccessType.WRITE) {
      return canEditSyllabus(principal, syllabusId);
    }
    return syllabusRepository
        .findById(syllabusId.trim())
        .map(syllabus -> canAccessCourse(principal, syllabus.getCourseId(), AccessType.READ))
        .orElse(false);
  }

  public boolean canAccessClo(UserPrincipal principal, String cloId, AccessType accessType) {
    if (cloId == null || cloId.isBlank()) {
      return false;
    }
    return cloRepository
        .findById(cloId.trim())
        .map(clo -> canAccessCourse(principal, clo.getCourseId(), accessType))
        .orElse(false);
  }

  public boolean canAccessCloPiLink(UserPrincipal principal, String linkId, AccessType accessType) {
    if (linkId == null || linkId.isBlank()) {
      return false;
    }
    return cloPiLinkRepository
        .findById(linkId.trim())
        .map(link -> canAccessProgramVersion(principal, link.getProgramVersionId(), accessType))
        .orElse(false);
  }

  static boolean isAssignedLecturer(CourseSection section, String userId) {
    return section != null
        && section.getLecturerIds() != null
        && userId != null
        && section.getLecturerIds().contains(userId);
  }

  private boolean canManageFacultyResource(
      UserPrincipal principal,
      String resourceId,
      Function<String, Optional<String>> facultyLookup) {
    if (principal == null
        || resourceId == null
        || resourceId.isBlank()
        || principal.getRoles() == null) {
      return false;
    }
    if (principal.isAdmin()) {
      return true;
    }
    if (!principal.isFacultyManager() || principal.getFacultyId() == null) {
      return false;
    }
    return facultyLookup
        .apply(resourceId.trim())
        .map(facultyId -> Objects.equals(facultyId, principal.getFacultyId()))
        .orElse(false);
  }

  private boolean checkCourseRole(
      Role role, UserPrincipal principal, Course course, AccessType accessType) {
    if (role == null) {
      return false;
    }
    return switch (role) {
      case ADMIN -> true;
      case DEAN, VICE_DEAN ->
          principal.getFacultyId() != null
              && Objects.equals(principal.getFacultyId(), course.getFacultyId());
      case LECTURER -> {
        if (isAssignedCourseLecturer(course, principal.getId())) {
          yield true;
        }
        yield accessType == AccessType.READ
            && courseSectionRepository.findByCourseId(course.getId()).stream()
                .anyMatch(s -> isAssignedLecturer(s, principal.getId()));
      }
    };
  }

  private boolean checkProgramRole(Role role, UserPrincipal principal, String programId) {
    if (role == null) {
      return false;
    }
    return switch (role) {
      case ADMIN -> true;
      case DEAN, VICE_DEAN ->
          principal.getFacultyId() != null
              && programRepository
                  .findById(programId.trim())
                  .map(p -> Objects.equals(p.getFacultyId(), principal.getFacultyId()))
                  .orElse(false);
      case LECTURER -> false;
    };
  }

  private boolean isAssignedCourseLecturer(Course course, String userId) {
    return course != null
        && course.getAssignedLecturerIds() != null
        && userId != null
        && course.getAssignedLecturerIds().contains(userId);
  }
}
