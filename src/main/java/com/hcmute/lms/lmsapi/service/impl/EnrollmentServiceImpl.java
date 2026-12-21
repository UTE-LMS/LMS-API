package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Enrollment;
import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.common.CsvImportResultResponse;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.section.EnrollmentImportResponse;
import com.hcmute.lms.lmsapi.dto.section.EnrollmentListResponse;
import com.hcmute.lms.lmsapi.dto.section.EnrollmentResponse;
import com.hcmute.lms.lmsapi.dto.section.EnrollmentStatusUpdateRequest;
import com.hcmute.lms.lmsapi.dto.section.StudentEnrollmentBriefResponse;
import com.hcmute.lms.lmsapi.enums.AccessType;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.EnrollmentStatus;
import com.hcmute.lms.lmsapi.enums.StudentStatus;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.mapper.EnrollmentMapper;
import com.hcmute.lms.lmsapi.repository.EnrollmentRepository;
import com.hcmute.lms.lmsapi.repository.StudentRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.service.EnrollmentService;
import com.hcmute.lms.lmsapi.service.ScopeAuthorizationService;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import com.hcmute.lms.lmsapi.util.PageableValidationUtils;
import java.io.InputStream;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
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
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
public class EnrollmentServiceImpl implements EnrollmentService {

  private final EnrollmentRepository enrollmentRepository;
  private final StudentRepository studentRepository;
  private final EnrollmentMapper enrollmentMapper;
  private final EnrollmentImportHelper enrollmentImportHelper;
  private final ScopeAuthorizationService scopeAuthorizationService;

  @Autowired(required = false)
  private AuditService auditService;

  private final CoverageNotificationReconciler coverageNotifications;

  @Override
  public EnrollmentListResponse getEnrollments(
      String sectionId, EnrollmentStatus status, String search, int page, int size) {
    CourseSection section = enrollmentImportHelper.requireSection(sectionId);
    PageableValidationUtils.validate(page, size);

    List<Enrollment> enrollments =
        status == null
            ? enrollmentRepository.findBySectionId(section.getId())
            : enrollmentRepository.findBySectionIdAndStatus(section.getId(), status);

    Map<String, Student> students =
        studentRepository
            .findAllById(enrollments.stream().map(Enrollment::getStudentId).distinct().toList())
            .stream()
            .collect(Collectors.toMap(Student::getId, Function.identity()));

    String keyword =
        search != null && !search.isBlank() ? search.trim().toLowerCase(Locale.ROOT) : null;

    List<EnrollmentResponse> items =
        enrollments.stream()
            .filter(
                e -> {
                  if (keyword == null) {
                    return true;
                  }
                  Student student = students.get(e.getStudentId());
                  if (student == null) {
                    return false;
                  }
                  return containsIgnoreCase(student.getStudentCode(), keyword)
                      || containsIgnoreCase(student.getFullName(), keyword);
                })
            .map(e -> enrollmentMapper.toResponse(e, students.get(e.getStudentId())))
            .sorted(
                Comparator.comparing(
                    EnrollmentResponse::getStudentCode,
                    Comparator.nullsLast(Comparator.naturalOrder())))
            .toList();

    PageResponse<EnrollmentResponse> paged =
        PageResponse.slice(items, page, size, Function.identity());

    return EnrollmentListResponse.builder()
        .sectionId(section.getId())
        .enrolled(
            enrollmentRepository.countBySectionIdAndStatus(
                section.getId(), EnrollmentStatus.ENROLLED))
        .withdrawn(
            enrollmentRepository.countBySectionIdAndStatus(
                section.getId(), EnrollmentStatus.WITHDRAWN))
        .enrollments(paged.getContent())
        .page(paged.getPage())
        .size(paged.getSize())
        .totalElements(paged.getTotalElements())
        .totalPages(paged.getTotalPages())
        .last(paged.isLast())
        .build();
  }

  private boolean containsIgnoreCase(String value, String keyword) {
    return value != null && value.toLowerCase(Locale.ROOT).contains(keyword);
  }

  @Override
  public PageResponse<StudentEnrollmentBriefResponse> getEnrollmentsBySections(
      Collection<String> sectionIds, EnrollmentStatus status, UserPrincipal principal) {
    return getEnrollmentsBySections(
        sectionIds,
        status,
        null,
        PageableValidationUtils.DEFAULT_PAGE,
        PageableValidationUtils.DEFAULT_SIZE,
        principal);
  }

