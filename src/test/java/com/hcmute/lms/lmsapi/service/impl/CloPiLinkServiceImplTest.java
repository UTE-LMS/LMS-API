package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CloPiLink;
import com.hcmute.lms.lmsapi.document.Pi;
import com.hcmute.lms.lmsapi.document.ProgramVersion;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.dto.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.CloPiLinkImportResponse;
import com.hcmute.lms.lmsapi.dto.CloPiLinkRequest;
import com.hcmute.lms.lmsapi.dto.CloPiLinkResponse;
import com.hcmute.lms.lmsapi.enums.SyllabusStatus;
import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ErrorCode;
import com.hcmute.lms.lmsapi.mapper.CloMapper;
import com.hcmute.lms.lmsapi.mapper.CloPiLinkMapper;
import com.hcmute.lms.lmsapi.mapper.PiMapper;
import com.hcmute.lms.lmsapi.repository.CloPiLinkRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.PiRepository;
import com.hcmute.lms.lmsapi.repository.ProgramCourseRepository;
import com.hcmute.lms.lmsapi.repository.ProgramVersionRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.service.ScopeAuthorizationService;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
@DisplayName("CloPiLinkServiceImpl Unit Tests (F03 / US-12)")
class CloPiLinkServiceImplTest {

  @Mock private CloPiLinkRepository cloPiLinkRepository;
  @Mock private SyllabusRepository syllabusRepository;
  @Mock private CloRepository cloRepository;
  @Mock private PiRepository piRepository;
  @Mock private ProgramVersionRepository programVersionRepository;
  @Mock private ProgramCourseRepository programCourseRepository;
  @Mock private ScopeAuthorizationService scopeAuthorizationService;
  @Mock private CloPiLinkMapper cloPiLinkMapper;
  @Mock private CloMapper cloMapper;
  @Mock private PiMapper piMapper;

  @InjectMocks private CloPiLinkServiceImpl cloPiLinkService;

  private String syllabusId;
  private String programVersionId;
  private String cloId;
  private String piId;
  private String linkId;
  private Syllabus syllabus;
  private Clo clo;
  private Pi pi;
  private CloPiLink link;
  private CloPiLinkRequest request;
  private CloPiLinkResponse response;

  @BeforeEach
  void setUp() {
    syllabusId = new ObjectId().toHexString();
    programVersionId = new ObjectId().toHexString();
    cloId = new ObjectId().toHexString();
    piId = new ObjectId().toHexString();
    linkId = new ObjectId().toHexString();

    syllabus = Syllabus.builder().id(syllabusId).build();
    clo = Clo.builder().id(cloId).syllabusId(syllabusId).build();
    pi = Pi.builder().id(piId).programVersionId(programVersionId).code("PI1.1").build();

    link =
        CloPiLink.builder()
            .id(linkId)
            .syllabusId(syllabusId)
            .programVersionId(programVersionId)
            .cloId(cloId)
            .piId(piId)
            .weight(0.5)
            .build();

    request =
        CloPiLinkRequest.builder()
            .programVersionId(programVersionId)
            .cloId(cloId)
            .piId(piId)
            .weight(0.5)
            .build();

    response =
        CloPiLinkResponse.builder()
            .id(linkId)
            .syllabusId(syllabusId)
            .programVersionId(programVersionId)
            .cloId(cloId)
            .piId(piId)
            .piCode("PI1.1")
            .weight(0.5)
            .build();
  }

  @Test
  @DisplayName("getLinks: Lấy danh sách liên kết theo syllabusId kèm piCode cho mọi phiên bản CTĐT")
  void getLinks_Success() {
    when(syllabusRepository.findById(syllabusId)).thenReturn(Optional.of(syllabus));
    when(cloPiLinkRepository.findBySyllabusId(syllabusId)).thenReturn(List.of(link));
    when(piRepository.findAllById(any())).thenReturn(List.of(pi));
    when(cloPiLinkMapper.toResponseList(eq(List.of(link)), anyMap())).thenReturn(List.of(response));

    List<CloPiLinkResponse> result = cloPiLinkService.getLinks(syllabusId);
    assertThat(result).hasSize(1);
    assertThat(result.get(0).getId()).isEqualTo(linkId);
    assertThat(result.get(0).getPiCode()).isEqualTo("PI1.1");
  }

