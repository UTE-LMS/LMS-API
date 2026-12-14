package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CloPiLink;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.document.SyllabusChapter;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.syllabus.CloResponse;
import com.hcmute.lms.lmsapi.dto.syllabus.SyllabusCsvImportResponse;
import com.hcmute.lms.lmsapi.enums.SyllabusStatus;
import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.mapper.CloMapper;
import com.hcmute.lms.lmsapi.mapper.CloPiLinkMapper;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CloPiLinkRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.CourseRepository;
import com.hcmute.lms.lmsapi.repository.PiRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusChapterRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.util.ImportTemplateResponses;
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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
@DisplayName("SyllabusImportServiceImpl: import gộp CLO + Chương (Excel 2 sheet / CSV 2 tệp)")
class SyllabusImportServiceImplTest {

  private static final String COURSE_ID = "671dcba5f123456789abc021";
  private static final String SYL_ID = "671dcba5f123456789abc022";
  private static final String PV_ID = "671dcba5f123456789abc023";
  private static final String OLD_CLO1_ID = "671dcba5f123456789abc031";
  private static final String OLD_CLO2_ID = "671dcba5f123456789abc032";
  private static final String NEW_CLO1_ID = "671dcba5f123456789abc041";
  private static final String NEW_CLO2_ID = "671dcba5f123456789abc042";
  private static final String CH1_ID = "671dcba5f123456789abc051";
  private static final String CH2_ID = "671dcba5f123456789abc052";

  @Mock private CourseRepository courseRepository;
  @Mock private SyllabusRepository syllabusRepository;
  @Mock private CloRepository cloRepository;
  @Mock private CloPiLinkRepository cloPiLinkRepository;
  @Mock private PiRepository piRepository;
  @Mock private SyllabusChapterRepository syllabusChapterRepository;
  @Mock private AssessmentRepository assessmentRepository;
  @Mock private CloMapper cloMapper;
  @Mock private CloPiLinkMapper cloPiLinkMapper;
  @Mock private AuditService auditService;
  private SyllabusImportServiceImpl syllabusImportService;

  @BeforeEach
  void setUp() {
    syllabusImportService =
        new SyllabusImportServiceImpl(
            courseRepository,
            syllabusRepository,
            cloRepository,
            cloPiLinkRepository,
            piRepository,
            syllabusChapterRepository,
            assessmentRepository,
            cloMapper,
            cloPiLinkMapper,
            auditService,
            new SyllabusImportParser());
    lenient().when(courseRepository.existsById(COURSE_ID)).thenReturn(true);
    lenient()
        .when(syllabusRepository.save(any(Syllabus.class)))
        .thenAnswer(
            inv -> {
              Syllabus s = inv.getArgument(0);
              if (s.getId() == null) {
                s.setId(SYL_ID);
              }
              return s;
            });
    lenient()
        .when(cloMapper.toResponseList(anyList()))
        .thenAnswer(
            inv ->
                inv.<List<Clo>>getArgument(0).stream()
                    .map(c -> CloResponse.builder().id(c.getId()).code(c.getCode()).build())
                    .toList());
  }

  private MockMultipartFile csvFile(String partName, String filename, String content) {
    return new MockMultipartFile(
        partName, filename, "text/csv", content.getBytes(StandardCharsets.UTF_8));
  }

  private MockMultipartFile xlsxWorkbook(Map<String, String> sheets) {
    Map<String, byte[]> bytesMap = new LinkedHashMap<>();
    sheets.forEach((k, v) -> bytesMap.put(k, v.getBytes(StandardCharsets.UTF_8)));
    return new MockMultipartFile(
        "file",
        "syllabus.xlsx",
        ImportTemplateResponses.XLSX_MEDIA_TYPE,
        XlsxCsvConverter.fromMultiSheetCsv(bytesMap));
  }

