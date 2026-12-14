package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.Course;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Faculty;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.document.User;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.auth.UserResponse;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.section.SectionRequest;
import com.hcmute.lms.lmsapi.dto.section.SectionResponse;
import com.hcmute.lms.lmsapi.dto.section.SectionStatusUpdateRequest;
import com.hcmute.lms.lmsapi.enums.AccessType;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.enums.SectionStatus;
import com.hcmute.lms.lmsapi.enums.SyllabusStatus;
import com.hcmute.lms.lmsapi.enums.TermStatus;
import com.hcmute.lms.lmsapi.enums.UserStatus;
import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ErrorCode;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.mapper.impl.SectionMapperImpl;
import com.hcmute.lms.lmsapi.mapper.impl.UserMapperImpl;
import com.hcmute.lms.lmsapi.repository.CourseRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.FacultyRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.repository.TermRepository;
import com.hcmute.lms.lmsapi.repository.UserRepository;
import com.hcmute.lms.lmsapi.service.AssessmentService;
import com.hcmute.lms.lmsapi.service.CloService;
import com.hcmute.lms.lmsapi.service.CourseService;
import com.hcmute.lms.lmsapi.service.ScopeAuthorizationService;
import com.hcmute.lms.lmsapi.service.SyllabusChapterService;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.AccessDeniedException;

@ExtendWith(MockitoExtension.class)
class SectionServiceImplTest {

  private static final String COURSE_ID = "671dcba5f123456789abc101";
  private static final String SYLLABUS_ID = "671dcba5f123456789abc201";
  private static final String TERM_ID = "671dcba5f123456789abc301";
  private static final String LECTURER_ID = "671dcba5f123456789abc401";
  private static final String SECTION_ID = "671dcba5f123456789abc501";

  @Mock private CourseSectionRepository sectionRepository;
  @Mock private CourseRepository courseRepository;
  @Mock private SyllabusRepository syllabusRepository;
  @Mock private TermRepository termRepository;
  @Mock private UserRepository userRepository;
  @Mock private FacultyRepository facultyRepository;
  @Mock private ScopeAuthorizationService scopeAuthorizationService;
  @Mock private AssessmentService assessmentService;
  @Mock private CloService cloService;
  @Mock private SyllabusChapterService syllabusChapterService;
  @Mock private CourseService courseService;

  private SectionServiceImpl service;

  @BeforeEach
  void setUp() {
    SectionImportHelper sectionImportHelper =
        new SectionImportHelper(
            sectionRepository,
            courseRepository,
            syllabusRepository,
            termRepository,
            userRepository,
            scopeAuthorizationService);
    SectionQueryAssembler queryAssembler =
        new SectionQueryAssembler(
            sectionRepository,
            courseRepository,
            syllabusRepository,
            termRepository,
            userRepository,
            facultyRepository,
            scopeAuthorizationService,
            new SectionMapperImpl(),
            new UserMapperImpl(),
            assessmentService,
            cloService,
            syllabusChapterService,
            courseService);
    service =
        new SectionServiceImpl(
            sectionRepository,
            courseRepository,
            syllabusRepository,
            termRepository,
            userRepository,
            new SectionMapperImpl(),
            sectionImportHelper,
            queryAssembler);
  }

  private SectionRequest request() {
    return SectionRequest.builder()
        .code("SEC-01")
        .courseId(COURSE_ID)
        .syllabusId(SYLLABUS_ID)
        .termId(TERM_ID)
        .lecturerIds(List.of(LECTURER_ID))
        .build();
  }

  private User lecturer(UserStatus status, Role role) {
    return User.builder()
        .id(LECTURER_ID)
        .username("lecturer")
        .fullName("Giảng viên Mẫu")
        .status(status)
        .roles(new ArrayList<>(List.of(role)))
        .build();
  }