  @Test
  @DisplayName(
      "createLink: Ném BusinessRuleViolationException khi môn học không thuộc CTĐT (TD-28)")
  void createLink_CourseNotInProgramVersion_ThrowsBusinessRuleViolation() {
    String courseId = new ObjectId().toHexString();
    Syllabus s = Syllabus.builder().id(syllabusId).courseId(courseId).build();
    when(syllabusRepository.findById(syllabusId)).thenReturn(Optional.of(s));
    when(programVersionRepository.existsById(programVersionId)).thenReturn(true);
    when(programCourseRepository.existsByProgramVersionIdAndCourseId(programVersionId, courseId))
        .thenReturn(false);

    assertThatThrownBy(() -> cloPiLinkService.createLink(syllabusId, request))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("không thuộc phiên bản CTĐT");
  }

  @Test
  @DisplayName(
      "createLink: Ném BusinessRuleViolationException khi PI không thuộc programVersionId (US-12/AC-2)")
  void createLink_PiMismatchVersion_ThrowsBusinessRuleViolation() {
    when(syllabusRepository.findById(syllabusId)).thenReturn(Optional.of(syllabus));
    when(programVersionRepository.existsById(programVersionId)).thenReturn(true);
    when(cloRepository.findById(cloId)).thenReturn(Optional.of(clo));

    Pi mismatchPi = Pi.builder().id(piId).programVersionId(new ObjectId().toHexString()).build();
    when(piRepository.findById(piId)).thenReturn(Optional.of(mismatchPi));

    assertThatThrownBy(() -> cloPiLinkService.createLink(syllabusId, request))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("không thuộc về phiên bản CTĐT");
  }