  @Test
  @DisplayName("Sinh template CSV (part=clos / chapters / mặc định) và XLSX 2 sheet")
  void generateTemplates_csvPartsAndMultiSheetXlsx() {
    AssessmentScoreTemplate closTemplate = syllabusImportService.generateTemplateCsv(null);
    assertThat(closTemplate.fileName()).isEqualTo("syllabus-clo-template.csv");
    assertThat(new String(closTemplate.content(), StandardCharsets.UTF_8))
        .contains("cloCode,cloDescription,bloomLevel,defaultPassThreshold");

    AssessmentScoreTemplate chaptersTemplate =
        syllabusImportService.generateTemplateCsv("chapters");
    assertThat(chaptersTemplate.fileName()).isEqualTo("syllabus-chapters-template.csv");
    assertThat(new String(chaptersTemplate.content(), StandardCharsets.UTF_8))
        .contains("code,title,description,cloCodes")
        .contains("CH1")
        .contains("CLO3");

    assertThatThrownBy(() -> syllabusImportService.generateTemplateCsv("other"))
        .isInstanceOf(AppException.class)
        .hasMessageContaining("part");

    AssessmentScoreTemplate xlsx = syllabusImportService.generateTemplateXlsx();
    assertThat(xlsx.fileName()).isEqualTo("syllabus-template.xlsx");
    assertThat(XlsxCsvConverter.getSheetNames(xlsx.content())).containsExactly("CLOs", "Chapters");
  }

  @Test
  @DisplayName("Import đề cương mới từ .xlsx 2 sheet CLOs và Chapters")
  void importNewSyllabus_xlsxTwoSheets_success() {
    when(syllabusRepository.findByCourseIdAndVersion(COURSE_ID, "2026.1"))
        .thenReturn(Optional.empty());
    when(cloRepository.saveAll(anyList()))
        .thenAnswer(
            inv -> {
              List<Clo> list = inv.getArgument(0);
              list.get(0).setId(NEW_CLO1_ID);
              list.get(1).setId(NEW_CLO2_ID);
              return list;
            });
    when(syllabusChapterRepository.saveAll(anyList()))
        .thenAnswer(
            inv -> {
              List<SyllabusChapter> list = inv.getArgument(0);
              list.get(0).setId(CH1_ID);
              list.get(1).setId(CH2_ID);
              return list;
            });

    MockMultipartFile xlsx =
        xlsxWorkbook(
            Map.of(
                "CLOs",
                "cloCode,cloDescription,bloomLevel,defaultPassThreshold\n"
                    + "CLO1,Mô tả 1,2,0.6\n"
                    + "CLO2,Mô tả 2,3,0.6\n",
                "Chapters",
                "code,title,description,cloCodes\n"
                    + "CH1,Chương 1,Tổng quan,CLO1\n"
                    + "CH2,Chương 2,Ứng dụng,clo1;CLO2\n"));

    SyllabusCsvImportResponse res =
        syllabusImportService.importSyllabusCsv(COURSE_ID, "2026.1", null, xlsx, null, "actor-1");

    assertThat(res.getSyllabusId()).isEqualTo(SYL_ID);
    assertThat(res.getCloCount()).isEqualTo(2);
    assertThat(res.getChapterCount()).isEqualTo(2);
    assertThat(res.getChapters()).hasSize(2);
    assertThat(res.getChapters().get(1).getCloIds()).containsExactly(NEW_CLO1_ID, NEW_CLO2_ID);
  }

