package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.Course;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.ImportBatch;
import com.hcmute.lms.lmsapi.document.Program;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.enums.AccessType;
import com.hcmute.lms.lmsapi.enums.AssessmentScope;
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
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("ScopeAuthorizationServiceImpl: ma trận 4 vai trò ADMIN/DEAN/VICE_DEAN/LECTURER")
class ScopeAuthorizationServiceImplTest {

  private static final String FAC_1 = "671dcba5f123456789abc401";
  private static final String FAC_2 = "671dcba5f123456789abc402";
  private static final String COURSE_ID = "671dcba5f123456789abc410";
  private static final String SYL_ID = "671dcba5f123456789abc411";
  private static final String SEC_ID = "671dcba5f123456789abc412";
  private static final String ASM_ID = "671dcba5f123456789abc413";
  private static final String BATCH_ID = "671dcba5f123456789abc414";
  private static final String PROG_ID = "671dcba5f123456789abc415";
  private static final String LEC_ASSIGNED = "671dcba5f123456789abc421";
  private static final String LEC_OTHER = "671dcba5f123456789abc422";

  @Mock private CourseSectionRepository courseSectionRepository;
  @Mock private CourseRepository courseRepository;
  @Mock private ProgramVersionRepository programVersionRepository;
  @Mock private ProgramRepository programRepository;
  @Mock private ProgramCourseRepository programCourseRepository;
  @Mock private SyllabusRepository syllabusRepository;
  @Mock private CloRepository cloRepository;
  @Mock private CloPiLinkRepository cloPiLinkRepository;
  @Mock private EnrollmentRepository enrollmentRepository;
  @Mock private AssessmentRepository assessmentRepository;
  @Mock private ImportBatchRepository importBatchRepository;
  @Mock private CalculationRunRepository calculationRunRepository;

  private ScopeAuthorizationServiceImpl authService;

  private UserPrincipal admin;
  private UserPrincipal deanFac1;
  private UserPrincipal viceDeanFac2;
  private UserPrincipal assignedLecturer;
  private UserPrincipal otherLecturer;

  @BeforeEach
  void setUp() {
    CatalogScopeChecker catalogScopeChecker =
        new CatalogScopeChecker(
            courseSectionRepository,
            courseRepository,
            programVersionRepository,
            programRepository,
            syllabusRepository,
            cloRepository,
            cloPiLinkRepository);
    TeachingScopeChecker teachingScopeChecker =
        new TeachingScopeChecker(
            catalogScopeChecker,
            courseSectionRepository,
            courseRepository,
            enrollmentRepository,
            assessmentRepository,
            importBatchRepository,
            calculationRunRepository);
    authService = new ScopeAuthorizationServiceImpl(catalogScopeChecker, teachingScopeChecker);
    admin = UserPrincipal.builder().id("adm").roles(List.of(Role.ADMIN)).build();
    deanFac1 =
        UserPrincipal.builder().id("dean1").facultyId(FAC_1).roles(List.of(Role.DEAN)).build();
    viceDeanFac2 =
        UserPrincipal.builder().id("vd2").facultyId(FAC_2).roles(List.of(Role.VICE_DEAN)).build();
    assignedLecturer =
        UserPrincipal.builder().id(LEC_ASSIGNED).roles(List.of(Role.LECTURER)).build();
    otherLecturer = UserPrincipal.builder().id(LEC_OTHER).roles(List.of(Role.LECTURER)).build();

    Course course =
        Course.builder()
            .id(COURSE_ID)
            .facultyId(FAC_1)
            .assignedLecturerIds(List.of(LEC_ASSIGNED))
            .build();
    Syllabus syllabus = Syllabus.builder().id(SYL_ID).courseId(COURSE_ID).build();
    CourseSection section =
        CourseSection.builder()
            .id(SEC_ID)
            .courseId(COURSE_ID)
            .lecturerIds(List.of(LEC_ASSIGNED))
            .build();

    lenient().when(courseRepository.findById(COURSE_ID)).thenReturn(Optional.of(course));
    lenient().when(syllabusRepository.findById(SYL_ID)).thenReturn(Optional.of(syllabus));
    lenient().when(courseSectionRepository.findById(SEC_ID)).thenReturn(Optional.of(section));
  }

