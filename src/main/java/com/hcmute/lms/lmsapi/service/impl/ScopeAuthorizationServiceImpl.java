package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.Course;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Report;
import com.hcmute.lms.lmsapi.dto.UserPrincipal;
import com.hcmute.lms.lmsapi.enums.AccessType;
import com.hcmute.lms.lmsapi.enums.AssessmentScope;
import com.hcmute.lms.lmsapi.enums.CalculationScope;
import com.hcmute.lms.lmsapi.enums.ReportType;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CalculationRunRepository;
import com.hcmute.lms.lmsapi.repository.CloPiLinkRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.CourseRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.EnrollmentRepository;
import com.hcmute.lms.lmsapi.repository.ImportBatchRepository;
import com.hcmute.lms.lmsapi.repository.ProgramCourseRepository;
import com.hcmute.lms.lmsapi.repository.ProgramRepository;
import com.hcmute.lms.lmsapi.repository.ProgramVersionRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.service.ScopeAuthorizationService;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Hiện thực dịch vụ phân quyền phạm vi truy cập tài nguyên theo ma trận {@code doc/phan-quyen.md}
 * (4 vai trò ADMIN, DEAN, VICE_DEAN, LECTURER; ADR 0017). Áp dụng nguyên lý fail-closed và phép HỢP
 * (UNION) khi một tài khoản giữ nhiều vai trò.
 */
@Slf4j
@Service("scopeAuthorizationService")
@RequiredArgsConstructor
public class ScopeAuthorizationServiceImpl implements ScopeAuthorizationService {

  private final CourseSectionRepository courseSectionRepository;
  private final CourseRepository courseRepository;
  private final ProgramVersionRepository programVersionRepository;
  private final ProgramRepository programRepository;
  private final ProgramCourseRepository programCourseRepository;
  private final SyllabusRepository syllabusRepository;
  private final CloRepository cloRepository;
  private final CloPiLinkRepository cloPiLinkRepository;
  private final EnrollmentRepository enrollmentRepository;
  private final AssessmentRepository assessmentRepository;
  private final ImportBatchRepository importBatchRepository;
  private final CalculationRunRepository calculationRunRepository;

  @Override
  public boolean canAccessSection(
      UserPrincipal principal, String sectionId, AccessType accessType) {
    if (principal == null || sectionId == null || sectionId.isBlank() || accessType == null) {
      return false;
    }
    if (principal.getRoles() == null || principal.getRoles().isEmpty()) {
      return false;
    }
    Optional<CourseSection> sectionOpt = courseSectionRepository.findById(sectionId.trim());
    if (sectionOpt.isEmpty()) {
      log.debug("canAccessSection: Fail-closed - section [{}] not found in database", sectionId);
      return false;
    }
    return canAccessLoadedSection(principal, sectionOpt.get(), accessType);
  }

  @Override
  public boolean canAccessLoadedSection(
      UserPrincipal principal, CourseSection section, AccessType accessType) {
    if (principal == null || section == null || accessType == null) {
      return false;
    }
    if (principal.getRoles() == null || principal.getRoles().isEmpty()) {
      return false;
    }
    // Người dùng từng phụ trách lớp (còn trong section.lecturerIds, kể cả khi đã gỡ role
    // LECTURER) vẫn giữ quyền READ lớp cũ để tra cứu lịch sử/kết quả; WRITE/lock/import-batch vẫn
    // yêu cầu role.
    if (accessType == AccessType.READ && isAssignedLecturer(section, principal.getId())) {
      return true;
    }
    for (Role role : principal.getRoles()) {
      if (checkRoleForSection(role, principal, section, accessType)) {
        return true;
      }
    }
    return false;
  }

  @Override
  public boolean canManageCourseSections(UserPrincipal principal, String courseId) {
    return canManageCourse(principal, courseId);
  }

  @Override
  public boolean canManageSection(UserPrincipal principal, String sectionId) {
    if (sectionId == null || sectionId.isBlank()) {
      return false;
    }
    return courseSectionRepository
        .findById(sectionId.trim())
        .map(section -> canManageCourseSections(principal, section.getCourseId()))
        .orElse(false);
  }