  @Test
  @DisplayName("Import đề cương mới từ 2 tệp CSV và trả danh sách chương kèm CLO")
  void importNewSyllabus_twoCsvFiles_success() {
    when(syllabusRepository.findByCourseIdAndVersion(COURSE_ID, "2026.1"))
        .thenReturn(Optional.empty());
    when(cloRepository.saveAll(anyList()))
        .thenAnswer(
            inv -> {
              List<Clo> list = inv.getArgument(0);
              list.get(0).setId(NEW_CLO1_ID);
              return list;
            });
    when(syllabusChapterRepository.saveAll(anyList()))
        .thenAnswer(
            inv -> {
              List<SyllabusChapter> list = inv.getArgument(0);
              list.get(0).setId(CH1_ID);
              return list;
            });

    MockMultipartFile closCsv =
        csvFile(
            "file",
            "clos.csv",
            "cloCode,cloDescription,bloomLevel,defaultPassThreshold\nCLO1,Mô tả,3,0.6\n");
    MockMultipartFile chaptersCsv =
        csvFile(
            "chaptersFile",
            "chapters.csv",
            "code,title,description,cloCodes\nCH1,Chương 1,Mô tả,CLO1\n");

    SyllabusCsvImportResponse res =
        syllabusImportService.importSyllabusCsv(
            COURSE_ID, "2026.1", null, closCsv, chaptersCsv, "actor-1");

    assertThat(res.getCloCount()).isEqualTo(1);
    assertThat(res.getChapterCount()).isEqualTo(1);
    assertThat(res.getChapters().get(0).getClos().get(0).getCode()).isEqualTo("CLO1");
  }

