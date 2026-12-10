package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CloPiLink;
import com.hcmute.lms.lmsapi.document.Course;
import com.hcmute.lms.lmsapi.document.Pi;
import com.hcmute.lms.lmsapi.document.Plo;
import com.hcmute.lms.lmsapi.document.Program;
import com.hcmute.lms.lmsapi.document.ProgramVersion;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.dto.SyllabusDetailResponse;
import com.hcmute.lms.lmsapi.mapper.SyllabusMapper;
import com.hcmute.lms.lmsapi.mapper.impl.CloMapperImpl;
import com.hcmute.lms.lmsapi.mapper.impl.CloPiLinkMapperImpl;
import com.hcmute.lms.lmsapi.mapper.impl.PiMapperImpl;
import com.hcmute.lms.lmsapi.mapper.impl.PloMapperImpl;
import com.hcmute.lms.lmsapi.mapper.impl.ProgramVersionMapperImpl;
import com.hcmute.lms.lmsapi.mapper.impl.VerificationMapperImpl;
import com.hcmute.lms.lmsapi.repository.CloPiLinkRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.CourseRepository;
import com.hcmute.lms.lmsapi.repository.PiRepository;
import com.hcmute.lms.lmsapi.repository.PloRepository;
import com.hcmute.lms.lmsapi.repository.ProgramCourseRepository;
import com.hcmute.lms.lmsapi.repository.ProgramRepository;
import com.hcmute.lms.lmsapi.repository.ProgramVersionRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusChapterRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.repository.TermRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName(
    "Syllabus detail tổng hợp nhiều phiên bản CTĐT (#1): một payload, PI có ploCode, link có piCode")
class SyllabusDetailEnrichmentTest {

  private static final String SYLLABUS = "671dcba5f123456789abc100";
  private static final String COURSE = "671dcba5f123456789abc200";
  private static final String PV1 = "671dcba5f123456789abc300";
  private static final String PV2 = "671dcba5f123456789abc301";
  private static final String CLO1 = "671dcba5f123456789abc001";
  private static final String PLO1 = "671dcba5f123456789abc401";
  private static final String PI1 = "671dcba5f123456789abc501";

  @Mock private SyllabusRepository syllabusRepository;
  @Mock private CourseRepository courseRepository;
  @Mock private ProgramVersionRepository programVersionRepository;
  @Mock private ProgramCourseRepository programCourseRepository;
  @Mock private TermRepository termRepository;
  @Mock private CloRepository cloRepository;
  @Mock private SyllabusChapterRepository chapterRepository;
  @Mock private CloPiLinkRepository cloPiLinkRepository;
  @Mock private PiRepository piRepository;
  @Mock private PloRepository ploRepository;
  @Mock private ProgramRepository programRepository;
  @Mock private SyllabusMapper syllabusMapper;
  @Mock private AuditService auditService;

  private SyllabusServiceImpl service;

  @BeforeEach
  void setUp() {
    VerificationMapperImpl verificationMapper = new VerificationMapperImpl();
    service =
        new SyllabusServiceImpl(
            syllabusRepository,
            courseRepository,
            programVersionRepository,
            programCourseRepository,
            termRepository,
            syllabusMapper,
            cloRepository,
            chapterRepository,
            cloPiLinkRepository,
            piRepository,
            ploRepository,
            programRepository,
            new CloMapperImpl(),
            new PiMapperImpl(verificationMapper),
            new PloMapperImpl(verificationMapper),
            new CloPiLinkMapperImpl(),
            new ProgramVersionMapperImpl(verificationMapper));
  }