  @Override
  public boolean canAccessAssessment(
      UserPrincipal principal, String assessmentId, AccessType accessType) {
    if (principal == null || assessmentId == null || assessmentId.isBlank() || accessType == null) {
      return false;
    }
    return assessmentRepository
        .findById(assessmentId.trim())
        .map(
            assessment -> {
              if (assessment.getScope() == AssessmentScope.SECTION) {
                return canAccessSection(principal, assessment.getSectionId(), accessType);
              }
              return accessType == AccessType.WRITE
                  ? canEditSyllabus(principal, assessment.getSyllabusId())
                  : canAccessSyllabus(principal, assessment.getSyllabusId(), AccessType.READ);
            })
        .orElse(false);
  }

  @Override
  public boolean canLockAssessment(UserPrincipal principal, String assessmentId) {
    if (principal == null
        || assessmentId == null
        || assessmentId.isBlank()
        || principal.getRoles() == null
        || principal.getRoles().isEmpty()) {
      return false;
    }
    if (principal.isAdmin()) {
      return true;
    }
    if (!Role.hasRole(principal.getRoles(), Role.LECTURER)) {
      return false;
    }
    return assessmentRepository
        .findById(assessmentId.trim())
        .map(
            a -> {
              if (a.getScope() == AssessmentScope.SYLLABUS_TEMPLATE) {
                return a.getSyllabusId() != null && canEditSyllabus(principal, a.getSyllabusId());
              }
              return a.getScope() == AssessmentScope.SECTION
                  && a.getSectionId() != null
                  && courseSectionRepository
                      .findById(a.getSectionId())
                      .map(section -> isAssignedLecturer(section, principal.getId()))
                      .orElse(false);
            })
        .orElse(false);
  }

  @Override
  public boolean canManageImportBatch(UserPrincipal principal, String sectionId) {
    if (principal == null
        || sectionId == null
        || sectionId.isBlank()
        || principal.getRoles() == null
        || principal.getRoles().isEmpty()) {
      return false;
    }
    if (principal.isAdmin()) {
      return true;
    }
    if (!Role.hasRole(principal.getRoles(), Role.LECTURER)) {
      return false;
    }
    return courseSectionRepository
        .findById(sectionId.trim())
        .map(section -> isAssignedLecturer(section, principal.getId()))
        .orElse(false);
  }

  @Override
  public boolean canManageImportBatchById(UserPrincipal principal, String batchId) {
    if (principal == null || batchId == null || batchId.isBlank()) {
      return false;
    }
    return importBatchRepository
        .findById(batchId.trim())
        .map(batch -> canManageImportBatch(principal, batch.getSectionId()))
        .orElse(false);
  }

  @Override
  public boolean canAccessImportBatch(
      UserPrincipal principal, String batchId, AccessType accessType) {
    if (batchId == null || batchId.isBlank() || accessType == null) {
      return false;
    }
    if (accessType == AccessType.WRITE) {
      return canManageImportBatchById(principal, batchId);
    }
    return importBatchRepository
        .findById(batchId.trim())
        .map(batch -> canAccessSection(principal, batch.getSectionId(), AccessType.READ))
        .orElse(false);
  }

  @Override
  public boolean canAccessEnrollment(
      UserPrincipal principal, String enrollmentId, AccessType accessType) {
    if (enrollmentId == null || enrollmentId.isBlank()) {
      return false;
    }
    return enrollmentRepository
        .findById(enrollmentId.trim())
        .map(enrollment -> canAccessSection(principal, enrollment.getSectionId(), accessType))
        .orElse(false);
  }

  @Override
  public boolean canAccessProgram(
      UserPrincipal principal, String programId, AccessType accessType) {
    if (principal == null || programId == null || programId.isBlank() || accessType == null) {
      return false;
    }
    if (principal.getRoles() == null || principal.getRoles().isEmpty()) {
      return false;
    }
    for (Role role : principal.getRoles()) {
      if (checkProgramRole(role, principal, programId, accessType)) {
        return true;
      }
    }
    return false;
  }

