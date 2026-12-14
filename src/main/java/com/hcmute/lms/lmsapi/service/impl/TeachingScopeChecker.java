package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Report;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.enums.AccessType;
import com.hcmute.lms.lmsapi.enums.AssessmentScope;
import com.hcmute.lms.lmsapi.enums.CalculationScope;
import com.hcmute.lms.lmsapi.enums.ReportType;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CalculationRunRepository;
import com.hcmute.lms.lmsapi.repository.CourseRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.EnrollmentRepository;
import com.hcmute.lms.lmsapi.repository.ImportBatchRepository;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Kiểm tra quyền phạm vi đối với tài nguyên giảng dạy và đánh giá: lớp học phần, đăng ký học, bài
 * đánh giá, lô nhập điểm, phiên tính toán và báo cáo.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TeachingScopeChecker {

  private final CatalogScopeChecker catalogScopeChecker;
  private final CourseSectionRepository courseSectionRepository;
  private final CourseRepository courseRepository;
  private final EnrollmentRepository enrollmentRepository;
  private final AssessmentRepository assessmentRepository;
  private final ImportBatchRepository importBatchRepository;
  private final CalculationRunRepository calculationRunRepository;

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
    if (accessType == AccessType.READ
        && CatalogScopeChecker.isAssignedLecturer(section, principal.getId())) {
      return true;
    }
    for (Role role : principal.getRoles()) {
      if (checkRoleForSection(role, principal, section)) {
        return true;
      }
    }
    return false;
  }

  public boolean canManageSection(UserPrincipal principal, String sectionId) {
    if (sectionId == null || sectionId.isBlank()) {
      return false;
    }
    return courseSectionRepository
        .findById(sectionId.trim())
        .map(section -> catalogScopeChecker.canManageCourse(principal, section.getCourseId()))
        .orElse(false);
  }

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
                  ? catalogScopeChecker.canEditSyllabus(principal, assessment.getSyllabusId())
                  : catalogScopeChecker.canAccessSyllabus(
                      principal, assessment.getSyllabusId(), AccessType.READ);
            })
        .orElse(false);
  }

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
                return a.getSyllabusId() != null
                    && catalogScopeChecker.canEditSyllabus(principal, a.getSyllabusId());
              }
              return a.getScope() == AssessmentScope.SECTION
                  && a.getSectionId() != null
                  && courseSectionRepository
                      .findById(a.getSectionId())
                      .map(
                          section ->
                              CatalogScopeChecker.isAssignedLecturer(section, principal.getId()))
                      .orElse(false);
            })
        .orElse(false);
  }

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
        .map(section -> CatalogScopeChecker.isAssignedLecturer(section, principal.getId()))
        .orElse(false);
  }

  public boolean canManageImportBatchById(UserPrincipal principal, String batchId) {
    if (principal == null || batchId == null || batchId.isBlank()) {
      return false;
    }
    return importBatchRepository
        .findById(batchId.trim())
        .map(batch -> canManageImportBatch(principal, batch.getSectionId()))
        .orElse(false);
  }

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

  private boolean checkRoleForSection(Role role, UserPrincipal principal, CourseSection section) {
    if (role == null) {
      return false;
    }
    return switch (role) {
      case ADMIN -> true;
      case LECTURER -> CatalogScopeChecker.isAssignedLecturer(section, principal.getId());
      case DEAN, VICE_DEAN ->
          principal.getFacultyId() != null
              && section.getCourseId() != null
              && courseRepository
                  .findById(section.getCourseId())
                  .map(c -> Objects.equals(c.getFacultyId(), principal.getFacultyId()))
                  .orElse(false);
    };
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
          if (catalogScopeChecker.canAccessProgramVersion(
              principal, run.getProgramVersionId(), AccessType.READ)) {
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
                  .anyMatch(
                      cId ->
                          catalogScopeChecker.canAccessCourse(principal, cId, AccessType.READ))) {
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
          if (catalogScopeChecker.canAccessProgramVersion(
              principal, report.getProgramVersionId(), AccessType.READ)) {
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
              && catalogScopeChecker.canAccessCourse(principal, cId, AccessType.READ)) {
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
