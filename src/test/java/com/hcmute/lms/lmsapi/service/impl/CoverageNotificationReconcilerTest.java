package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.hcmute.lms.lmsapi.document.*;
import com.hcmute.lms.lmsapi.enums.*;
import com.hcmute.lms.lmsapi.repository.*;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** DỮ LIỆU THỬ NGHIỆM: cảnh báo theo phiên bản CTĐT. */
class CoverageNotificationReconcilerTest {
  private final CoverageNotificationRepository notifications =
      mock(CoverageNotificationRepository.class);
  private final EnrollmentRepository enrollments = mock(EnrollmentRepository.class);
  private final StudentRepository students = mock(StudentRepository.class);
  private final CloPiLinkRepository links = mock(CloPiLinkRepository.class);
  private final ProgramVersionRepository versions = mock(ProgramVersionRepository.class);
  private final ProgramRepository programs = mock(ProgramRepository.class);
  private final UserRepository users = mock(UserRepository.class);
  private final CourseSectionRepository sections = mock(CourseSectionRepository.class);
  private final CoverageNotificationReconciler reconciler =
      new CoverageNotificationReconciler(
          notifications, enrollments, students, links, versions, programs, users, sections);

  @Test
  void missingLinkCreatesOneNotificationPerEligibleRecipientAndCountsStudents() {
    CourseSection section = sectionWithTwoEnrollments();
    when(students.findAllById(any()))
        .thenReturn(
            List.of(
                Student.builder().id("s1").programVersionId("pv").build(),
                Student.builder().id("s2").programVersionId("pv").build()));
    when(versions.findById("pv"))
        .thenReturn(Optional.of(ProgramVersion.builder().programId("p").build()));
    when(programs.findById("p"))
        .thenReturn(Optional.of(Program.builder().facultyId("faculty").build()));
    User manager = User.builder().id("manager").status(UserStatus.ACTIVE).build();
    when(users.findByRolesContainingAndStatus(Role.ADMIN, UserStatus.ACTIVE))
        .thenReturn(List.of(manager));
    when(users.findByFacultyIdAndRolesIn(eq("faculty"), any())).thenReturn(List.of(manager));
    reconciler.reconcileSection(section);
    ArgumentCaptor<CoverageNotification> captured =
        ArgumentCaptor.forClass(CoverageNotification.class);
    verify(notifications).save(captured.capture());
    assertThat(captured.getValue().getAffectedStudentCount()).isEqualTo(2);
    assertThat(captured.getValue().getProgramVersionId()).isEqualTo("pv");
    assertThat(captured.getValue().getRecipientId()).isEqualTo("manager");
  }

  @Test
  void studentsInDifferentProgramVersionsNotifyTheirOwnFaculties() {
    CourseSection section = sectionWithTwoEnrollments();
    when(students.findAllById(any()))
        .thenReturn(
            List.of(
                Student.builder().programVersionId("pv1").build(),
                Student.builder().programVersionId("pv2").build()));
    for (int i : List.of(1, 2)) {
      String n = Integer.toString(i);
      when(versions.findById("pv" + n))
          .thenReturn(Optional.of(ProgramVersion.builder().programId("p" + n).build()));
      when(programs.findById("p" + n))
          .thenReturn(Optional.of(Program.builder().facultyId("f" + n).build()));
      when(users.findByFacultyIdAndRolesIn(eq("f" + n), any()))
          .thenReturn(List.of(User.builder().id("u" + n).status(UserStatus.ACTIVE).build()));
    }
    reconciler.reconcileSection(section);
    ArgumentCaptor<CoverageNotification> captured =
        ArgumentCaptor.forClass(CoverageNotification.class);
    verify(notifications, times(2)).save(captured.capture());
    assertThat(captured.getAllValues())
        .extracting(CoverageNotification::getRecipientId)
        .containsExactlyInAnyOrder("u1", "u2");
    assertThat(captured.getAllValues())
        .extracting(CoverageNotification::getProgramVersionId)
        .containsExactlyInAnyOrder("pv1", "pv2");
    assertThat(captured.getAllValues())
        .anySatisfy(
            n -> {
              assertThat(n.getRecipientId()).isEqualTo("u1");
              assertThat(n.getProgramVersionId()).isEqualTo("pv1");
            });
  }

  @Test
  void ignoresStudentWithoutProgramVersion() {
    CourseSection section = CourseSection.builder().id("section").syllabusId("syllabus").build();
    when(enrollments.findBySectionIdAndStatus("section", EnrollmentStatus.ENROLLED))
        .thenReturn(List.of(Enrollment.builder().studentId("s1").build()));
    when(students.findAllById(any())).thenReturn(List.of(Student.builder().id("s1").build()));
    reconciler.reconcileSection(section);
    verify(notifications, never()).save(any());
    verifyNoInteractions(links, versions, programs, users);
  }

  @Test
  void losingRecipientRoleDoesNotResolveMissingLink() {
    CourseSection section = CourseSection.builder().id("section").syllabusId("syllabus").build();
    CoverageNotification open = existingAlertAndEnrollment();
    when(versions.findById("pv"))
        .thenReturn(Optional.of(ProgramVersion.builder().programId("p").build()));
    when(programs.findById("p"))
        .thenReturn(Optional.of(Program.builder().facultyId("faculty").build()));
    reconciler.reconcileSection(section);
    assertThat(open.getResolvedAt()).isNull();
    verify(notifications, never()).save(any());
  }

  @Test
  void addedLinkResolvesExistingNotification() {
    CourseSection section = CourseSection.builder().id("section").syllabusId("syllabus").build();
    CoverageNotification open = existingAlertAndEnrollment();
    when(links.existsBySyllabusIdAndProgramVersionId("syllabus", "pv")).thenReturn(true);
    reconciler.reconcileSection(section);
    assertThat(open.getResolvedAt()).isNotNull();
    assertThat(open.getOpenKey()).isNull();
    verify(notifications).save(open);
    verifyNoInteractions(users);
  }

  private CoverageNotification existingAlertAndEnrollment() {
    CoverageNotification open =
        CoverageNotification.builder()
            .recipientId("manager")
            .syllabusId("syllabus")
            .programVersionId("pv")
            .openKey("key")
            .build();
    when(notifications.findBySectionIdAndResolvedAtIsNull("section")).thenReturn(List.of(open));
    when(enrollments.findBySectionIdAndStatus("section", EnrollmentStatus.ENROLLED))
        .thenReturn(List.of(Enrollment.builder().studentId("s1").build()));
    when(students.findAllById(any()))
        .thenReturn(List.of(Student.builder().programVersionId("pv").build()));
    return open;
  }

  private CourseSection sectionWithTwoEnrollments() {
    when(enrollments.findBySectionIdAndStatus("section", EnrollmentStatus.ENROLLED))
        .thenReturn(
            List.of(
                Enrollment.builder().studentId("s1").build(),
                Enrollment.builder().studentId("s2").build()));
    return CourseSection.builder().id("section").syllabusId("syllabus").build();
  }
}
