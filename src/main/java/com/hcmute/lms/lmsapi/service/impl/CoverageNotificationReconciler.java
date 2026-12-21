package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.CoverageNotification;
import com.hcmute.lms.lmsapi.document.Enrollment;
import com.hcmute.lms.lmsapi.document.Program;
import com.hcmute.lms.lmsapi.document.ProgramVersion;
import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.document.User;
import com.hcmute.lms.lmsapi.enums.EnrollmentStatus;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.enums.UserStatus;
import com.hcmute.lms.lmsapi.repository.CloPiLinkRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.CoverageNotificationRepository;
import com.hcmute.lms.lmsapi.repository.EnrollmentRepository;
import com.hcmute.lms.lmsapi.repository.ProgramRepository;
import com.hcmute.lms.lmsapi.repository.ProgramVersionRepository;
import com.hcmute.lms.lmsapi.repository.StudentRepository;
import com.hcmute.lms.lmsapi.repository.UserRepository;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Đồng bộ cảnh báo của một lớp từ dữ liệu ghi danh và liên kết hiện tại. */
@Service
@RequiredArgsConstructor
public class CoverageNotificationReconciler {
  private static final String TYPE = "MISSING_CLO_PI_LINK";
  private final CoverageNotificationRepository notifications;
  private final EnrollmentRepository enrollments;
  private final StudentRepository students;
  private final CloPiLinkRepository links;
  private final ProgramVersionRepository versions;
  private final ProgramRepository programs;
  private final UserRepository users;
  private final CourseSectionRepository sections;

  public void reconcileSyllabus(String syllabusId) {
    sections.findBySyllabusId(syllabusId).forEach(this::reconcileSection);
  }

  @Transactional
  public void reconcileSection(CourseSection section) {
    if (section == null || section.getSyllabusId() == null) {
      return;
    }
    List<Enrollment> active =
        enrollments.findBySectionIdAndStatus(section.getId(), EnrollmentStatus.ENROLLED);
    Map<String, Long> counts =
        students.findAllById(active.stream().map(Enrollment::getStudentId).toList()).stream()
            .map(Student::getProgramVersionId)
            .filter(Objects::nonNull)
            .collect(Collectors.groupingBy(id -> id, Collectors.counting()));
    Map<String, CoverageNotification> open = new HashMap<>();
    for (CoverageNotification notification :
        notifications.findBySectionIdAndResolvedAtIsNull(section.getId())) {
      open.put(
          notification.getRecipientId()
              + ":"
              + notification.getSyllabusId()
              + ":"
              + notification.getProgramVersionId(),
          notification);
    }
    Instant now = Instant.now();
    for (Map.Entry<String, Long> entry : counts.entrySet()) {
      String versionId = entry.getKey();
      if (links.existsBySyllabusIdAndProgramVersionId(section.getSyllabusId(), versionId)) {
        continue;
      }
      ProgramVersion version = versions.findById(versionId).orElse(null);
      Program program =
          version == null ? null : programs.findById(version.getProgramId()).orElse(null);
      if (program == null || program.getFacultyId() == null) {
        continue;
      }
      Map<String, User> recipients = new HashMap<>();
      users
          .findByRolesContainingAndStatus(Role.ADMIN, UserStatus.ACTIVE)
          .forEach(user -> recipients.put(user.getId(), user));
      users
          .findByFacultyIdAndRolesIn(program.getFacultyId(), List.of(Role.DEAN, Role.VICE_DEAN))
          .stream()
          .filter(user -> user.getStatus() == UserStatus.ACTIVE)
          .forEach(user -> recipients.put(user.getId(), user));
      for (User recipient : recipients.values()) {
        String key = recipient.getId() + ":" + section.getSyllabusId() + ":" + versionId;
        CoverageNotification notification = open.remove(key);
        if (notification == null) {
          notification =
              CoverageNotification.builder()
                  .openKey(section.getId() + ":" + key)
                  .recipientId(recipient.getId())
                  .facultyId(program.getFacultyId())
                  .sectionId(section.getId())
                  .syllabusId(section.getSyllabusId())
                  .programVersionId(versionId)
                  .type(TYPE)
                  .title("Thiếu liên kết CLO–PI")
                  .message("Đề cương chưa có liên kết CLO–PI với phiên bản CTĐT của sinh viên.")
                  .createdAt(now)
                  .build();
        }
        notification.setFacultyId(program.getFacultyId());
        notification.setAffectedStudentCount(Math.toIntExact(entry.getValue()));
        notification.setUpdatedAt(now);
        notifications.save(notification);
      }
    }
    for (CoverageNotification notification : open.values()) {
      // Việc người nhận mất quyền không đồng nghĩa liên kết đã được bổ sung.
      if (Objects.equals(section.getSyllabusId(), notification.getSyllabusId())
          && counts.containsKey(notification.getProgramVersionId())
          && !links.existsBySyllabusIdAndProgramVersionId(
              notification.getSyllabusId(), notification.getProgramVersionId())) {
        continue;
      }
      notification.setResolvedAt(now);
      notification.setOpenKey(null);
      notification.setUpdatedAt(now);
      notifications.save(notification);
    }
  }
}
