package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.CoverageNotification;
import com.hcmute.lms.lmsapi.document.Enrollment;
import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.notification.AffectedStudentResponse;
import com.hcmute.lms.lmsapi.dto.notification.CoverageNotificationResponse;
import com.hcmute.lms.lmsapi.dto.notification.ReconcileResponse;
import com.hcmute.lms.lmsapi.enums.EnrollmentStatus;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.CoverageNotificationRepository;
import com.hcmute.lms.lmsapi.repository.EnrollmentRepository;
import com.hcmute.lms.lmsapi.repository.StudentRepository;
import com.hcmute.lms.lmsapi.service.CoverageNotificationService;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import com.hcmute.lms.lmsapi.util.PageableValidationUtils;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CoverageNotificationServiceImpl implements CoverageNotificationService {
  private final CoverageNotificationRepository notifications;
  private final EnrollmentRepository enrollments;
  private final StudentRepository students;
  private final CourseSectionRepository sections;
  private final CoverageNotificationReconciler reconciler;

  @Override
  public ReconcileResponse reconcile(UserPrincipal principal, int page, int size) {
    if (principal == null || !principal.isAdmin()) {
      throw new AccessDeniedException("Chỉ quản trị viên được đồng bộ cảnh báo");
    }
    PageableValidationUtils.validate(page, size);
    var sectionPage = sections.findAll(PageRequest.of(page, size, Sort.by("id")));
    sectionPage.forEach(reconciler::reconcileSection);
    return new ReconcileResponse(
        page,
        sectionPage.getNumberOfElements(),
        sectionPage.getTotalElements(),
        sectionPage.getTotalPages(),
        sectionPage.isLast());
  }

  @Override
  public PageResponse<CoverageNotificationResponse> list(
      UserPrincipal principal, int page, int size, Boolean unread, Boolean resolved) {
    checkPrincipal(principal);
    PageableValidationUtils.validate(page, size);
    var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
    var result =
        notifications.search(
            principal.getId(),
            principal.isAdmin() ? null : principal.getFacultyId(),
            unread,
            resolved,
            pageable);
    return PageResponse.from(result.map(this::toResponse));
  }

  @Override
  public long unreadCount(UserPrincipal principal) {
    checkPrincipal(principal);
    return principal.isAdmin()
        ? notifications.countByRecipientIdAndReadAtIsNull(principal.getId())
        : notifications.countByRecipientIdAndFacultyIdAndReadAtIsNull(
            principal.getId(), principal.getFacultyId());
  }

  @Override
  public void markRead(UserPrincipal principal, String id) {
    CoverageNotification notification = requireVisible(principal, id);
    if (notification.getReadAt() == null) {
      notification.setReadAt(Instant.now());
      notifications.save(notification);
    }
  }

  @Override
  public PageResponse<AffectedStudentResponse> students(
      UserPrincipal principal, String id, int page, int size) {
    CoverageNotification notification = requireVisible(principal, id);
    List<String> ids =
        enrollments
            .findBySectionIdAndStatus(notification.getSectionId(), EnrollmentStatus.ENROLLED)
            .stream()
            .map(Enrollment::getStudentId)
            .toList();
    List<Student> matching =
        students.findAllById(ids).stream()
            .filter(
                student ->
                    Objects.equals(
                        student.getProgramVersionId(), notification.getProgramVersionId()))
            .sorted(Comparator.comparing(Student::getStudentCode))
            .toList();
    return PageResponse.slice(
        matching,
        page,
        size,
        items ->
            items.stream()
                .map(
                    student ->
                        new AffectedStudentResponse(
                            student.getId(), student.getStudentCode(), student.getFullName()))
                .toList());
  }

  private CoverageNotification requireVisible(UserPrincipal principal, String id) {
    checkPrincipal(principal);
    ObjectIdUtils.requireValid(id, "notificationId");
    CoverageNotification n =
        notifications
            .findByIdAndRecipientId(id, principal.getId())
            .orElseThrow(() -> new ResourceNotFoundException("Thông báo không tồn tại"));
    if (!principal.isAdmin() && !Objects.equals(n.getFacultyId(), principal.getFacultyId())) {
      throw new AccessDeniedException("Không có quyền xem thông báo");
    }
    return n;
  }

  private void checkPrincipal(UserPrincipal principal) {
    if (principal == null
        || (!principal.isAdmin()
            && (!principal.isFacultyManager() || principal.getFacultyId() == null))) {
      throw new AccessDeniedException("Không có quyền xem thông báo");
    }
  }

  private CoverageNotificationResponse toResponse(CoverageNotification n) {
    return new CoverageNotificationResponse(
        n.getId(),
        n.getType(),
        n.getTitle(),
        n.getMessage(),
        n.getFacultyId(),
        n.getSectionId(),
        n.getSyllabusId(),
        n.getProgramVersionId(),
        n.getAffectedStudentCount(),
        n.getReadAt(),
        n.getResolvedAt(),
        n.getCreatedAt());
  }
}
