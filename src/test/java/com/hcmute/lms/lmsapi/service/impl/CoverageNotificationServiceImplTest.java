package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.hcmute.lms.lmsapi.document.CoverageNotification;
import com.hcmute.lms.lmsapi.document.Enrollment;
import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.enums.EnrollmentStatus;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.repository.*;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.security.access.AccessDeniedException;

class CoverageNotificationServiceImplTest {
  private final CoverageNotificationRepository notifications =
      mock(CoverageNotificationRepository.class);
  private final EnrollmentRepository enrollments = mock(EnrollmentRepository.class);
  private final StudentRepository students = mock(StudentRepository.class);
  private final CoverageNotificationServiceImpl service =
      new CoverageNotificationServiceImpl(
          notifications,
          enrollments,
          students,
          mock(CourseSectionRepository.class),
          mock(CoverageNotificationReconciler.class));

  @Test
  void lecturerCannotAccessNotifications() {
    UserPrincipal lecturer =
        UserPrincipal.builder().id("lecturer").roles(List.of(Role.LECTURER)).build();
    assertThatThrownBy(() -> service.unreadCount(lecturer))
        .isInstanceOf(AccessDeniedException.class);
    verifyNoInteractions(notifications);
  }

  @Test
  void onlyAdminCanReconcileExistingEnrollments() {
    UserPrincipal dean =
        UserPrincipal.builder().id("dean").facultyId("faculty-a").roles(List.of(Role.DEAN)).build();
    assertThatThrownBy(() -> service.reconcile(dean, 0, 20))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void managerCannotReadDifferentFacultyOrOtherRecipients() {
    UserPrincipal dean =
        UserPrincipal.builder().id("dean").facultyId("faculty-a").roles(List.of(Role.DEAN)).build();
    when(notifications.findByIdAndRecipientId("65f1a2b3c4d5e6f700000001", "dean"))
        .thenReturn(Optional.of(CoverageNotification.builder().facultyId("faculty-b").build()));
    assertThatThrownBy(() -> service.markRead(dean, "65f1a2b3c4d5e6f700000001"))
        .isInstanceOf(AccessDeniedException.class);
    when(notifications.findByIdAndRecipientId("65f1a2b3c4d5e6f700000002", "dean"))
        .thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.markRead(dean, "65f1a2b3c4d5e6f700000002"))
        .isInstanceOf(ResourceNotFoundException.class);
    verify(notifications, never()).save(any());
  }

  @Test
  void listAppliesFacultyAndRequestedFilters() {
    UserPrincipal dean =
        UserPrincipal.builder().id("dean").facultyId("faculty-a").roles(List.of(Role.DEAN)).build();
    when(notifications.search(eq("dean"), eq("faculty-a"), eq(true), eq(false), any()))
        .thenReturn(Page.empty());
    assertThat(service.list(dean, 0, 20, true, false).getContent()).isEmpty();
    verify(notifications).search(eq("dean"), eq("faculty-a"), eq(true), eq(false), any());
  }

  @Test
  void affectedStudentsAreRestrictedToNotificationProgramVersion() {
    UserPrincipal dean =
        UserPrincipal.builder().id("dean").facultyId("faculty-a").roles(List.of(Role.DEAN)).build();
    when(notifications.findByIdAndRecipientId("65f1a2b3c4d5e6f700000001", "dean"))
        .thenReturn(
            Optional.of(
                CoverageNotification.builder()
                    .facultyId("faculty-a")
                    .sectionId("section")
                    .programVersionId("pv-a")
                    .build()));
    when(enrollments.findBySectionIdAndStatus("section", EnrollmentStatus.ENROLLED))
        .thenReturn(
            List.of(
                Enrollment.builder().studentId("s1").build(),
                Enrollment.builder().studentId("s2").build()));
    when(students.findAllById(any()))
        .thenReturn(
            List.of(
                Student.builder().id("s1").studentCode("A").programVersionId("pv-a").build(),
                Student.builder().id("s2").studentCode("B").programVersionId("pv-b").build()));
    var result = service.students(dean, "65f1a2b3c4d5e6f700000001", 0, 20);
    assertThat(result.getContent()).extracting("studentCode").containsExactly("A");
  }
}