  @Override
  public PageResponse<StudentEnrollmentBriefResponse> getEnrollmentsBySections(
      Collection<String> sectionIds,
      EnrollmentStatus status,
      String search,
      int page,
      int size,
      UserPrincipal principal) {
    PageableValidationUtils.validate(page, size);
    if (sectionIds == null || sectionIds.isEmpty()) {
      throw new BusinessRuleViolationException("Danh sách lớp học phần không được để trống");
    }
    Set<String> distinctSectionIds = new LinkedHashSet<>();
    for (String sectionId : sectionIds) {
      ObjectIdUtils.requireValid(sectionId, "sectionId");
      distinctSectionIds.add(sectionId);
    }
    if (distinctSectionIds.size() > MAX_BATCH_SECTION_IDS) {
      throw new BusinessRuleViolationException(
          "Số lớp tối đa trong một lần hỏi là " + MAX_BATCH_SECTION_IDS);
    }
    // Fail-closed: chỉ một lớp ngoài phạm vi READ là từ chối toàn bộ request.
    for (String sectionId : distinctSectionIds) {
      if (!scopeAuthorizationService.canAccessSection(principal, sectionId, AccessType.READ)) {
        throw new AccessDeniedException("Không có quyền truy cập lớp học phần: " + sectionId);
      }
    }

    List<Enrollment> enrollments =
        status == null
            ? enrollmentRepository.findBySectionIdIn(distinctSectionIds)
            : enrollmentRepository.findBySectionIdInAndStatus(distinctSectionIds, status);
    if (enrollments.isEmpty()) {
      return PageResponse.of(List.of(), page, size, 0L);
    }

    Map<String, Student> students =
        studentRepository
            .findAllById(enrollments.stream().map(Enrollment::getStudentId).distinct().toList())
            .stream()
            .collect(Collectors.toMap(Student::getId, Function.identity()));

    Map<String, Set<String>> sectionIdsByStudent = new LinkedHashMap<>();
    for (Enrollment enrollment : enrollments) {
      sectionIdsByStudent
          .computeIfAbsent(enrollment.getStudentId(), id -> new LinkedHashSet<>())
          .add(enrollment.getSectionId());
    }

    String keyword =
        search != null && !search.isBlank() ? search.trim().toLowerCase(Locale.ROOT) : null;

    List<StudentEnrollmentBriefResponse> items =
        sectionIdsByStudent.entrySet().stream()
            .filter(
                entry -> {
                  if (keyword == null) {
                    return true;
                  }
                  Student student = students.get(entry.getKey());
                  if (student == null) {
                    return false;
                  }
                  return containsIgnoreCase(student.getStudentCode(), keyword)
                      || containsIgnoreCase(student.getFullName(), keyword);
                })
            .map(
                entry -> {
                  Student student = students.get(entry.getKey());
                  return StudentEnrollmentBriefResponse.builder()
                      .studentId(entry.getKey())
                      .studentCode(student != null ? student.getStudentCode() : null)
                      .studentName(student != null ? student.getFullName() : null)
                      .sectionIds(List.copyOf(entry.getValue()))
                      .build();
                })
            .sorted(
                Comparator.comparing(
                    StudentEnrollmentBriefResponse::getStudentCode,
                    Comparator.nullsLast(Comparator.naturalOrder())))
            .toList();

    return PageResponse.slice(items, page, size, Function.identity());
  }

  @Override
  @Transactional
  public EnrollmentImportResponse importEnrollments(
      String sectionId, InputStream csv, String actorUsername) {
    return enrollmentImportHelper.importEnrollments(sectionId, csv, actorUsername);
  }

  @Override
  @Transactional
  public EnrollmentResponse updateStatus(
      String enrollmentId, EnrollmentStatusUpdateRequest request, String actorUsername) {
    ObjectIdUtils.requireValid(enrollmentId, "enrollmentId");
    Enrollment enrollment =
        enrollmentRepository
            .findById(enrollmentId)
            .orElseThrow(
                () -> new ResourceNotFoundException("Ghi danh không tồn tại: " + enrollmentId));
    CourseSection section = enrollmentImportHelper.requireSection(enrollment.getSectionId());
    Student student = studentRepository.findById(enrollment.getStudentId()).orElse(null);

    EnrollmentStatus current = enrollment.getStatus();
    EnrollmentStatus target = request.getStatus();
    if (current == target) {
      return enrollmentMapper.toResponse(enrollment, student);
    }

    requireEnrollmentEditable(section);

    if (target == EnrollmentStatus.ENROLLED
        && student != null
        && student.getStatus() != StudentStatus.ACTIVE) {
      throw new BusinessRuleViolationException(
          "STUDENT_NOT_ACTIVE",
          String.format(
              "Không thể ghi danh lại vì sinh viên [%s] đang ở trạng thái %s",
              student.getStudentCode(), student.getStatus()));
    }

    enrollment.setStatus(target);
    if (target == EnrollmentStatus.ENROLLED) {
      // Ghi danh lại: enrolledAt phản ánh lần ghi danh hiện hành
      enrollment.setEnrolledAt(Instant.now());
    }
    Enrollment saved = enrollmentRepository.save(enrollment);
    recountEnrolled(section);
    coverageNotifications.reconcileSection(section);

    log.info(
        "Ghi danh id=[{}] lớp=[{}] chuyển từ [{}] sang [{}] bởi user=[{}]",
        saved.getId(),
        section.getCode(),
        current,
        target,
        actorUsername);
    AuditLogHelper.record(
        auditService,
        AuditAction.STATUS_CHANGE,
        "enrollments",
        saved.getId(),
        Map.of("status", current),
        Map.of("status", target),
        null);
    return enrollmentMapper.toResponse(saved, student);
  }

  void requireEnrollmentEditable(CourseSection section) {
    enrollmentImportHelper.requireEnrollmentEditable(section);
  }

  void recountEnrolled(CourseSection section) {
    enrollmentImportHelper.recountEnrolled(section);
  }

  @Override
  public AssessmentScoreTemplate generateTemplateCsv() {
    return enrollmentImportHelper.generateTemplateCsv();
  }

  @Override
  public AssessmentScoreTemplate generateBulkTemplateCsv() {
    return enrollmentImportHelper.generateBulkTemplateCsv();
  }

  @Override
  public CsvImportResultResponse importEnrollmentsBulk(
      MultipartFile file, UserPrincipal principal) {
    return enrollmentImportHelper.importEnrollmentsBulk(file, principal);
  }
}