  @Override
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

  @Override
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

  @Override
  public boolean canAssignCourse(UserPrincipal principal, String courseId) {
    return canManageCourse(principal, courseId);
  }

  @Override
  public boolean canManageProgram(UserPrincipal principal, String programId) {
    return canManageFacultyResource(
        principal,
        programId,
        id -> programRepository.findById(id).map(p -> p.getFacultyId()),
        true);
  }

  @Override
  public boolean canManageCourse(UserPrincipal principal, String courseId) {
    return canManageFacultyResource(
        principal, courseId, id -> courseRepository.findById(id).map(Course::getFacultyId), true);
  }

  private boolean canManageFacultyResource(
      UserPrincipal principal,
      String resourceId,
      Function<String, Optional<String>> facultyLookup,
      boolean allowAdmin) {
    if (principal == null
        || resourceId == null
        || resourceId.isBlank()
        || principal.getRoles() == null) {
      return false;
    }
    if (allowAdmin && principal.isAdmin()) {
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

  @Override
  public boolean canManageCourseSyllabus(UserPrincipal principal, String courseId) {
    return canManageCourse(principal, courseId);
  }

  @Override
  public boolean canManageSyllabus(UserPrincipal principal, String syllabusId) {
    if (syllabusId == null || syllabusId.isBlank()) {
      return false;
    }
    return syllabusRepository
        .findById(syllabusId.trim())
        .map(s -> canManageCourse(principal, s.getCourseId()))
        .orElse(false);
  }

  @Override
  public boolean canManageSyllabusStatus(UserPrincipal principal, String syllabusId) {
    return canManageSyllabus(principal, syllabusId);
  }

  @Override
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

  @Override
  public boolean canEditSyllabus(UserPrincipal principal, String syllabusId) {
    if (syllabusId == null || syllabusId.isBlank()) {
      return false;
    }
    return syllabusRepository
        .findById(syllabusId.trim())
        .map(s -> canEditCourseSyllabus(principal, s.getCourseId()))
        .orElse(false);
  }

  @Override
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

  @Override
  public boolean canAccessClo(UserPrincipal principal, String cloId, AccessType accessType) {
    if (cloId == null || cloId.isBlank()) {
      return false;
    }
    return cloRepository
        .findById(cloId.trim())
        .map(clo -> canAccessCourse(principal, clo.getCourseId(), accessType))
        .orElse(false);
  }

  @Override
  public boolean canAccessCloPiLink(UserPrincipal principal, String linkId, AccessType accessType) {
    if (linkId == null || linkId.isBlank()) {
      return false;
    }
    return cloPiLinkRepository
        .findById(linkId.trim())
        .map(link -> canAccessProgramVersion(principal, link.getProgramVersionId(), accessType))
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

  private boolean checkProgramRole(
      Role role, UserPrincipal principal, String programId, AccessType accessType) {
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

  private boolean checkRoleForSection(
      Role role, UserPrincipal principal, CourseSection section, AccessType accessType) {
    if (role == null || accessType == null) {
      return false;
    }
    return switch (role) {
      case ADMIN -> true;
      case LECTURER -> isAssignedLecturer(section, principal.getId());
      case DEAN, VICE_DEAN ->
          principal.getFacultyId() != null
              && section.getCourseId() != null
              && courseRepository
                  .findById(section.getCourseId())
                  .map(c -> Objects.equals(c.getFacultyId(), principal.getFacultyId()))
                  .orElse(false);
    };
  }

  private boolean isAssignedLecturer(CourseSection section, String userId) {
    return section != null
        && section.getLecturerIds() != null
        && userId != null
        && section.getLecturerIds().contains(userId);
  }

  private boolean isAssignedCourseLecturer(Course course, String userId) {
    return course != null
        && course.getAssignedLecturerIds() != null
        && userId != null
        && course.getAssignedLecturerIds().contains(userId);
  }

  @Override
  public boolean canAccessCalculationRun(UserPrincipal principal, CalculationRun run) {
    if (principal == null
        || run == null
        || principal.getRoles() == null
        || principal.getRoles().isEmpty()) {
      return false;
    }
    for (Role role : principal.getRoles()) {
      if (checkRoleForCalculationRun(role, principal, run)) {
        return true;
      }
    }
    return false;
  }

  @Override
  public boolean canAccessReport(UserPrincipal principal, Report report) {
    if (principal == null
        || report == null
        || principal.getRoles() == null
        || principal.getRoles().isEmpty()) {
      return false;
    }
    for (Role role : principal.getRoles()) {
      if (checkRoleForReport(role, principal, report)) {
        return true;
      }
    }
    return false;
  }

  private boolean checkRoleForCalculationRun(
      Role role, UserPrincipal principal, CalculationRun run) {
    if (role == null) {
      return false;
    }
    return switch (role) {
      case ADMIN -> true;
      case DEAN, VICE_DEAN -> {
        if (principal.getFacultyId() == null) {
          yield false;
        }
        if (run.getProgramVersionId() != null && !run.getProgramVersionId().isBlank()) {
          if (canAccessProgramVersion(principal, run.getProgramVersionId(), AccessType.READ)) {
            yield true;
          }
        }
        if (run.getScopeRef() != null) {
          if (run.getScopeRef().getSectionIds() != null
              && !run.getScopeRef().getSectionIds().isEmpty()
              && run.getScopeRef().getSectionIds().stream()
                  .anyMatch(sId -> canAccessSection(principal, sId, AccessType.READ))) {
            yield true;
          }
          if (run.getScopeRef().getCourseIds() != null
              && !run.getScopeRef().getCourseIds().isEmpty()
              && run.getScopeRef().getCourseIds().stream()
                  .anyMatch(cId -> canAccessCourse(principal, cId, AccessType.READ))) {
            yield true;
          }
        }
        yield false;
      }
      case LECTURER -> {
        if (run.getScope() != CalculationScope.SECTION) {
          yield false;
        }
        if (run.getScopeRef() != null
            && run.getScopeRef().getSectionIds() != null
            && !run.getScopeRef().getSectionIds().isEmpty()) {
          yield run.getScopeRef().getSectionIds().stream()
              .anyMatch(sId -> canAccessSection(principal, sId, AccessType.READ));
        }
        yield false;
      }
    };
  }

  private boolean checkRoleForReport(Role role, UserPrincipal principal, Report report) {
    if (role == null) {
      return false;
    }
    return switch (role) {
      case ADMIN -> true;
      case DEAN, VICE_DEAN -> {
        if (principal.getFacultyId() == null) {
          yield false;
        }
        if (report.getProgramVersionId() != null && !report.getProgramVersionId().isBlank()) {
          if (canAccessProgramVersion(principal, report.getProgramVersionId(), AccessType.READ)) {
            yield true;
          }
        }
        if (report.getParams() != null) {
          Object secId = report.getParams().get("sectionId");
          if (secId instanceof String sId
              && !sId.isBlank()
              && canAccessSection(principal, sId, AccessType.READ)) {
            yield true;
          }
          Object crsId = report.getParams().get("courseId");
          if (crsId instanceof String cId
              && !cId.isBlank()
              && canAccessCourse(principal, cId, AccessType.READ)) {
            yield true;
          }
        }
        if (report.getRunId() != null && !report.getRunId().isBlank()) {
          yield calculationRunRepository
              .findById(report.getRunId())
              .map(r -> canAccessCalculationRun(principal, r))
              .orElse(false);
        }
        yield false;
      }
      case LECTURER -> {
        if (report.getType() != ReportType.SECTION_CLO) {
          yield false;
        }
        if (report.getParams() != null) {
          Object secId = report.getParams().get("sectionId");
          if (secId instanceof String sId && !sId.isBlank()) {
            yield canAccessSection(principal, sId, AccessType.READ);
          }
        }
        yield false;
      }
    };
  }
}