  @Test
  @DisplayName(
      "Soạn & khóa đề cương: giảng viên được gán sửa được nhưng không khóa được; DEAN/VICE_DEAN cùng Khoa khóa được")
  void syllabusEditAndStatusPermissions() {
    assertThat(authService.canEditCourseSyllabus(admin, COURSE_ID)).isTrue();
    assertThat(authService.canEditCourseSyllabus(deanFac1, COURSE_ID)).isTrue();
    assertThat(authService.canEditCourseSyllabus(assignedLecturer, COURSE_ID)).isTrue();
    assertThat(authService.canEditCourseSyllabus(viceDeanFac2, COURSE_ID)).isFalse();
    assertThat(authService.canEditCourseSyllabus(otherLecturer, COURSE_ID)).isFalse();

    assertThat(authService.canEditSyllabus(assignedLecturer, SYL_ID)).isTrue();
    assertThat(authService.canEditSyllabus(otherLecturer, SYL_ID)).isFalse();

    assertThat(authService.canManageSyllabusStatus(admin, SYL_ID)).isTrue();
    assertThat(authService.canManageSyllabusStatus(deanFac1, SYL_ID)).isTrue();
    assertThat(authService.canManageSyllabusStatus(viceDeanFac2, SYL_ID)).isFalse();
    assertThat(authService.canManageSyllabusStatus(assignedLecturer, SYL_ID)).isFalse();
  }

  @Test
  @DisplayName("Section WRITE (nhập SV lớp), Lock Assessment & ImportBatch chỉ cho ADMIN + GV lớp")
  void sectionWriteAssessmentLockAndImportBatchPermissions() {
    assertThat(authService.canAccessSection(admin, SEC_ID, AccessType.WRITE)).isTrue();
    assertThat(authService.canAccessSection(deanFac1, SEC_ID, AccessType.WRITE)).isTrue();
    assertThat(authService.canAccessSection(assignedLecturer, SEC_ID, AccessType.WRITE)).isTrue();
    assertThat(authService.canAccessSection(viceDeanFac2, SEC_ID, AccessType.WRITE)).isFalse();

    Assessment sectionAsm =
        Assessment.builder().id(ASM_ID).scope(AssessmentScope.SECTION).sectionId(SEC_ID).build();
    when(assessmentRepository.findById(ASM_ID)).thenReturn(Optional.of(sectionAsm));
    when(importBatchRepository.findById(BATCH_ID))
        .thenReturn(Optional.of(ImportBatch.builder().id(BATCH_ID).sectionId(SEC_ID).build()));

    assertThat(authService.canLockAssessment(admin, ASM_ID)).isTrue();
    assertThat(authService.canLockAssessment(assignedLecturer, ASM_ID)).isTrue();
    assertThat(authService.canLockAssessment(deanFac1, ASM_ID)).isFalse();
    assertThat(authService.canLockAssessment(otherLecturer, ASM_ID)).isFalse();

    assertThat(authService.canManageImportBatchById(admin, BATCH_ID)).isTrue();
    assertThat(authService.canManageImportBatchById(assignedLecturer, BATCH_ID)).isTrue();
    assertThat(authService.canManageImportBatchById(deanFac1, BATCH_ID)).isFalse();
  }

  @Test
  @DisplayName("Program write cho ADMIN và DEAN/VICE_DEAN cùng Khoa; từ chối khác Khoa & LECTURER")
  void programManagementPermissions() {
    when(programRepository.findById(PROG_ID))
        .thenReturn(Optional.of(Program.builder().id(PROG_ID).facultyId(FAC_1).build()));

    assertThat(authService.canManageProgram(admin, PROG_ID)).isTrue();
    assertThat(authService.canManageProgram(deanFac1, PROG_ID)).isTrue();
    assertThat(authService.canManageProgram(viceDeanFac2, PROG_ID)).isFalse();
    assertThat(authService.canManageProgram(assignedLecturer, PROG_ID)).isFalse();
  }

