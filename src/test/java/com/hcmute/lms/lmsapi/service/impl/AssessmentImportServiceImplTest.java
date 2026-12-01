package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.SyllabusChapter;
import com.hcmute.lms.lmsapi.dto.AssessmentImportMetadata;
import com.hcmute.lms.lmsapi.dto.AssessmentImportPreviewResponse;
import com.hcmute.lms.lmsapi.dto.AssessmentResponse;
import com.hcmute.lms.lmsapi.dto.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.enums.AssessmentPhase;
import com.hcmute.lms.lmsapi.enums.AssessmentScope;
import com.hcmute.lms.lmsapi.enums.AssessmentStatus;
import com.hcmute.lms.lmsapi.enums.AssessmentType;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.mapper.impl.AssessmentMapperImpl;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusChapterRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.util.XlsxCsvConverter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
@DisplayName("AssessmentImportServiceImpl (Import CSV/XLSX + cảnh báo bao phủ CLO theo chương)")
class AssessmentImportServiceImplTest {

  private static final String SYLLABUS = "671dcba5f123456789abc100";
  private static final String SECTION = "671dcba5f123456789abc101";
  private static final String ASSESSMENT_ID = "671dcba5f123456789abc102";
  private static final String CH1 = "671dcba5f123456789abc201";
  private static final String CH2 = "671dcba5f123456789abc202";
  private static final String CLO1 = "671dcba5f123456789abc001";
  private static final String CLO2 = "671dcba5f123456789abc002";

  @Mock private AssessmentRepository assessmentRepository;
  @Mock private SyllabusRepository syllabusRepository;
  @Mock private CourseSectionRepository sectionRepository;
  @Mock private CloRepository cloRepository;
  @Mock private SyllabusChapterRepository chapterRepository;
  @Mock private AuditService auditService;

  private AssessmentImportServiceImpl service;

  @BeforeEach
  void setUp() {
    AssessmentItemValidator validator =
        new AssessmentItemValidator(cloRepository, assessmentRepository);
    AssessmentCoverageCalculator coverageCalculator = new AssessmentCoverageCalculator();
    AssessmentChapterCoverageEvaluator chapterEvaluator =
        new AssessmentChapterCoverageEvaluator(chapterRepository, cloRepository);
    service =
        new AssessmentImportServiceImpl(
            assessmentRepository,
            syllabusRepository,
            sectionRepository,
            cloRepository,
            chapterRepository,
            validator,
            coverageCalculator,
            chapterEvaluator,
            new AssessmentMapperImpl(),
            auditService);
  }

  private void stubSyllabusEntities() {
    Clo clo1 = Clo.builder().id(CLO1).syllabusId(SYLLABUS).code("CLO1").bloomLevel(2).build();
    Clo clo2 = Clo.builder().id(CLO2).syllabusId(SYLLABUS).code("CLO2").bloomLevel(3).build();
    SyllabusChapter ch1 =
        SyllabusChapter.builder()
            .id(CH1)
            .syllabusId(SYLLABUS)
            .code("CH1")
            .title("Chương 1")
            .orderIndex(1)
            .cloIds(List.of(CLO1, CLO2))
            .build();
    SyllabusChapter ch2 =
        SyllabusChapter.builder()
            .id(CH2)
            .syllabusId(SYLLABUS)
            .code("CH2")
            .title("Chương 2")
            .orderIndex(2)
            .cloIds(List.of(CLO2))
            .build();

    when(cloRepository.findBySyllabusIdOrderByCodeAsc(SYLLABUS)).thenReturn(List.of(clo1, clo2));
    when(cloRepository.findAllById(any())).thenReturn(List.of(clo1, clo2));
    when(chapterRepository.findBySyllabusIdOrderByOrderIndexAscCodeAsc(SYLLABUS))
        .thenReturn(List.of(ch1, ch2));
    when(chapterRepository.findAllById(any())).thenReturn(List.of(ch1, ch2));
  }

  @Test
  @DisplayName("Sinh tệp CSV mẫu theo CLO và Chương của đề cương")
  void generateImportTemplateCsv_usesSyllabusClosAndChapters() {
    when(syllabusRepository.existsById(SYLLABUS)).thenReturn(true);
    when(cloRepository.findBySyllabusIdOrderByCodeAsc(SYLLABUS))
        .thenReturn(
            List.of(
                Clo.builder().id(CLO1).syllabusId(SYLLABUS).code("CLO1").build(),
                Clo.builder().id(CLO2).syllabusId(SYLLABUS).code("CLO2").build()));
    when(chapterRepository.findBySyllabusIdOrderByOrderIndexAscCodeAsc(SYLLABUS))
        .thenReturn(
            List.of(SyllabusChapter.builder().id(CH1).syllabusId(SYLLABUS).code("CH1").build()));

    AssessmentScoreTemplate template = service.generateImportTemplateCsv(SYLLABUS);

    String content = new String(template.content(), StandardCharsets.UTF_8);
    assertThat(template.fileName()).isEqualTo("assessment-matrix-template.csv");
    assertThat(content).contains("itemCode,bloomLevel,cloCode,maxScore,cloWeight,chapterCodes");
    assertThat(content).contains("CLO1").contains("CLO2").contains("CH1");
  }

