package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Report;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.enums.AccessType;
import com.hcmute.lms.lmsapi.service.ScopeAuthorizationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Facade phân quyền phạm vi truy cập tài nguyên theo ma trận {@code doc/phan-quyen.md} (4 vai trò
 * ADMIN, DEAN, VICE_DEAN, LECTURER; ADR 0017), điều phối giữa {@link CatalogScopeChecker} và {@link
 * TeachingScopeChecker}.
 */
@Service("scopeAuthorizationService")
@RequiredArgsConstructor
public class ScopeAuthorizationServiceImpl implements ScopeAuthorizationService {

  private final CatalogScopeChecker catalogScopeChecker;
  private final TeachingScopeChecker teachingScopeChecker;

  @Override
  public boolean canAccessSection(
      UserPrincipal principal, String sectionId, AccessType accessType) {
    return teachingScopeChecker.canAccessSection(principal, sectionId, accessType);
  }

  @Override
  public boolean canAccessLoadedSection(
      UserPrincipal principal, CourseSection section, AccessType accessType) {
    return teachingScopeChecker.canAccessLoadedSection(principal, section, accessType);
  }

  @Override
  public boolean canManageCourseSections(UserPrincipal principal, String courseId) {
    return catalogScopeChecker.canManageCourse(principal, courseId);
  }

  @Override
  public boolean canManageSection(UserPrincipal principal, String sectionId) {
    return teachingScopeChecker.canManageSection(principal, sectionId);
  }

  @Override
  public boolean canAccessAssessment(
      UserPrincipal principal, String assessmentId, AccessType accessType) {
    return teachingScopeChecker.canAccessAssessment(principal, assessmentId, accessType);
  }

  @Override
  public boolean canLockAssessment(UserPrincipal principal, String assessmentId) {
    return teachingScopeChecker.canLockAssessment(principal, assessmentId);
  }

  @Override
  public boolean canManageImportBatch(UserPrincipal principal, String sectionId) {
    return teachingScopeChecker.canManageImportBatch(principal, sectionId);
  }

  @Override
  public boolean canManageImportBatchById(UserPrincipal principal, String batchId) {
    return teachingScopeChecker.canManageImportBatchById(principal, batchId);
  }

  @Override
  public boolean canAccessImportBatch(
      UserPrincipal principal, String batchId, AccessType accessType) {
    return teachingScopeChecker.canAccessImportBatch(principal, batchId, accessType);
  }

  @Override
  public boolean canAccessEnrollment(
      UserPrincipal principal, String enrollmentId, AccessType accessType) {
    return teachingScopeChecker.canAccessEnrollment(principal, enrollmentId, accessType);
  }

  @Override
  public boolean canAccessProgram(
      UserPrincipal principal, String programId, AccessType accessType) {
    return catalogScopeChecker.canAccessProgram(principal, programId, accessType);
  }

  @Override
  public boolean canAccessProgramVersion(
      UserPrincipal principal, String programVersionId, AccessType accessType) {
    return catalogScopeChecker.canAccessProgramVersion(principal, programVersionId, accessType);
  }

  @Override
  public boolean canAccessCourse(UserPrincipal principal, String courseId, AccessType accessType) {
    return catalogScopeChecker.canAccessCourse(principal, courseId, accessType);
  }

  @Override
  public boolean canAssignCourse(UserPrincipal principal, String courseId) {
    return catalogScopeChecker.canManageCourse(principal, courseId);
  }

  @Override
  public boolean canManageProgram(UserPrincipal principal, String programId) {
    return catalogScopeChecker.canManageProgram(principal, programId);
  }

  @Override
  public boolean canManageCourse(UserPrincipal principal, String courseId) {
    return catalogScopeChecker.canManageCourse(principal, courseId);
  }

  @Override
  public boolean canManageCourseSyllabus(UserPrincipal principal, String courseId) {
    return catalogScopeChecker.canManageCourse(principal, courseId);
  }

  @Override
  public boolean canManageSyllabus(UserPrincipal principal, String syllabusId) {
    return catalogScopeChecker.canManageSyllabus(principal, syllabusId);
  }

  @Override
  public boolean canManageSyllabusStatus(UserPrincipal principal, String syllabusId) {
    return catalogScopeChecker.canManageSyllabus(principal, syllabusId);
  }

  @Override
  public boolean canEditCourseSyllabus(UserPrincipal principal, String courseId) {
    return catalogScopeChecker.canEditCourseSyllabus(principal, courseId);
  }

  @Override
  public boolean canEditSyllabus(UserPrincipal principal, String syllabusId) {
    return catalogScopeChecker.canEditSyllabus(principal, syllabusId);
  }

  @Override
  public boolean canAccessSyllabus(
      UserPrincipal principal, String syllabusId, AccessType accessType) {
    return catalogScopeChecker.canAccessSyllabus(principal, syllabusId, accessType);
  }

  @Override
  public boolean canAccessClo(UserPrincipal principal, String cloId, AccessType accessType) {
    return catalogScopeChecker.canAccessClo(principal, cloId, accessType);
  }

  @Override
  public boolean canAccessCloPiLink(UserPrincipal principal, String linkId, AccessType accessType) {
    return catalogScopeChecker.canAccessCloPiLink(principal, linkId, accessType);
  }

  @Override
  public boolean canAccessCalculationRun(UserPrincipal principal, CalculationRun run) {
    return teachingScopeChecker.canAccessCalculationRun(principal, run);
  }

  @Override
  public boolean canAccessReport(UserPrincipal principal, Report report) {
    return teachingScopeChecker.canAccessReport(principal, report);
  }
}
