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
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.syllabus.CloPiLinkImportResponse;
import com.hcmute.lms.lmsapi.dto.syllabus.CloPiLinkRequest;
import com.hcmute.lms.lmsapi.dto.syllabus.CloPiLinkResponse;
import com.hcmute.lms.lmsapi.enums.ProgramVersionStatus;
import com.hcmute.lms.lmsapi.enums.SyllabusStatus;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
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
import com.hcmute.lms.lmsapi.util.XlsxCsvConverter;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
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
  @Mock private CoverageNotificationReconciler coverageNotifications;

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
  @DisplayName("createLink: Ném CLO_PI_LINK_LOCKED khi đề cương CONFIRMED hoặc phiên bản ACTIVE")
  void createLink_LockedWhenConfirmedOrActive() {
    syllabus = Syllabus.builder().id(syllabusId).status(SyllabusStatus.CONFIRMED).build();
    when(syllabusRepository.findById(syllabusId)).thenReturn(Optional.of(syllabus));
    when(programVersionRepository.findById(programVersionId))
        .thenReturn(
            Optional.of(
                ProgramVersion.builder()
                    .id(programVersionId)
                    .status(ProgramVersionStatus.ACTIVE)
                    .build()));

    assertThatThrownBy(() -> cloPiLinkService.createLink(syllabusId, request))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("CONFIRMED");
  }

  @Test
  @DisplayName("deleteLink: Ném CLO_PI_LINK_LOCKED khi đề cương CONFIRMED hoặc phiên bản ACTIVE")
  void deleteLink_LockedWhenConfirmedOrActive() {
    when(cloPiLinkRepository.findById(linkId)).thenReturn(Optional.of(link));
    when(syllabusRepository.findById(syllabusId))
        .thenReturn(
            Optional.of(
                Syllabus.builder().id(syllabusId).status(SyllabusStatus.CONFIRMED).build()));

    assertThatThrownBy(() -> cloPiLinkService.deleteLink(linkId))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("bị khóa");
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
  void templateShowsOnlyPisAssignedToCourse() throws IOException {
    String courseId = new ObjectId().toHexString();
    syllabus.setCourseId(courseId);
    pi.setCourseIds(List.of(courseId));
    Pi other = Pi.builder().code("PI9.1").courseIds(List.of(new ObjectId().toHexString())).build();
    when(syllabusRepository.findById(syllabusId)).thenReturn(Optional.of(syllabus));
    when(programVersionRepository.findById(programVersionId))
        .thenReturn(Optional.of(ProgramVersion.builder().id(programVersionId).build()));
    when(programCourseRepository.existsByProgramVersionIdAndCourseId(programVersionId, courseId))
        .thenReturn(true);
    when(cloRepository.findBySyllabusIdOrderByCodeAsc(syllabusId))
        .thenReturn(List.of(Clo.builder().code("CLO1").build()));
    when(piRepository.findByProgramVersionIdOrderByCodeAsc(programVersionId))
        .thenReturn(List.of(pi, other));

    AssessmentScoreTemplate csv =
        cloPiLinkService.generateImportTemplate(syllabusId, programVersionId, "csv");
    assertThat(new String(csv.content(), StandardCharsets.UTF_8))
        .contains("PI1.1")
        .doesNotContain("PI9.1");
    AssessmentScoreTemplate xlsx =
        cloPiLinkService.generateImportTemplate(syllabusId, programVersionId, "xlsx");
    assertThat(XlsxCsvConverter.getSheetNames(xlsx.content()))
        .containsExactly("Nhap lieu", "PI tham khao - khong sua");
    try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(xlsx.content()))) {
      assertThat(workbook.getSheet("PI tham khao - khong sua").getProtect()).isTrue();
      assertThat(workbook.getSheet("Nhap lieu").getProtect()).isFalse();
    }
    assertThat(
            new String(
                XlsxCsvConverter.toCsvBySheetName(xlsx.content(), "PI tham khao - khong sua"),
                StandardCharsets.UTF_8))
        .contains("PI1.1")
        .doesNotContain("PI9.1");
  }

  @Test
  void previewRejectsPiNotAssignedToCourse() {
    String courseId = new ObjectId().toHexString();
    syllabus.setCourseId(courseId);
    clo.setCode("CLO1");
    when(syllabusRepository.findById(syllabusId)).thenReturn(Optional.of(syllabus));
    when(programVersionRepository.findById(programVersionId))
        .thenReturn(Optional.of(ProgramVersion.builder().id(programVersionId).build()));
    when(programCourseRepository.existsByProgramVersionIdAndCourseId(programVersionId, courseId))
        .thenReturn(true);
    when(cloRepository.findBySyllabusIdOrderByCodeAsc(syllabusId)).thenReturn(List.of(clo));
    when(piRepository.findByProgramVersionIdOrderByCodeAsc(programVersionId))
        .thenReturn(List.of(pi));
    MockMultipartFile file =
        new MockMultipartFile(
            "file",
            "links.csv",
            "text/csv",
            "cloCode,piCode,linkWeight\nCLO1,PI1.1,0.5\n".getBytes(StandardCharsets.UTF_8));
    assertThatThrownBy(
            () -> cloPiLinkService.previewImportLinks(syllabusId, programVersionId, file))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("không được khai báo");
  }

  @Test
  @DisplayName(
      "previewImportLinks không ghi DB; importLinks chỉ thay thế đúng (syllabusId, programVersionId)")
  void previewAndImportLinks_ReplacesOnlySelectedProgramVersion() {
    String courseId = new ObjectId().toHexString();
    pi.setCourseIds(List.of(courseId));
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
    when(cloPiLinkRepository.existsBySyllabusIdAndProgramVersionId(syllabusId, programVersionId))
        .thenReturn(false);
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

    ArgumentCaptor<List<CloPiLink>> captor = ArgumentCaptor.captor();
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

    when(cloPiLinkRepository.existsBySyllabusIdAndProgramVersionId(syllabusId, programVersionId))
        .thenReturn(true);
    assertThatThrownBy(
            () -> cloPiLinkService.importLinks(syllabusId, programVersionId, validFile, "a"))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("đã được thiết lập và khóa");

    when(programVersionRepository.findById(programVersionId))
        .thenReturn(
            Optional.of(
                ProgramVersion.builder()
                    .id(programVersionId)
                    .status(ProgramVersionStatus.ARCHIVED)
                    .build()));
    assertThatThrownBy(
            () -> cloPiLinkService.importLinks(syllabusId, programVersionId, validFile, "a"))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("ARCHIVED");
  }
}