  private void stubValidReferences() {
    when(sectionRepository.existsByCode("SEC-01")).thenReturn(false);
    when(courseRepository.findById(COURSE_ID))
        .thenReturn(
            Optional.of(
                Course.builder().id(COURSE_ID).code("CS101").name("Nhập môn CNTT").build()));
    when(syllabusRepository.findById(SYLLABUS_ID))
        .thenReturn(
            Optional.of(
                Syllabus.builder()
                    .id(SYLLABUS_ID)
                    .courseId(COURSE_ID)
                    .version("2026.1")
                    .status(SyllabusStatus.CONFIRMED)
                    .build()));
    when(termRepository.findById(TERM_ID))
        .thenReturn(
            Optional.of(
                Term.builder().id(TERM_ID).code("2026-HK1").status(TermStatus.OPEN).build()));
    when(userRepository.findAllById(List.of(LECTURER_ID)))
        .thenReturn(List.of(lecturer(UserStatus.ACTIVE, Role.LECTURER)));
  }

  @Test
  @DisplayName("US-19/AC-1: mở lớp hợp lệ -> lưu OPEN, sĩ số 0, trả kèm nhãn ngữ cảnh")
  void createSection_success() {
    stubValidReferences();
    when(sectionRepository.save(any(CourseSection.class)))
        .thenAnswer(
            invocation -> {
              CourseSection s = invocation.getArgument(0);
              s.setId(SECTION_ID);
              return s;
            });

    SectionResponse response = service.createSection(request());

    assertThat(response.getId()).isEqualTo(SECTION_ID);
    assertThat(response.getStatus()).isEqualTo(SectionStatus.OPEN);
    assertThat(response.getEnrolledCount()).isZero();
    assertThat(response.getTermCode()).isEqualTo("2026-HK1");
    assertThat(response.getCourseCode()).isEqualTo("CS101");
    assertThat(response.getCourseName()).isEqualTo("Nhập môn CNTT");
    assertThat(response.getSyllabusVersion()).isEqualTo("2026.1");
    assertThat(response.getSyllabusStatus()).isEqualTo(SyllabusStatus.CONFIRMED);
    assertThat(response.getLecturerIds()).containsExactly(LECTURER_ID);
    assertThat(response.getLecturers())
        .extracting(
            SectionResponse.LecturerSummary::getId,
            SectionResponse.LecturerSummary::getUsername,
            SectionResponse.LecturerSummary::getFullName)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple(LECTURER_ID, "lecturer", "Giảng viên Mẫu"));
  }

  @Test
  @DisplayName("US-19/AC-3: trùng mã lớp -> 409, không kiểm tra tham chiếu, không lưu")
  void createSection_duplicateCode() {
    when(sectionRepository.existsByCode("SEC-01")).thenReturn(true);

    assertThatThrownBy(() -> service.createSection(request()))
        .isInstanceOfSatisfying(
            AppException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
    verify(sectionRepository, never()).save(any());
  }

  @Test
  @DisplayName("US-19/AC-3: đua ghi cùng mã (DuplicateKeyException) cũng trả 409")
  void createSection_duplicateKeyRace() {
    stubValidReferences();
    when(sectionRepository.save(any(CourseSection.class)))
        .thenThrow(new DuplicateKeyException("dup"));

    assertThatThrownBy(() -> service.createSection(request()))
        .isInstanceOfSatisfying(
            AppException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
  }

  @Test
  @DisplayName("US-19/AC-2: học phần không tồn tại -> 422")
  void createSection_unknownCourse() {
    when(sectionRepository.existsByCode("SEC-01")).thenReturn(false);
    when(courseRepository.findById(COURSE_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.createSection(request()))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("Học phần không tồn tại");
  }

  @Test
  @DisplayName("US-19/AC-2: đề cương không tồn tại / khác học phần / chưa CONFIRMED -> 422")
  void createSection_syllabusRules() {
    when(sectionRepository.existsByCode("SEC-01")).thenReturn(false);
    when(courseRepository.findById(COURSE_ID))
        .thenReturn(Optional.of(Course.builder().id(COURSE_ID).build()));

    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.createSection(request()))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("Đề cương không tồn tại");

    when(syllabusRepository.findById(SYLLABUS_ID))
        .thenReturn(
            Optional.of(
                Syllabus.builder()
                    .courseId("671dcba5f123456789abc999")
                    .status(SyllabusStatus.CONFIRMED)
                    .build()));
    assertThatThrownBy(() -> service.createSection(request()))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("không thuộc học phần");

    when(syllabusRepository.findById(SYLLABUS_ID))
        .thenReturn(
            Optional.of(
                Syllabus.builder().courseId(COURSE_ID).status(SyllabusStatus.ARCHIVED).build()));
    assertThatThrownBy(() -> service.createSection(request()))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("đã chốt");
  }

  @Test
  @DisplayName("US-19/AC-2: học kỳ không tồn tại hoặc không OPEN -> 422")
  void createSection_termRules() {
    when(sectionRepository.existsByCode("SEC-01")).thenReturn(false);
    when(courseRepository.findById(COURSE_ID))
        .thenReturn(Optional.of(Course.builder().id(COURSE_ID).build()));
    when(syllabusRepository.findById(SYLLABUS_ID))
        .thenReturn(
            Optional.of(
                Syllabus.builder().courseId(COURSE_ID).status(SyllabusStatus.CONFIRMED).build()));

    when(termRepository.findById(TERM_ID)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.createSection(request()))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("Học kỳ không tồn tại");

    when(termRepository.findById(TERM_ID))
        .thenReturn(
            Optional.of(Term.builder().code("2026-HK1").status(TermStatus.SCORE_LOCKED).build()));
    assertThatThrownBy(() -> service.createSection(request()))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("SCORE_LOCKED");
  }

  @Test
  @DisplayName("US-19/AC-2: giảng viên không tồn tại / bị khóa / không có vai trò LECTURER -> 422")
  void createSection_lecturerRules() {
    stubValidReferences();

    when(userRepository.findAllById(List.of(LECTURER_ID))).thenReturn(List.of());
    assertThatThrownBy(() -> service.createSection(request()))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("Giảng viên không tồn tại");

    when(userRepository.findAllById(List.of(LECTURER_ID)))
        .thenReturn(List.of(lecturer(UserStatus.LOCKED, Role.LECTURER)));
    assertThatThrownBy(() -> service.createSection(request()))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("ACTIVE");

    when(userRepository.findAllById(List.of(LECTURER_ID)))
        .thenReturn(List.of(lecturer(UserStatus.ACTIVE, Role.DEAN)));
    assertThatThrownBy(() -> service.createSection(request()))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("LECTURER");
  }

  @Test
  @DisplayName("US-19: đổi trạng thái LOCKED -> OPEN cần lý do; có lý do thì thành công")
  void updateStatus_reopenLockedNeedsReason() {
    CourseSection locked =
        CourseSection.builder().id(SECTION_ID).code("SEC-01").status(SectionStatus.LOCKED).build();
    when(sectionRepository.findById(SECTION_ID)).thenReturn(Optional.of(locked));
    when(sectionRepository.save(any(CourseSection.class))).thenAnswer(i -> i.getArgument(0));

    assertThatThrownBy(
            () ->
                service.updateStatus(
                    SECTION_ID,
                    SectionStatusUpdateRequest.builder().status(SectionStatus.OPEN).build(),
                    "actor"))
        .isInstanceOf(BusinessRuleViolationException.class);
    verify(sectionRepository, never()).save(any());

    SectionResponse response =
        service.updateStatus(
            SECTION_ID,
            SectionStatusUpdateRequest.builder()
                .status(SectionStatus.OPEN)
                .reason("Phúc khảo")
                .build(),
            "actor");
    assertThat(response.getStatus()).isEqualTo(SectionStatus.OPEN);
  }

  @Test
  @DisplayName(
      "Giảng viên (canReopenLocked=false) đóng/khóa lớp được nhưng không thể mở lại từ LOCKED")
  void updateStatus_lecturerCannotReopenLocked() {
    CourseSection open =
        CourseSection.builder().id(SECTION_ID).code("SEC-01").status(SectionStatus.OPEN).build();
    when(sectionRepository.findById(SECTION_ID)).thenReturn(Optional.of(open));
    when(sectionRepository.save(any(CourseSection.class))).thenAnswer(i -> i.getArgument(0));

    SectionResponse closed =
        service.updateStatus(
            SECTION_ID,
            SectionStatusUpdateRequest.builder().status(SectionStatus.CLOSED).build(),
            "gv",
            false);
    assertThat(closed.getStatus()).isEqualTo(SectionStatus.CLOSED);

    SectionResponse locked =
        service.updateStatus(
            SECTION_ID,
            SectionStatusUpdateRequest.builder().status(SectionStatus.LOCKED).build(),
            "gv",
            false);
    assertThat(locked.getStatus()).isEqualTo(SectionStatus.LOCKED);

    assertThatThrownBy(
            () ->
                service.updateStatus(
                    SECTION_ID,
                    SectionStatusUpdateRequest.builder()
                        .status(SectionStatus.OPEN)
                        .reason("Xin mở lại")
                        .build(),
                    "gv",
                    false))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
  }

  @Test
  @DisplayName("US-19: đổi sang đúng trạng thái hiện tại là no-op (không ghi)")
  void updateStatus_sameStatusNoOp() {
    when(sectionRepository.findById(SECTION_ID))
        .thenReturn(
            Optional.of(CourseSection.builder().id(SECTION_ID).status(SectionStatus.OPEN).build()));

    SectionResponse response =
        service.updateStatus(
            SECTION_ID,
            SectionStatusUpdateRequest.builder().status(SectionStatus.OPEN).build(),
            "actor");

    assertThat(response.getStatus()).isEqualTo(SectionStatus.OPEN);
    verify(sectionRepository, never()).save(any());
  }

  @Test
  @DisplayName("US-19/AC-4: getSections chỉ trả lớp người gọi đọc/quản lý được, sắp theo mã")
  void getSections_filtersByAuthorization() {
    CourseSection visibleB =
        CourseSection.builder().id("b").code("SEC-B").courseId(COURSE_ID).build();
    CourseSection visibleA =
        CourseSection.builder().id("a").code("SEC-A").courseId(COURSE_ID).build();
    CourseSection hidden =
        CourseSection.builder().id("c").code("SEC-C").courseId("671dcba5f123456789abc999").build();
    UserPrincipal principal = UserPrincipal.builder().id(LECTURER_ID).username("u").build();
    when(sectionRepository.findAll()).thenReturn(List.of(visibleB, hidden, visibleA));
    when(scopeAuthorizationService.canAccessLoadedSection(principal, visibleB, AccessType.READ))
        .thenReturn(true);
    when(scopeAuthorizationService.canAccessLoadedSection(principal, visibleA, AccessType.READ))
        .thenReturn(false);
    when(scopeAuthorizationService.canManageCourseSections(principal, COURSE_ID)).thenReturn(true);
    when(scopeAuthorizationService.canAccessLoadedSection(principal, hidden, AccessType.READ))
        .thenReturn(false);
    when(scopeAuthorizationService.canManageCourseSections(principal, "671dcba5f123456789abc999"))
        .thenReturn(false);

    PageResponse<SectionResponse> result =
        service.getSections(principal, null, null, null, null, null, 0, 20);

    assertThat(result.getContent())
        .extracting(SectionResponse::getCode)
        .containsExactly("SEC-A", "SEC-B");
    assertThat(result.getTotalElements()).isEqualTo(2);
    assertThat(result.isLast()).isTrue();
  }

  @Test
  @DisplayName("US-19: bộ lọc dùng đúng truy vấn theo học kỳ/học phần; ID lọc sai -> 400")
  void getSections_filterQueries() {
    UserPrincipal principal = UserPrincipal.builder().id(LECTURER_ID).username("u").build();
    when(sectionRepository.findByTermIdAndCourseId(TERM_ID, COURSE_ID)).thenReturn(List.of());
    when(sectionRepository.findByTermId(TERM_ID)).thenReturn(List.of());
    when(sectionRepository.findByCourseId(COURSE_ID)).thenReturn(List.of());

    assertThat(
            service
                .getSections(principal, null, TERM_ID, COURSE_ID, null, null, 0, 20)
                .getContent())
        .isEmpty();
    assertThat(service.getSections(principal, null, TERM_ID, " ", null, null, 0, 20).getContent())
        .isEmpty();
    assertThat(
            service.getSections(principal, null, null, COURSE_ID, null, null, 0, 20).getContent())
        .isEmpty();
    verify(sectionRepository).findByTermIdAndCourseId(TERM_ID, COURSE_ID);
    verify(sectionRepository).findByTermId(TERM_ID);
    verify(sectionRepository).findByCourseId(COURSE_ID);

    assertThatThrownBy(
            () -> service.getSections(principal, null, "bad-id", null, null, null, 0, 20))
        .isInstanceOfSatisfying(
            AppException.class,
            ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR));
    assertThatThrownBy(() -> service.getSections(principal, null, null, null, null, null, -1, 20))
        .isInstanceOfSatisfying(
            AppException.class,
            ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR));
  }

  @Test
  @DisplayName(
      "getSections: lọc theo academicYear trả lớp thuộc các kỳ trong năm học; năm trống trả rỗng")
  void getSections_filterByAcademicYear() {
    UserPrincipal principal = UserPrincipal.builder().id(LECTURER_ID).username("u").build();
    Term k1 = Term.builder().id(TERM_ID).code("2025-2026-HK1").academicYear("2025-2026").build();
    String term2Id = "671dcba5f123456789abc202";
    Term k2 = Term.builder().id(term2Id).code("2025-2026-HK2").academicYear("2025-2026").build();
    CourseSection s1 =
        CourseSection.builder().id("s1").code("SEC-01").termId(TERM_ID).courseId(COURSE_ID).build();

    when(termRepository.findByAcademicYearOrderBySemesterAsc("2025-2026"))
        .thenReturn(List.of(k1, k2));
    when(sectionRepository.findByTermIdIn(List.of(TERM_ID, term2Id))).thenReturn(List.of(s1));
    when(scopeAuthorizationService.canAccessLoadedSection(principal, s1, AccessType.READ))
        .thenReturn(true);

    PageResponse<SectionResponse> found =
        service.getSections(principal, "2025-2026", null, null, null, null, 0, 20);
    assertThat(found.getContent()).extracting(SectionResponse::getCode).containsExactly("SEC-01");

    when(termRepository.findByAcademicYearOrderBySemesterAsc("2099-2100")).thenReturn(List.of());
    PageResponse<SectionResponse> empty =
        service.getSections(principal, "2099-2100", null, null, null, null, 0, 20);
    assertThat(empty.getContent()).isEmpty();
  }

  @Test
  @DisplayName(
      "getSections: lọc lecturerIds hỗ trợ nhiều ID/dấu phẩy, AND với lọc khác, kiểm tra quyền và 400")
  void getSections_filterByLecturerIdsAndRoles() {
    String lec2 = "671dcba5f123456789abc402";
    String adminId = "671dcba5f123456789abc499";
    String deanId = "671dcba5f123456789abc488";
    UserPrincipal adminPrincipal =
        UserPrincipal.builder()
            .id(adminId)
            .username("admin")
            .roles(List.of(Role.ADMIN, Role.LECTURER))
            .build();
    UserPrincipal deanPrincipal =
        UserPrincipal.builder()
            .id(deanId)
            .username("dean")
            .facultyId("fac1")
            .roles(List.of(Role.DEAN))
            .build();
    UserPrincipal pureLecturer =
        UserPrincipal.builder()
            .id(LECTURER_ID)
            .username("lec1")
            .roles(List.of(Role.LECTURER))
            .build();

    CourseSection s1 =
        CourseSection.builder()
            .id("s1")
            .code("SEC-01")
            .courseId(COURSE_ID)
            .termId(TERM_ID)
            .lecturerIds(List.of(LECTURER_ID))
            .build();
    CourseSection s2 =
        CourseSection.builder()
            .id("s2")
            .code("SEC-02")
            .courseId(COURSE_ID)
            .termId(TERM_ID)
            .lecturerIds(List.of(lec2, deanId))
            .build();
    CourseSection s3 =
        CourseSection.builder()
            .id("s3")
            .code("SEC-03")
            .courseId("671dcba5f123456789abc999")
            .termId(TERM_ID)
            .lecturerIds(List.of(lec2))
            .build();

    // ADMIN kiêm LECTURER lọc nhiều lecturerIds phân cách dấu phẩy + phần tử rỗng, kèm phân trang
    when(sectionRepository.findByLecturerIdsIn(Set.of(LECTURER_ID, lec2)))
        .thenReturn(List.of(s3, s2, s1));
    when(scopeAuthorizationService.canAccessLoadedSection(adminPrincipal, s1, AccessType.READ))
        .thenReturn(true);
    when(scopeAuthorizationService.canAccessLoadedSection(adminPrincipal, s2, AccessType.READ))
        .thenReturn(true);
    when(scopeAuthorizationService.canAccessLoadedSection(adminPrincipal, s3, AccessType.READ))
        .thenReturn(true);

    PageResponse<SectionResponse> adminPaged =
        service.getSections(
            adminPrincipal,
            null,
            null,
            null,
            List.of(" " + LECTURER_ID + " , , " + lec2 + " "),
            null,
            0,
            2);
    assertThat(adminPaged.getTotalElements()).isEqualTo(3);
    assertThat(adminPaged.getTotalPages()).isEqualTo(2);
    assertThat(adminPaged.isLast()).isFalse();
    assertThat(adminPaged.getContent())
        .extracting(SectionResponse::getCode)
        .containsExactly("SEC-01", "SEC-02");

    // Kết hợp AND với termId và search
    when(sectionRepository.findByTermId(TERM_ID)).thenReturn(List.of(s1, s2, s3));
    PageResponse<SectionResponse> adminAnd =
        service.getSections(adminPrincipal, null, TERM_ID, null, List.of(lec2), "SEC-02", 0, 20);
    assertThat(adminAnd.getContent())
        .extracting(SectionResponse::getCode)
        .containsExactly("SEC-02");

    // DEAN lọc theo selfId & otherId: chỉ thấy lớp đọc được/trong phạm vi Khoa
    when(sectionRepository.findByLecturerIdsIn(Set.of(deanId))).thenReturn(List.of(s2));
    when(scopeAuthorizationService.canAccessLoadedSection(deanPrincipal, s2, AccessType.READ))
        .thenReturn(true);
    assertThat(
            service
                .getSections(deanPrincipal, null, null, null, List.of(deanId), null, 0, 20)
                .getContent())
        .extracting(SectionResponse::getCode)
        .containsExactly("SEC-02");

    when(sectionRepository.findByLecturerIdsIn(Set.of(lec2))).thenReturn(List.of(s2, s3));
    when(scopeAuthorizationService.canAccessLoadedSection(deanPrincipal, s2, AccessType.READ))
        .thenReturn(false);
    when(scopeAuthorizationService.canManageCourseSections(deanPrincipal, COURSE_ID))
        .thenReturn(true);
    when(scopeAuthorizationService.canAccessLoadedSection(deanPrincipal, s3, AccessType.READ))
        .thenReturn(false);
    when(scopeAuthorizationService.canManageCourseSections(
            deanPrincipal, "671dcba5f123456789abc999"))
        .thenReturn(false);
    assertThat(
            service
                .getSections(deanPrincipal, null, null, null, List.of(lec2), null, 0, 20)
                .getContent())
        .extracting(SectionResponse::getCode)
        .containsExactly("SEC-02");

    // LECTURER thuần lọc chính mình -> 200 OK; lọc GV khác -> 403 AccessDeniedException
    when(sectionRepository.findByLecturerIdsIn(Set.of(LECTURER_ID))).thenReturn(List.of(s1));
    when(scopeAuthorizationService.canAccessLoadedSection(pureLecturer, s1, AccessType.READ))
        .thenReturn(true);
    assertThat(
            service
                .getSections(pureLecturer, null, null, null, List.of(LECTURER_ID), null, 0, 20)
                .getContent())
        .extracting(SectionResponse::getCode)
        .containsExactly("SEC-01");

    assertThatThrownBy(
            () ->
                service.getSections(
                    pureLecturer, null, null, null, List.of(LECTURER_ID, lec2), null, 0, 20))
        .isInstanceOf(AccessDeniedException.class);

    // Định dạng ObjectId không hợp lệ -> 400 VALIDATION_ERROR (kể cả với LECTURER thuần)
    assertThatThrownBy(
            () ->
                service.getSections(
                    pureLecturer, null, null, null, List.of(LECTURER_ID, "not-oid"), null, 0, 20))
        .isInstanceOfSatisfying(
            AppException.class,
            ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR));
  }

  @Test
  @DisplayName("getSection: không tồn tại -> 404; ID sai định dạng -> 400")
  void getSection_notFoundAndInvalid() {
    when(sectionRepository.findById(SECTION_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getSection(SECTION_ID))
        .isInstanceOf(ResourceNotFoundException.class);
    assertThatThrownBy(() -> service.getSection("bad"))
        .isInstanceOfSatisfying(
            AppException.class,
            ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR));
  }

  @Test
  @DisplayName("getActiveLecturers: sắp xếp theo tên, lọc theo facultyId, ID sai -> 400")
  void getActiveLecturers_sortedFilteredAndValidated() {
    String facultyA = "671dcba5f123456789abc601";
    String facultyB = "671dcba5f123456789abc602";
    User zed =
        User.builder()
            .id("671dcba5f123456789abc402")
            .username("gv_zed")
            .fullName("Zed Lecturer")
            .facultyId(facultyB)
            .status(UserStatus.ACTIVE)
            .roles(List.of(Role.LECTURER))
            .build();
    User an =
        User.builder()
            .id(LECTURER_ID)
            .username("gv_an")
            .fullName("An Lecturer")
            .facultyId(facultyA)
            .status(UserStatus.ACTIVE)
            .roles(List.of(Role.LECTURER))
            .build();
    when(userRepository.findByRolesContainingAndStatus(Role.LECTURER, UserStatus.ACTIVE))
        .thenReturn(List.of(zed, an));
    when(facultyRepository.findAllById(any()))
        .thenReturn(
            List.of(
                Faculty.builder().id(facultyA).code("FIT").name("Khoa CNTT").build(),
                Faculty.builder().id(facultyB).code("FAS").name("Khoa KHUD").build()));

    List<UserResponse> all = service.getActiveLecturers(null);
    assertThat(all).extracting(UserResponse::getUsername).containsExactly("gv_an", "gv_zed");
    assertThat(all).extracting(UserResponse::getFacultyCode).containsExactly("FIT", "FAS");

    assertThat(service.getActiveLecturers(facultyA))
        .extracting(UserResponse::getUsername)
        .containsExactly("gv_an");

    assertThatThrownBy(() -> service.getActiveLecturers("bad-faculty-id"))
        .isInstanceOfSatisfying(
            AppException.class,
            ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR));
  }

  @Test
  @DisplayName("getSections: nạp tên giảng viên 1 lần batch, giữ tên cả giảng viên LOCKED")
  void getSections_populatesLecturerSummariesInSingleBatch() {
    String lockedId = "671dcba5f123456789abc499";
    CourseSection s1 =
        CourseSection.builder()
            .id("s1")
            .code("SEC-01")
            .courseId(COURSE_ID)
            .lecturerIds(List.of(LECTURER_ID, lockedId))
            .build();
    CourseSection s2 =
        CourseSection.builder()
            .id("s2")
            .code("SEC-02")
            .courseId(COURSE_ID)
            .lecturerIds(List.of(LECTURER_ID))
            .build();
    UserPrincipal principal = UserPrincipal.builder().id(LECTURER_ID).username("u").build();

    when(sectionRepository.findAll()).thenReturn(List.of(s2, s1));
    when(scopeAuthorizationService.canAccessLoadedSection(any(), any(), any())).thenReturn(true);
    when(userRepository.findAllById(any()))
        .thenReturn(
            List.of(
                lecturer(UserStatus.ACTIVE, Role.LECTURER),
                User.builder()
                    .id(lockedId)
                    .username("gv_locked")
                    .fullName("GV Đã Khóa")
                    .status(UserStatus.LOCKED)
                    .build()));

    PageResponse<SectionResponse> result =
        service.getSections(principal, null, null, null, null, null, 0, 20);

    verify(userRepository).findAllById(any());
    assertThat(result.getContent()).hasSize(2);
    assertThat(result.getContent().get(0).getLecturers())
        .extracting(SectionResponse.LecturerSummary::getFullName)
        .containsExactly("Giảng viên Mẫu", "GV Đã Khóa");
    assertThat(result.getContent().get(1).getLecturers())
        .extracting(SectionResponse.LecturerSummary::getUsername)
        .containsExactly("lecturer");
  }

  private CourseSection workspaceSection() {
    return CourseSection.builder()
        .id(SECTION_ID)
        .code("SEC-01")
        .courseId(COURSE_ID)
        .syllabusId(SYLLABUS_ID)
        .termId(TERM_ID)
        .lecturerIds(List.of(LECTURER_ID))
        .enrolledCount(0)
        .status(SectionStatus.OPEN)
        .build();
  }

  private void stubWorkspaceSection() {
    when(sectionRepository.findById(SECTION_ID)).thenReturn(Optional.of(workspaceSection()));
    when(userRepository.findAllById(any())).thenReturn(List.of());
    when(termRepository.findById(TERM_ID))
        .thenReturn(
            Optional.of(
                Term.builder().id(TERM_ID).code("2026-HK1").status(TermStatus.OPEN).build()));
    when(courseRepository.findById(COURSE_ID))
        .thenReturn(
            Optional.of(
                Course.builder().id(COURSE_ID).code("CS101").name("Nhập môn CNTT").build()));
    when(syllabusRepository.findById(SYLLABUS_ID))
        .thenReturn(
            Optional.of(
                Syllabus.builder()
                    .id(SYLLABUS_ID)
                    .courseId(COURSE_ID)
                    .version("2026.1")
                    .status(SyllabusStatus.CONFIRMED)
                    .build()));
  }

  @Test
  @DisplayName(
      "assessments-workspace (#4): có READ đề cương -> templates được nạp cùng assessments/chapters/clos/course")
  void assessmentsWorkspace_withSyllabusRead_includesTemplates() {
    stubWorkspaceSection();
    UserPrincipal principal = UserPrincipal.builder().id(LECTURER_ID).username("u").build();
    when(assessmentService.getSectionAssessments(SECTION_ID)).thenReturn(List.of());
    when(scopeAuthorizationService.canAccessSyllabus(principal, SYLLABUS_ID, AccessType.READ))
        .thenReturn(true);
    when(assessmentService.getTemplates(SYLLABUS_ID))
        .thenReturn(
            List.of(
                com.hcmute.lms.lmsapi.dto.assessment.AssessmentResponse.builder()
                    .id("671dcba5f123456789abc601")
                    .code("T1")
                    .build()));
    when(syllabusChapterService.getChapters(SYLLABUS_ID)).thenReturn(List.of());
    when(cloService.getClos(SYLLABUS_ID))
        .thenReturn(
            List.of(
                com.hcmute.lms.lmsapi.dto.syllabus.CloResponse.builder()
                    .id("671dcba5f123456789abc001")
                    .code("CLO1")
                    .build()));
    when(courseService.getCourseById(COURSE_ID))
        .thenReturn(
            com.hcmute.lms.lmsapi.dto.syllabus.CourseResponse.builder()
                .id(COURSE_ID)
                .code("CS101")
                .build());

    var workspace = service.getAssessmentsWorkspace(SECTION_ID, principal);

    assertThat(workspace.getSection().getCode()).isEqualTo("SEC-01");
    assertThat(workspace.getTemplates()).hasSize(1);
    assertThat(workspace.getClos()).hasSize(1);
    assertThat(workspace.getCourse().getCode()).isEqualTo("CS101");
  }

  @Test
  @DisplayName(
      "assessments-workspace (#4): thiếu READ đề cương -> templates rỗng, phần còn lại vẫn trả (không hở quyền, không chặn workspace)")
  void assessmentsWorkspace_withoutSyllabusRead_templatesEmpty() {
    stubWorkspaceSection();
    UserPrincipal principal = UserPrincipal.builder().id(LECTURER_ID).username("u").build();
    when(assessmentService.getSectionAssessments(SECTION_ID)).thenReturn(List.of());
    when(scopeAuthorizationService.canAccessSyllabus(principal, SYLLABUS_ID, AccessType.READ))
        .thenReturn(false);
    when(syllabusChapterService.getChapters(SYLLABUS_ID)).thenReturn(List.of());
    when(cloService.getClos(SYLLABUS_ID)).thenReturn(List.of());
    when(courseService.getCourseById(COURSE_ID))
        .thenReturn(
            com.hcmute.lms.lmsapi.dto.syllabus.CourseResponse.builder()
                .id(COURSE_ID)
                .code("CS101")
                .build());

    var workspace = service.getAssessmentsWorkspace(SECTION_ID, principal);

    assertThat(workspace.getTemplates()).isEmpty();
    verify(assessmentService, never()).getTemplates(any());
    assertThat(workspace.getSection().getCode()).isEqualTo("SEC-01");
    assertThat(workspace.getCourse().getCode()).isEqualTo("CS101");
  }
}