  @Test
  @DisplayName("Re-import: remap clo_pi_links, giữ nguyên ID chương trùng mã và xóa chương thừa")
  void reimportSyllabus_remapsLinksAndUpsertsChaptersPreservingId() {
    Syllabus existing =
        Syllabus.builder()
            .id(SYL_ID)
            .courseId(COURSE_ID)
            .version("2026.1")
            .status(SyllabusStatus.CONFIRMED)
            .build();
    Clo oldClo1 = Clo.builder().id(OLD_CLO1_ID).syllabusId(SYL_ID).code("CLO1").build();
    CloPiLink existingLink =
        CloPiLink.builder()
            .id("link-1")
            .syllabusId(SYL_ID)
            .programVersionId(PV_ID)
            .cloId(OLD_CLO1_ID)
            .piId("pi-1")
            .weight(0.5)
            .build();
    SyllabusChapter oldCh1 =
        SyllabusChapter.builder()
            .id(CH1_ID)
            .syllabusId(SYL_ID)
            .code("CH1")
            .title("Cũ 1")
            .cloIds(List.of(OLD_CLO1_ID))
            .build();
    SyllabusChapter oldCh2 =
        SyllabusChapter.builder()
            .id(CH2_ID)
            .syllabusId(SYL_ID)
            .code("CH2")
            .title("Cũ 2")
            .cloIds(List.of(OLD_CLO1_ID))
            .build();

    when(syllabusRepository.findByCourseIdAndVersion(COURSE_ID, "2026.1"))
        .thenReturn(Optional.of(existing));
    when(cloRepository.findBySyllabusIdOrderByCodeAsc(SYL_ID)).thenReturn(List.of(oldClo1));
    when(cloPiLinkRepository.findBySyllabusId(SYL_ID)).thenReturn(List.of(existingLink));
    when(syllabusChapterRepository.findBySyllabusIdOrderByCodeAsc(SYL_ID))
        .thenReturn(List.of(oldCh1, oldCh2));
    when(assessmentRepository.findBySyllabusId(SYL_ID)).thenReturn(List.of());
    when(cloRepository.saveAll(anyList()))
        .thenAnswer(
            inv -> {
              List<Clo> list = inv.getArgument(0);
              list.get(0).setId(NEW_CLO1_ID);
              return list;
            });
    when(syllabusChapterRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));
    when(cloPiLinkRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));
    when(piRepository.findAllById(any())).thenReturn(List.of());
    when(cloPiLinkMapper.toResponseList(anyList(), any())).thenReturn(List.of());

    MockMultipartFile closCsv =
        csvFile(
            "file",
            "clos.csv",
            "cloCode,cloDescription,bloomLevel,defaultPassThreshold\nCLO1,Cập nhật,4,0.6\n");
    MockMultipartFile chaptersCsv =
        csvFile(
            "chaptersFile",
            "chapters.csv",
            "code,title,description,cloCodes\nCH1,Chương 1 mới,Mô tả mới,CLO1\n");

    SyllabusCsvImportResponse res =
        syllabusImportService.importSyllabusCsv(
            COURSE_ID, "2026.1", null, closCsv, chaptersCsv, "actor-1");

    ArgumentCaptor<List<CloPiLink>> linkCaptor = ArgumentCaptor.captor();
    verify(cloPiLinkRepository).saveAll(linkCaptor.capture());
    assertThat(linkCaptor.getValue().get(0).getCloId()).isEqualTo(NEW_CLO1_ID);

    verify(syllabusChapterRepository).deleteAll(List.of(oldCh2));
    assertThat(res.getChapterCount()).isEqualTo(1);
    assertThat(res.getChapters().get(0).getId()).isEqualTo(CH1_ID);
    assertThat(res.getChapters().get(0).getCloIds()).containsExactly(NEW_CLO1_ID);
  }

  @Test
  @DisplayName("Ca âm: .xlsx thiếu sheet, CSV thiếu chaptersFile, .xls -> từ chối trước khi lưu")
  void importSyllabus_invalidFileFormats_rejected() {
    MockMultipartFile oneSheetXlsx =
        xlsxWorkbook(Map.of("CLOs", "cloCode,bloomLevel,defaultPassThreshold\nCLO1,2,0.6\n"));
    assertThatThrownBy(
            () ->
                syllabusImportService.importSyllabusCsv(
                    COURSE_ID, "2026.1", null, oneSheetXlsx, null, "actor-1"))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("CLOs")
        .hasMessageContaining("Chapters");

    MockMultipartFile validXlsx =
        xlsxWorkbook(
            Map.of(
                "CLOs", "cloCode,bloomLevel,defaultPassThreshold\nCLO1,2,0.6\n",
                "Chapters", "code,title,cloCodes\nCH1,Ch 1,CLO1\n"));
    MockMultipartFile extraCsv = csvFile("chaptersFile", "ch.csv", "code,title,cloCodes\n");
    assertThatThrownBy(
            () ->
                syllabusImportService.importSyllabusCsv(
                    COURSE_ID, "2026.1", null, validXlsx, extraCsv, "actor-1"))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("chaptersFile");

    MockMultipartFile closCsv =
        csvFile("file", "clos.csv", "cloCode,bloomLevel,defaultPassThreshold\nCLO1,2,0.6\n");
    assertThatThrownBy(
            () ->
                syllabusImportService.importSyllabusCsv(
                    COURSE_ID, "2026.1", null, closCsv, null, "actor-1"))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("chaptersFile");

    MockMultipartFile legacyXls = csvFile("file", "clos.xls", "a,b\n");
    assertThatThrownBy(
            () ->
                syllabusImportService.importSyllabusCsv(
                    COURSE_ID, "2026.1", null, legacyXls, null, "actor-1"))
        .isInstanceOf(AppException.class)
        .hasMessageContaining(".xls");

    verify(syllabusRepository, never()).save(any());
  }

  @Test
  @DisplayName("Ca âm: chương thiếu CLO, CLO lạ, hoặc còn CLO chưa thuộc chương nào -> 422")
  void importSyllabus_bidirectionalCloChapterConstraints_rejected() {
    MockMultipartFile emptyCloInChapter =
        xlsxWorkbook(
            Map.of(
                "CLOs", "cloCode,bloomLevel,defaultPassThreshold\nCLO1,2,0.6\n",
                "Chapters", "code,title,cloCodes\nCH1,Chương 1,\n"));
    assertThatThrownBy(
            () ->
                syllabusImportService.importSyllabusCsv(
                    COURSE_ID, "2026.1", null, emptyCloInChapter, null, "actor-1"))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("ít nhất 1 CLO");

    MockMultipartFile unknownCloInChapter =
        xlsxWorkbook(
            Map.of(
                "CLOs", "cloCode,bloomLevel,defaultPassThreshold\nCLO1,2,0.6\n",
                "Chapters", "code,title,cloCodes\nCH1,Chương 1,CLO1;CLO99\n"));
    assertThatThrownBy(
            () ->
                syllabusImportService.importSyllabusCsv(
                    COURSE_ID, "2026.1", null, unknownCloInChapter, null, "actor-1"))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("CLO99");

    MockMultipartFile unassignedClo =
        xlsxWorkbook(
            Map.of(
                "CLOs",
                "cloCode,bloomLevel,defaultPassThreshold\nCLO1,2,0.6\nCLO2,3,0.6\n",
                "Chapters",
                "code,title,cloCodes\nCH1,Chương 1,CLO1\n"));
    assertThatThrownBy(
            () ->
                syllabusImportService.importSyllabusCsv(
                    COURSE_ID, "2026.1", null, unassignedClo, null, "actor-1"))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("CLO2");

    verify(syllabusRepository, never()).save(any());
    verify(cloRepository, never()).saveAll(anyList());
    verify(syllabusChapterRepository, never()).saveAll(anyList());
  }

  @Test
  @DisplayName("Re-import xóa CLO có clo_pi_links hoặc xóa chương đang gắn bài đánh giá -> 422")
  void reimportSyllabus_linkedCloOrReferencedChapterRemoved_rejected422() {
    Syllabus existing =
        Syllabus.builder()
            .id(SYL_ID)
            .courseId(COURSE_ID)
            .version("2026.1")
            .status(SyllabusStatus.CONFIRMED)
            .build();
    Clo oldClo1 = Clo.builder().id(OLD_CLO1_ID).syllabusId(SYL_ID).code("CLO1").build();
    Clo oldClo2 = Clo.builder().id(OLD_CLO2_ID).syllabusId(SYL_ID).code("CLO2").build();
    CloPiLink linkToClo2 =
        CloPiLink.builder()
            .id("link-2")
            .syllabusId(SYL_ID)
            .programVersionId(PV_ID)
            .cloId(OLD_CLO2_ID)
            .piId("pi-1")
            .weight(0.5)
            .build();

    when(syllabusRepository.findByCourseIdAndVersion(COURSE_ID, "2026.1"))
        .thenReturn(Optional.of(existing));
    when(cloRepository.findBySyllabusIdOrderByCodeAsc(SYL_ID))
        .thenReturn(List.of(oldClo1, oldClo2));
    when(cloPiLinkRepository.findBySyllabusId(SYL_ID)).thenReturn(List.of(linkToClo2));

    MockMultipartFile dropClo2 =
        xlsxWorkbook(
            Map.of(
                "CLOs", "cloCode,bloomLevel,defaultPassThreshold\nCLO1,2,0.6\n",
                "Chapters", "code,title,cloCodes\nCH1,Chương 1,CLO1\n"));

    assertThatThrownBy(
            () ->
                syllabusImportService.importSyllabusCsv(
                    COURSE_ID, "2026.1", null, dropClo2, null, "actor-1"))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("CLO2");

    // Chương CH2 đang gắn vào assessment không cho xóa khi re-import
    when(cloPiLinkRepository.findBySyllabusId(SYL_ID)).thenReturn(List.of());
    SyllabusChapter ch1 =
        SyllabusChapter.builder().id(CH1_ID).syllabusId(SYL_ID).code("CH1").build();
    SyllabusChapter ch2 =
        SyllabusChapter.builder().id(CH2_ID).syllabusId(SYL_ID).code("CH2").build();
    when(syllabusChapterRepository.findBySyllabusIdOrderByCodeAsc(SYL_ID))
        .thenReturn(List.of(ch1, ch2));
    when(assessmentRepository.findBySyllabusId(SYL_ID))
        .thenReturn(List.of(Assessment.builder().id("a-1").chapterIds(List.of(CH2_ID)).build()));

    MockMultipartFile dropCh2 =
        xlsxWorkbook(
            Map.of(
                "CLOs", "cloCode,bloomLevel,defaultPassThreshold\nCLO1,2,0.6\nCLO2,3,0.6\n",
                "Chapters", "code,title,cloCodes\nCH1,Chương 1,CLO1;CLO2\n"));

    assertThatThrownBy(
            () ->
                syllabusImportService.importSyllabusCsv(
                    COURSE_ID, "2026.1", null, dropCh2, null, "actor-1"))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("CH2");

    verify(cloRepository, never()).deleteBySyllabusId(any());
  }
}