  private void stubCatalog() {
    Syllabus syllabus = Syllabus.builder().id(SYLLABUS).courseId(COURSE).version("2024.1").build();
    when(syllabusRepository.findById(SYLLABUS)).thenReturn(Optional.of(syllabus));
    when(syllabusMapper.toResponse(any(), any(), any(), any()))
        .thenReturn(
            com.hcmute.lms.lmsapi.dto.SyllabusResponse.builder()
                .id(SYLLABUS)
                .courseId(COURSE)
                .courseCode("TEST101")
                .version("2024.1")
                .build());
    when(courseRepository.findAllById(any()))
        .thenReturn(
            List.of(
                Course.builder().id(COURSE).code("TEST101").name("Học phần thử nghiệm").build()));
    when(cloRepository.findBySyllabusIdOrderByCodeAsc(SYLLABUS))
        .thenReturn(
            List.of(
                Clo.builder().id(CLO1).syllabusId(SYLLABUS).code("CLO1").bloomLevel(2).build()));
    when(chapterRepository.findBySyllabusIdOrderByCodeAsc(SYLLABUS)).thenReturn(List.of());
    when(cloPiLinkRepository.findBySyllabusId(SYLLABUS))
        .thenReturn(
            List.of(
                CloPiLink.builder()
                    .id("671dcba5f123456789abc601")
                    .syllabusId(SYLLABUS)
                    .programVersionId(PV1)
                    .cloId(CLO1)
                    .piId(PI1)
                    .weight(0.5)
                    .build()));
    when(programVersionRepository.findAllById(any()))
        .thenReturn(
            List.of(
                ProgramVersion.builder().id(PV1).programId("prog1").version("2024").build(),
                ProgramVersion.builder().id(PV2).programId("prog1").version("2025").build()));
    when(programRepository.findAllById(any()))
        .thenReturn(
            List.of(
                Program.builder()
                    .id("prog1")
                    .code("CTĐT-THỬ")
                    .name("Chương trình thử nghiệm")
                    .build()));
    when(piRepository.findByProgramVersionIdInOrderByProgramVersionIdAscCodeAsc(any()))
        .thenReturn(
            List.of(Pi.builder().id(PI1).programVersionId(PV1).ploId(PLO1).code("PI1.1").build()));
    when(ploRepository.findByProgramVersionIdInOrderByProgramVersionIdAscCodeAsc(any()))
        .thenReturn(List.of(Plo.builder().id(PLO1).programVersionId(PV1).code("PLO1").build()));
  }

  @Test
  @DisplayName(
      "Không truyền programVersionIds: tự suy từ clo-pi-links, PI có ploCode, link có piCode, PV rỗng vẫn có khối riêng")
  void detail_autoDiscoversProgramVersionsAndEnrichesCodes() {
    stubCatalog();

    SyllabusDetailResponse detail = service.getSyllabusDetail(SYLLABUS, null);

    assertThat(detail.getSyllabus().getCourseCode()).isEqualTo("TEST101");
    assertThat(detail.getClos()).hasSize(1);
    assertThat(detail.getProgramVersions()).hasSize(1);
    SyllabusDetailResponse.ProgramVersionBlock block = detail.getProgramVersions().get(0);
    assertThat(block.getProgramVersion().getId()).isEqualTo(PV1);
    assertThat(block.getProgramVersion().getProgramCode()).isEqualTo("CTĐT-THỬ");
    assertThat(block.getPis()).hasSize(1);
    assertThat(block.getPis().get(0).getPloCode()).isEqualTo("PLO1");
    assertThat(block.getPlos()).hasSize(1);
    assertThat(block.getCloPiLinks()).hasSize(1);
    assertThat(block.getCloPiLinks().get(0).getPiCode()).isEqualTo("PI1.1");
  }

  @Test
  @DisplayName(
      "Truyền programVersionIds tường minh: giữ đúng thứ tự/khối cho từng PV, PV không có link vẫn trả khối rỗng")
  void detail_explicitVersions_includeEmptyBlocks() {
    stubCatalog();

    SyllabusDetailResponse detail = service.getSyllabusDetail(SYLLABUS, List.of(PV2, PV1));

    assertThat(detail.getProgramVersions()).hasSize(2);
    assertThat(detail.getProgramVersions().get(0).getProgramVersion().getId()).isEqualTo(PV2);
    assertThat(detail.getProgramVersions().get(0).getPis()).isEmpty();
    assertThat(detail.getProgramVersions().get(0).getCloPiLinks()).isEmpty();
    assertThat(detail.getProgramVersions().get(1).getProgramVersion().getId()).isEqualTo(PV1);
    assertThat(detail.getProgramVersions().get(1).getPis()).hasSize(1);
  }

  @Test
  @DisplayName("Đề cương không tồn tại -> ResourceNotFoundException")
  void detail_syllabusNotFound() {
    when(syllabusRepository.findById(SYLLABUS)).thenReturn(Optional.empty());

    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> service.getSyllabusDetail(SYLLABUS, null))
        .isInstanceOf(com.hcmute.lms.lmsapi.exception.ResourceNotFoundException.class);
  }
}