  @Test
  @DisplayName(
      "Đa vai trò DEAN/VICE_DEAN + LECTURER: lock/import lớp mình (kể cả liên khoa), bị chặn lớp GV khác cùng Khoa")
  void multiRoleDeanLecturer_sectionLockAndImportPermissions() {
    String otherCourseFac2 = "671dcba5f123456789abc416";
    String crossSecId = "671dcba5f123456789abc417";
    String crossAsmId = "671dcba5f123456789abc418";
    String crossBatchId = "671dcba5f123456789abc419";

    UserPrincipal deanWithLecturer =
        UserPrincipal.builder()
            .id("dean1")
            .facultyId(FAC_1)
            .roles(List.of(Role.DEAN, Role.LECTURER))
            .build();

    // Lớp liên khoa (thuộc FAC_2) do chính deanWithLecturer trực tiếp dạy
    lenient()
        .when(courseRepository.findById(otherCourseFac2))
        .thenReturn(Optional.of(Course.builder().id(otherCourseFac2).facultyId(FAC_2).build()));
    when(courseSectionRepository.findById(crossSecId))
        .thenReturn(
            Optional.of(
                CourseSection.builder()
                    .id(crossSecId)
                    .courseId(otherCourseFac2)
                    .lecturerIds(List.of("dean1"))
                    .build()));
    when(assessmentRepository.findById(crossAsmId))
        .thenReturn(
            Optional.of(
                Assessment.builder()
                    .id(crossAsmId)
                    .scope(AssessmentScope.SECTION)
                    .sectionId(crossSecId)
                    .build()));
    when(importBatchRepository.findById(crossBatchId))
        .thenReturn(
            Optional.of(ImportBatch.builder().id(crossBatchId).sectionId(crossSecId).build()));

    assertThat(authService.canAccessSection(deanWithLecturer, crossSecId, AccessType.READ))
        .isTrue();
    assertThat(authService.canAccessSection(deanWithLecturer, crossSecId, AccessType.WRITE))
        .isTrue();
    assertThat(authService.canLockAssessment(deanWithLecturer, crossAsmId)).isTrue();
    assertThat(authService.canManageImportBatch(deanWithLecturer, crossSecId)).isTrue();
    assertThat(authService.canManageImportBatchById(deanWithLecturer, crossBatchId)).isTrue();

    // Lớp cùng Khoa (FAC_1) nhưng do LEC_ASSIGNED dạy, không có dean1 trong lecturerIds
    when(assessmentRepository.findById(ASM_ID))
        .thenReturn(
            Optional.of(
                Assessment.builder()
                    .id(ASM_ID)
                    .scope(AssessmentScope.SECTION)
                    .sectionId(SEC_ID)
                    .build()));
    when(importBatchRepository.findById(BATCH_ID))
        .thenReturn(Optional.of(ImportBatch.builder().id(BATCH_ID).sectionId(SEC_ID).build()));

    assertThat(authService.canAccessSection(deanWithLecturer, SEC_ID, AccessType.READ)).isTrue();
    assertThat(authService.canLockAssessment(deanWithLecturer, ASM_ID)).isFalse();
    assertThat(authService.canManageImportBatch(deanWithLecturer, SEC_ID)).isFalse();
    assertThat(authService.canManageImportBatchById(deanWithLecturer, BATCH_ID)).isFalse();
  }

  @Test
  @DisplayName(
      "Gỡ role LECTURER: user còn tên trong section.lecturerIds lớp cũ vẫn giữ READ, bị chặn WRITE/lock/import")
  void removedLecturerRole_retainsReadOnlyOnOldAssignedSection() {
    String otherCourseFac2 = "671dcba5f123456789abc416";
    String oldSecId = "671dcba5f123456789abc417";
    String oldAsmId = "671dcba5f123456789abc418";

    // Chỉ còn role DEAN (thuộc FAC_1), đã gỡ role LECTURER, vẫn nằm trong lecturerIds lớp FAC_2
    UserPrincipal deanOnly =
        UserPrincipal.builder().id("dean1").facultyId(FAC_1).roles(List.of(Role.DEAN)).build();

    lenient()
        .when(courseRepository.findById(otherCourseFac2))
        .thenReturn(Optional.of(Course.builder().id(otherCourseFac2).facultyId(FAC_2).build()));
    when(courseSectionRepository.findById(oldSecId))
        .thenReturn(
            Optional.of(
                CourseSection.builder()
                    .id(oldSecId)
                    .courseId(otherCourseFac2)
                    .lecturerIds(List.of("dean1"))
                    .build()));

    assertThat(authService.canAccessSection(deanOnly, oldSecId, AccessType.READ)).isTrue();
    assertThat(authService.canAccessSection(deanOnly, oldSecId, AccessType.WRITE)).isFalse();
    assertThat(authService.canLockAssessment(deanOnly, oldAsmId)).isFalse();
    assertThat(authService.canManageImportBatch(deanOnly, oldSecId)).isFalse();
  }
}