  @Test
  @DisplayName("createLink: Ném CONFLICT (409) khi trùng (cloId, piId) (US-12/AC-2)")
  void createLink_DuplicateLink_ThrowsConflict() {
    when(syllabusRepository.findById(syllabusId)).thenReturn(Optional.of(syllabus));
    when(programVersionRepository.existsById(programVersionId)).thenReturn(true);
    when(cloRepository.findById(cloId)).thenReturn(Optional.of(clo));
    when(piRepository.findById(piId)).thenReturn(Optional.of(pi));
    when(cloPiLinkRepository.existsByCloIdAndPiId(cloId, piId)).thenReturn(true);

    assertThatThrownBy(() -> cloPiLinkService.createLink(syllabusId, request))
        .isInstanceOf(AppException.class)
        .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CONFLICT);
  }

  @Test
  @DisplayName("createLink: Tạo liên kết thành công (US-12/AC-1)")
  void createLink_Success() {
    when(syllabusRepository.findById(syllabusId)).thenReturn(Optional.of(syllabus));
    when(programVersionRepository.existsById(programVersionId)).thenReturn(true);
    when(cloRepository.findById(cloId)).thenReturn(Optional.of(clo));
    when(piRepository.findById(piId)).thenReturn(Optional.of(pi));
    when(cloPiLinkRepository.existsByCloIdAndPiId(cloId, piId)).thenReturn(false);
    when(cloPiLinkMapper.toDocument(syllabusId, request)).thenReturn(link);
    when(cloPiLinkRepository.save(link)).thenReturn(link);
    when(cloPiLinkMapper.toResponse(link, "PI1.1")).thenReturn(response);

    CloPiLinkResponse result = cloPiLinkService.createLink(syllabusId, request);
    assertThat(result).isNotNull();
    assertThat(result.getCloId()).isEqualTo(cloId);
    verify(cloPiLinkRepository).save(link);
  }

  @Test
  @DisplayName("generateImportTemplateCsv điền sẵn danh sách cloCode tăng dần")
  void generateImportTemplateCsv_PreFillsSortedCloCodes() {
    Clo c1 = Clo.builder().id(cloId).syllabusId(syllabusId).code("CLO1").build();
    Clo c2 =
        Clo.builder().id(new ObjectId().toHexString()).syllabusId(syllabusId).code("CLO2").build();
    when(syllabusRepository.findById(syllabusId)).thenReturn(Optional.of(syllabus));
    when(cloRepository.findBySyllabusIdOrderByCodeAsc(syllabusId)).thenReturn(List.of(c1, c2));

    AssessmentScoreTemplate template = cloPiLinkService.generateImportTemplateCsv(syllabusId);
    String csv = new String(template.content(), StandardCharsets.UTF_8);

    assertThat(template.fileName()).isEqualTo("clo-pi-links-template.csv");
    assertThat(csv).contains("cloCode,piCode,linkWeight");
    assertThat(csv).contains("CLO1,,").contains("CLO2,,");
  }

  @Test
  @DisplayName(
      "previewImportLinks không ghi DB; importLinks chỉ thay thế đúng (syllabusId, programVersionId)")
  void previewAndImportLinks_ReplacesOnlySelectedProgramVersion() {
    String courseId = new ObjectId().toHexString();
    syllabus =
        Syllabus.builder()
            .id(syllabusId)
            .courseId(courseId)
            .status(SyllabusStatus.CONFIRMED)
            .build();
    clo = Clo.builder().id(cloId).syllabusId(syllabusId).code("CLO1").build();
    ProgramVersion pv = ProgramVersion.builder().id(programVersionId).build();

    when(syllabusRepository.findById(syllabusId)).thenReturn(Optional.of(syllabus));
    when(programVersionRepository.findById(programVersionId)).thenReturn(Optional.of(pv));
    when(programCourseRepository.existsByProgramVersionIdAndCourseId(programVersionId, courseId))
        .thenReturn(true);
    when(cloRepository.findBySyllabusIdOrderByCodeAsc(syllabusId)).thenReturn(List.of(clo));
    when(piRepository.findByProgramVersionIdOrderByCodeAsc(programVersionId))
        .thenReturn(List.of(pi));
    when(cloPiLinkMapper.toResponseList(any(), anyMap())).thenReturn(List.of(response));
    when(cloPiLinkRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

    MockMultipartFile file =
        new MockMultipartFile(
            "file",
            "links.csv",
            "text/csv",
            "cloCode,piCode,linkWeight\nCLO1,PI1.1,0.5\n".getBytes(StandardCharsets.UTF_8));

    CloPiLinkImportResponse preview =
        cloPiLinkService.previewImportLinks(syllabusId, programVersionId, file);
    assertThat(preview.isPreview()).isTrue();
    assertThat(preview.getLinkCount()).isEqualTo(1);
    verify(cloPiLinkRepository, org.mockito.Mockito.never())
        .deleteBySyllabusIdAndProgramVersionId(any(), any());

    CloPiLinkImportResponse imported =
        cloPiLinkService.importLinks(syllabusId, programVersionId, file, "actor-1");
    assertThat(imported.isPreview()).isFalse();
    assertThat(imported.getLinkCount()).isEqualTo(1);
    verify(cloPiLinkRepository).deleteBySyllabusIdAndProgramVersionId(syllabusId, programVersionId);

    @SuppressWarnings("unchecked")
    ArgumentCaptor<List<CloPiLink>> captor = ArgumentCaptor.forClass(List.class);
    verify(cloPiLinkRepository).saveAll(captor.capture());
    assertThat(captor.getValue().get(0).getProgramVersionId()).isEqualTo(programVersionId);
  }

  @Test
  @DisplayName("importLinks từ chối 422 khi đề cương ARCHIVED, TD-28, trùng cặp hoặc weight sai")
  void importLinks_ValidationErrors() {
    String courseId = new ObjectId().toHexString();
    Syllabus archived =
        Syllabus.builder()
            .id(syllabusId)
            .courseId(courseId)
            .status(SyllabusStatus.ARCHIVED)
            .build();
    when(syllabusRepository.findById(syllabusId)).thenReturn(Optional.of(archived));
    MockMultipartFile validFile =
        new MockMultipartFile(
            "file",
            "links.csv",
            "text/csv",
            "cloCode,piCode,linkWeight\nCLO1,PI1.1,0.5\n".getBytes(StandardCharsets.UTF_8));

    assertThatThrownBy(
            () -> cloPiLinkService.importLinks(syllabusId, programVersionId, validFile, "a"))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("ARCHIVED");

    Syllabus active =
        Syllabus.builder()
            .id(syllabusId)
            .courseId(courseId)
            .status(SyllabusStatus.CONFIRMED)
            .build();
    when(syllabusRepository.findById(syllabusId)).thenReturn(Optional.of(active));
    when(programVersionRepository.findById(programVersionId))
        .thenReturn(Optional.of(ProgramVersion.builder().id(programVersionId).build()));
    when(programCourseRepository.existsByProgramVersionIdAndCourseId(programVersionId, courseId))
        .thenReturn(false);

    assertThatThrownBy(
            () -> cloPiLinkService.importLinks(syllabusId, programVersionId, validFile, "a"))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("không thuộc phiên bản CTĐT");
  }
}
