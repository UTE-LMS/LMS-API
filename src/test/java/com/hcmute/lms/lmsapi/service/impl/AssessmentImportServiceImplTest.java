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
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentImportMetadata;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentImportPreviewResponse;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
            auditService,
            new AssessmentImportParser());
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
            .cloIds(List.of(CLO1, CLO2))
            .build();
    SyllabusChapter ch2 =
        SyllabusChapter.builder()
            .id(CH2)
            .syllabusId(SYLLABUS)
            .code("CH2")
            .title("Chương 2")
            .cloIds(List.of(CLO2))
            .build();

    when(cloRepository.findBySyllabusIdOrderByCodeAsc(SYLLABUS)).thenReturn(List.of(clo1, clo2));
    when(cloRepository.findAllById(any())).thenReturn(List.of(clo1, clo2));
    when(chapterRepository.findAllById(any())).thenReturn(List.of(ch1, ch2));
  }

  @Test
  @DisplayName("Sinh mẫu XLSX 2 sheet (Items + CloWeights) điền sẵn CLO thuộc chapterIds đã chọn")
  void generateImportTemplate_filtersClosBySelectedChapters() {
    when(syllabusRepository.existsById(SYLLABUS)).thenReturn(true);
    Clo clo1 = Clo.builder().id(CLO1).syllabusId(SYLLABUS).code("CLO1").build();
    Clo clo2 = Clo.builder().id(CLO2).syllabusId(SYLLABUS).code("CLO2").build();
    when(cloRepository.findBySyllabusIdOrderByCodeAsc(SYLLABUS)).thenReturn(List.of(clo1, clo2));
    SyllabusChapter ch2 =
        SyllabusChapter.builder()
            .id(CH2)
            .syllabusId(SYLLABUS)
            .code("CH2")
            .cloIds(List.of(CLO2))
            .build();
    when(chapterRepository.findAllById(any())).thenReturn(List.of(ch2));

    AssessmentScoreTemplate xlsx = service.generateImportTemplateXlsx(SYLLABUS, List.of(CH2));
    assertThat(xlsx.fileName()).isEqualTo("assessment-matrix-template.xlsx");
    assertThat(XlsxCsvConverter.getSheetNames(xlsx.content()))
        .containsExactly("Items", "CloWeights");

    String itemsCsv =
        new String(
            XlsxCsvConverter.toCsvBySheetName(xlsx.content(), "Items"), StandardCharsets.UTF_8);
    assertThat(itemsCsv).contains("itemCode,bloomLevel,cloCode,maxScore");
    assertThat(itemsCsv).doesNotContain("cloWeight").doesNotContain("chapterCodes");

    String weightsCsv =
        new String(
            XlsxCsvConverter.toCsvBySheetName(xlsx.content(), "CloWeights"),
            StandardCharsets.UTF_8);
    assertThat(weightsCsv).contains("cloCode,cloWeight").contains("CLO2").doesNotContain("CLO1");

    AssessmentScoreTemplate csvWeights =
        service.generateImportTemplateCsv(SYLLABUS, List.of(CH2), "cloWeights");
    assertThat(csvWeights.fileName()).isEqualTo("assessment-clo-weights-template.csv");
    assertThat(new String(csvWeights.content(), StandardCharsets.UTF_8))
        .contains("cloCode,cloWeight")
        .contains("CLO2,")
        .doesNotContain("CLO1");
  }

  @Test
  @DisplayName(
      "Import XLSX 2 sheet (Items + CloWeights) dùng chapterIds ngoài metadata và cảnh báo CLO thiếu")
  void importXlsx_twoSheets_missingChapterClo_warnsButStillSaves() {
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

    Map<String, byte[]> sheets = new LinkedHashMap<>();
    sheets.put(
        "Items",
        ("itemCode,bloomLevel,cloCode,maxScore\nC1,2,CLO1,4\nC2,3,CLO1,6\n")
            .getBytes(StandardCharsets.UTF_8));
    sheets.put(
        "CloWeights", ("cloCode,cloWeight\nCLO1,0.5\nCLO2,\n").getBytes(StandardCharsets.UTF_8));
    byte[] xlsxBytes = XlsxCsvConverter.fromMultiSheetCsv(sheets);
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
            .chapterIds(List.of(CH1))
            .build();

    AssessmentImportPreviewResponse preview = service.previewSectionImport(SECTION, meta, xlsxFile);
    assertThat(preview.getItems()).hasSize(2);
    assertThat(preview.getCloWeights()).hasSize(1);
    assertThat(preview.getCloWeights().get(0).getWeight()).isEqualTo(0.5);
    assertThat(preview.getChapterIds()).containsExactly(CH1);
    assertThat(preview.getChapterCoverage().isCovered()).isFalse();
    assertThat(preview.getChapterCoverage().getMissingCloCodes()).containsExactly("CLO2");
    assertThat(preview.getWarnings()).anyMatch(w -> w.contains("CLO2"));

    AssessmentResponse saved = service.importSectionAssessment(SECTION, meta, xlsxFile);
    assertThat(saved.getId()).isEqualTo(ASSESSMENT_ID);
    assertThat(saved.getChapterIds()).containsExactly(CH1);
    assertThat(saved.getCloWeights()).hasSize(1);
    verify(assessmentRepository).save(any(Assessment.class));
  }

  @Test
  @DisplayName(
      "Import CSV 2 tệp (Items + cloWeightsFile) vào bài đang DRAFT: gộp nhiều CLO và bao phủ đủ chương")
  void importItemsIntoExistingDraft_twoCsvFiles_coveredTrue() {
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

    String itemsCsv = "itemCode,bloomLevel,cloCode,maxScore\nC1,3,CLO1,3\nC1,3,CLO2,2\n";
    String weightsCsv = "cloCode,cloWeight\nCLO1,0.4\nCLO2,0.5\n";
    MockMultipartFile itemsFile =
        new MockMultipartFile(
            "file", "gk1.csv", "text/csv", itemsCsv.getBytes(StandardCharsets.UTF_8));
    MockMultipartFile weightsFile =
        new MockMultipartFile(
            "cloWeightsFile",
            "gk1-weights.csv",
            "text/csv",
            weightsCsv.getBytes(StandardCharsets.UTF_8));

    AssessmentResponse updated =
        service.importItemsIntoAssessment(ASSESSMENT_ID, null, itemsFile, weightsFile);

    assertThat(updated.getItems()).hasSize(1);
    assertThat(updated.getItems().get(0).getOutcomeMappings()).hasSize(2);
    assertThat(updated.getCloWeights()).hasSize(2);
    assertThat(updated.getChapterCoverage().isCovered()).isTrue();
    assertThat(updated.getChapterCoverage().getMissingCloCodes()).isEmpty();
  }

  @Test
  @DisplayName("Import XLSX thiếu sheet CloWeights hoặc trọng số CLO không khớp câu hỏi -> 422")
  void importXlsx_invalidSheetsOrMismatchedWeights_throws422() {
    when(syllabusRepository.existsById(SYLLABUS)).thenReturn(true);
    when(assessmentRepository.existsBySyllabusIdAndScopeAndCode(
            SYLLABUS, AssessmentScope.SYLLABUS_TEMPLATE, "T1"))
        .thenReturn(false);
    Clo clo1 = Clo.builder().id(CLO1).syllabusId(SYLLABUS).code("CLO1").bloomLevel(2).build();
    Clo clo2 = Clo.builder().id(CLO2).syllabusId(SYLLABUS).code("CLO2").bloomLevel(3).build();
    when(cloRepository.findBySyllabusIdOrderByCodeAsc(SYLLABUS)).thenReturn(List.of(clo1, clo2));

    AssessmentImportMetadata meta =
        AssessmentImportMetadata.builder().code("T1").name("Template 1").build();

    // 1. Multi-sheet XLSX thiếu sheet CloWeights
    Map<String, byte[]> badSheets = new LinkedHashMap<>();
    badSheets.put(
        "Items",
        "itemCode,bloomLevel,cloCode,maxScore\nC1,2,CLO1,5\n".getBytes(StandardCharsets.UTF_8));
    badSheets.put("Other", "col\nval\n".getBytes(StandardCharsets.UTF_8));
    MockMultipartFile badXlsx =
        new MockMultipartFile(
            "file",
            "bad.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            XlsxCsvConverter.fromMultiSheetCsv(badSheets));
    assertThatThrownBy(() -> service.previewTemplateImport(SYLLABUS, meta, badXlsx))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("CloWeights");

    // 2. Sheet CloWeights khai báo trọng số cho CLO2 nhưng câu hỏi chỉ có CLO1
    Map<String, byte[]> extraWeightSheets = new LinkedHashMap<>();
    extraWeightSheets.put(
        "Items",
        "itemCode,bloomLevel,cloCode,maxScore\nC1,2,CLO1,5\n".getBytes(StandardCharsets.UTF_8));
    extraWeightSheets.put(
        "CloWeights", "cloCode,cloWeight\nCLO1,0.5\nCLO2,0.5\n".getBytes(StandardCharsets.UTF_8));
    MockMultipartFile extraWeightXlsx =
        new MockMultipartFile(
            "file",
            "extra.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            XlsxCsvConverter.fromMultiSheetCsv(extraWeightSheets));
    assertThatThrownBy(() -> service.previewTemplateImport(SYLLABUS, meta, extraWeightXlsx))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("CLO2");
  }

  @Test
  @DisplayName("Import CSV có CLO không thuộc đề cương -> 422")
  void importCsv_unknownClo_throws422() {
    when(syllabusRepository.existsById(SYLLABUS)).thenReturn(true);
    when(assessmentRepository.existsBySyllabusIdAndScopeAndCode(
            SYLLABUS, AssessmentScope.SYLLABUS_TEMPLATE, "T1"))
        .thenReturn(false);
    when(cloRepository.findBySyllabusIdOrderByCodeAsc(SYLLABUS)).thenReturn(List.of());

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