  @Test
  @DisplayName(
      "Import XLSX thiếu CLO của chương: preview hiện cảnh báo, vẫn lưu được bài kèm cảnh báo")
  void importXlsx_missingChapterClo_warnsButStillSaves() {
    stubSyllabusEntities();
    when(sectionRepository.findById(SECTION))
        .thenReturn(Optional.of(CourseSection.builder().id(SECTION).syllabusId(SYLLABUS).build()));
    when(assessmentRepository.existsBySyllabusIdAndSectionIdAndCode(SYLLABUS, SECTION, "KT1"))
        .thenReturn(false);
    when(assessmentRepository.findBySectionId(SECTION)).thenReturn(List.of());
    when(assessmentRepository.save(any(Assessment.class)))
        .thenAnswer(
            inv -> {
              Assessment a = inv.getArgument(0);
              a.setId(ASSESSMENT_ID);
              return a;
            });

    String csv =
        "itemCode,bloomLevel,cloCode,maxScore,cloWeight,chapterCodes\n"
            + "C1,2,CLO1,4,0.5,CH1\n"
            + "C2,3,CLO1,6,0.5,CH1\n";
    byte[] xlsxBytes = XlsxCsvConverter.fromCsv(csv.getBytes(StandardCharsets.UTF_8));
    MockMultipartFile xlsxFile =
        new MockMultipartFile(
            "file",
            "kt1.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            xlsxBytes);
    AssessmentImportMetadata meta =
        AssessmentImportMetadata.builder()
            .code("KT1")
            .name("Kiểm tra chương 1")
            .type(AssessmentType.QUIZ)
            .phase(AssessmentPhase.FORMATIVE)
            .build();

    AssessmentImportPreviewResponse preview = service.previewSectionImport(SECTION, meta, xlsxFile);
    assertThat(preview.getItems()).hasSize(2);
    assertThat(preview.getChapterIds()).containsExactly(CH1);
    assertThat(preview.getChapterCoverage().isCovered()).isFalse();
    assertThat(preview.getChapterCoverage().getMissingCloCodes()).containsExactly("CLO2");
    assertThat(preview.getWarnings()).anyMatch(w -> w.contains("CLO2"));

    AssessmentResponse saved = service.importSectionAssessment(SECTION, meta, xlsxFile);
    assertThat(saved.getId()).isEqualTo(ASSESSMENT_ID);
    assertThat(saved.getChapterIds()).containsExactly(CH1);
    assertThat(saved.getChapterCoverage().isCovered()).isFalse();
    assertThat(saved.getChapterCoverage().getMissingCloCodes()).containsExactly("CLO2");
    verify(assessmentRepository).save(any(Assessment.class));
  }

  @Test
  @DisplayName(
      "Import CSV vào bài đang DRAFT: gộp nhiều CLO trên cùng 1 câu hỏi và bao phủ đủ chương")
  void importItemsIntoExistingDraft_multiCloItem_coveredTrue() {
    stubSyllabusEntities();
    Assessment existing =
        Assessment.builder()
            .id(ASSESSMENT_ID)
            .syllabusId(SYLLABUS)
            .sectionId(SECTION)
            .scope(AssessmentScope.SECTION)
            .code("GK1")
            .name("Giữa kỳ")
            .status(AssessmentStatus.DRAFT)
            .chapterIds(List.of(CH1, CH2))
            .build();
    when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(existing));
    when(assessmentRepository.findBySectionId(SECTION)).thenReturn(List.of(existing));
    when(assessmentRepository.save(any(Assessment.class))).thenAnswer(inv -> inv.getArgument(0));

    String csv =
        "itemCode,bloomLevel,cloCode,maxScore,cloWeight\n"
            + "C1,3,CLO1,3,0.4\n"
            + "C1,3,CLO2,2,0.5\n";
    MockMultipartFile csvFile =
        new MockMultipartFile("file", "gk1.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

    AssessmentResponse updated = service.importItemsIntoAssessment(ASSESSMENT_ID, null, csvFile);

    assertThat(updated.getItems()).hasSize(1);
    assertThat(updated.getItems().get(0).getOutcomeMappings()).hasSize(2);
    assertThat(updated.getChapterCoverage().isCovered()).isTrue();
    assertThat(updated.getChapterCoverage().getMissingCloCodes()).isEmpty();
  }

  @Test
  @DisplayName("Import CSV có CLO không thuộc đề cương -> 422")
  void importCsv_unknownClo_throws422() {
    when(syllabusRepository.existsById(SYLLABUS)).thenReturn(true);
    when(assessmentRepository.existsBySyllabusIdAndScopeAndCode(
            SYLLABUS, AssessmentScope.SYLLABUS_TEMPLATE, "T1"))
        .thenReturn(false);
    when(cloRepository.findBySyllabusIdOrderByCodeAsc(SYLLABUS)).thenReturn(List.of());
    when(chapterRepository.findBySyllabusIdOrderByOrderIndexAscCodeAsc(SYLLABUS))
        .thenReturn(List.of());

    String csv = "itemCode,bloomLevel,cloCode,maxScore\nC1,2,CLO99,5\n";
    MockMultipartFile file =
        new MockMultipartFile("file", "t1.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
    AssessmentImportMetadata meta =
        AssessmentImportMetadata.builder().code("T1").name("Template 1").build();

    assertThatThrownBy(() -> service.previewTemplateImport(SYLLABUS, meta, file))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("CLO99");
  }
}
