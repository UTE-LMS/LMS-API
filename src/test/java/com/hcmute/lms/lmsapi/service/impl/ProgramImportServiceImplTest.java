package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;

import com.hcmute.lms.lmsapi.document.Course;
import com.hcmute.lms.lmsapi.document.Pi;
import com.hcmute.lms.lmsapi.document.Plo;
import com.hcmute.lms.lmsapi.document.ProgramCourse;
import com.hcmute.lms.lmsapi.document.ProgramVersion;
import com.hcmute.lms.lmsapi.dto.program.PiResponse;
import com.hcmute.lms.lmsapi.dto.program.PloResponse;
import com.hcmute.lms.lmsapi.dto.program.ProgramCsvImportResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.enums.ProgramVersionStatus;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.mapper.PiMapper;
import com.hcmute.lms.lmsapi.mapper.PloMapper;
import com.hcmute.lms.lmsapi.repository.CourseRepository;
import com.hcmute.lms.lmsapi.repository.PiRepository;
import com.hcmute.lms.lmsapi.repository.PloRepository;
import com.hcmute.lms.lmsapi.repository.ProgramCourseRepository;
import com.hcmute.lms.lmsapi.repository.ProgramRepository;
import com.hcmute.lms.lmsapi.repository.ProgramVersionRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.util.ImportTemplateResponses;
import com.hcmute.lms.lmsapi.util.XlsxCsvConverter;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
@DisplayName("ProgramImportServiceImpl: XLSX 2-sheet & CSV Plan A")
class ProgramImportServiceImplTest {

  private static final String PROGRAM_ID = "671dcba5f123456789abc011";
  private static final String PV_ID = "671dcba5f123456789abc012";
  private static final String COURSE_ID = "671dcba5f123456789abc013";

  @Mock private ProgramRepository programRepository;
  @Mock private ProgramVersionRepository programVersionRepository;
  @Mock private PloRepository ploRepository;
  @Mock private PiRepository piRepository;
  @Mock private ProgramCourseRepository programCourseRepository;
  @Mock private CourseRepository courseRepository;
  @Mock private PloMapper ploMapper;
  @Mock private PiMapper piMapper;
  @Mock private AuditService auditService;
  private ProgramImportServiceImpl programImportService;

  @BeforeEach
  void setUp() {
    programImportService =
        new ProgramImportServiceImpl(
            programRepository,
            programVersionRepository,
            ploRepository,
            piRepository,
            programCourseRepository,
            courseRepository,
            ploMapper,
            piMapper,
            auditService,
            new ProgramImportParser());
    lenient().when(programRepository.existsById(PROGRAM_ID)).thenReturn(true);
    lenient()
        .when(programVersionRepository.findByProgramIdAndVersion(PROGRAM_ID, "2026.1"))
        .thenReturn(Optional.empty());
    lenient()
        .when(programVersionRepository.save(any(ProgramVersion.class)))
        .thenAnswer(
            inv -> {
              ProgramVersion pv = inv.getArgument(0);
              if (pv.getId() == null) {
                pv.setId(PV_ID);
              }
              return pv;
            });
    lenient()
        .when(ploRepository.saveAll(anyList()))
        .thenAnswer(
            inv -> {
              List<Plo> list = inv.getArgument(0);
              for (Plo p : list) {
                if (p.getId() == null) {
                  p.setId(new ObjectId().toHexString());
                }
              }
              return list;
            });
    lenient().when(piRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));
    lenient()
        .when(programCourseRepository.saveAll(anyList()))
        .thenAnswer(inv -> inv.<List<ProgramCourse>>getArgument(0));
    lenient()
        .when(ploMapper.toResponseList(anyList()))
        .thenAnswer(
            inv ->
                inv.<List<Plo>>getArgument(0).stream()
                    .map(p -> PloResponse.builder().id(p.getId()).code(p.getCode()).build())
                    .toList());
    lenient()
        .when(piMapper.toResponseList(anyList()))
        .thenAnswer(
            inv ->
                inv.<List<Pi>>getArgument(0).stream()
                    .map(pi -> PiResponse.builder().code(pi.getCode()).ploId(pi.getPloId()).build())
                    .toList());
    lenient()
        .when(courseRepository.findByCode("CS101"))
        .thenReturn(Optional.of(Course.builder().id(COURSE_ID).code("CS101").build()));
  }

  private MockMultipartFile csvFile(String content) {
    return new MockMultipartFile(
        "file", "program.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8));
  }

  private MockMultipartFile xlsxFromSheets(Map<String, String> sheetsCsv) {
    Map<String, byte[]> bytesMap = new LinkedHashMap<>();
    sheetsCsv.forEach((k, v) -> bytesMap.put(k, v.getBytes(StandardCharsets.UTF_8)));
    return new MockMultipartFile(
        "file",
        "program.xlsx",
        ImportTemplateResponses.XLSX_MEDIA_TYPE,
        XlsxCsvConverter.fromMultiSheetCsv(bytesMap));
  }

  @Test
  @DisplayName("generateTemplateXlsx trả về workbook hợp lệ gồm đủ 2 sheet PLOs và PIs")
  void generateTemplateXlsx_ContainsPlosAndPisSheets() {
    AssessmentScoreTemplate template = programImportService.generateTemplateXlsx();

    assertThat(template.fileName()).isEqualTo("program-version-template.xlsx");
    List<String> sheetNames = XlsxCsvConverter.getSheetNames(template.content());
    assertThat(sheetNames).containsExactly("PLOs", "PIs");
  }

  @Test
  @DisplayName("Import .xlsx 2 sheet (PLOs + PIs) thành công và không lặp thông tin PLO")
  void importTwoSheetXlsx_Success() {
    Map<String, String> sheets = new LinkedHashMap<>();
    sheets.put(
        "PLOs",
        "ploCode,ploName,ploPassThreshold,ploCapabilityLevel,ploCategory\n"
            + "PLO1,Kiến thức nền tảng,0.6,3,GENERAL\n");
    sheets.put(
        "PIs",
        "ploCode,piCode,piName,piWeight,piPassThreshold,piCapabilityLevel,courseCodes\n"
            + "PLO1,PI1.1,Toán cơ bản,0.4,0.6,3,CS101\n"
            + "PLO1,PI1.2,Cơ sở ngành,0.6,0.6,3,CS101\n");

    ProgramCsvImportResponse res =
        programImportService.importProgramCsv(
            PROGRAM_ID, "2026.1", 130, 4.0, "K24", xlsxFromSheets(sheets), "actor-1");

    assertThat(res.getStatus()).isEqualTo(ProgramVersionStatus.ACTIVE);
    assertThat(res.getPloCount()).isEqualTo(1);
    assertThat(res.getPiCount()).isEqualTo(2);
    assertThat(res.getCourseCount()).isEqualTo(1);
    assertThat(res.getWarnings()).isEmpty();
    ArgumentCaptor<List<Pi>> captor = ArgumentCaptor.captor();
    verify(piRepository).saveAll(captor.capture());
    assertThat(captor.getValue())
        .allSatisfy(pi -> assertThat(pi.getCourseIds()).containsExactly(COURSE_ID));
  }

  @Test
  @DisplayName("Import .xlsx 1 sheet fallback hoạt động bình thường")
  void importOneSheetXlsxFallback_Success() {
    String csv =
        "ploCode,ploName,ploPassThreshold,piCode,piName,piWeight,piPassThreshold,courseCodes\n"
            + "PLO1,Nền tảng,0.6,PI1.1,PI 1,0.5,0.6,CS101\n"
            + "PLO1,,,PI1.2,PI 2,0.5,0.6,\n";
    MockMultipartFile file =
        new MockMultipartFile(
            "file",
            "program-1sheet.xlsx",
            ImportTemplateResponses.XLSX_MEDIA_TYPE,
            XlsxCsvConverter.fromCsv(csv.getBytes(StandardCharsets.UTF_8)));

    ProgramCsvImportResponse res =
        programImportService.importProgramCsv(
            PROGRAM_ID, "2026.1", null, null, null, file, "actor-1");

    assertThat(res.getPloCount()).isEqualTo(1);
    assertThat(res.getPiCount()).isEqualTo(2);
    ArgumentCaptor<List<Pi>> captor = ArgumentCaptor.captor();
    verify(piRepository).saveAll(captor.capture());
    assertThat(captor.getValue().get(0).getCourseIds()).containsExactly(COURSE_ID);
    assertThat(captor.getValue().get(1).getCourseIds()).isEmpty();
  }

  @Test
  @DisplayName("CSV Phương án A: kế thừa cột PLO trống ở dòng sau; từ chối 422 nếu khai báo lệch")
  void importCsvPlanA_InheritsBlankAndRejectsMismatch() {
    String mismatchCsv =
        "ploCode,ploName,ploPassThreshold,ploCapabilityLevel,ploCategory,piCode,piName,piWeight,piPassThreshold,piCapabilityLevel,courseCodes\n"
            + "PLO1,Kiến thức nền tảng,0.6,3,GENERAL,PI1.1,PI 1,0.5,0.6,3,CS101\n"
            + "PLO1,Tên khác bị lệch,0.6,3,GENERAL,PI1.2,PI 2,0.5,0.6,3,\n";

    assertThatThrownBy(
            () ->
                programImportService.importProgramCsv(
                    PROGRAM_ID, "2026.1", null, null, null, csvFile(mismatchCsv), "actor-1"))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("không khớp");
  }

  @Test
  @DisplayName(
      "Từ chối 422 khi sheet PIs tham chiếu ploCode không có, tổng trọng số != 1 hoặc thiếu sheet")
  void importProgramValidationErrors() {
    Map<String, String> missingPloSheets = new LinkedHashMap<>();
    missingPloSheets.put("PLOs", "ploCode,ploName,ploPassThreshold\nPLO1,A,0.6\n");
    missingPloSheets.put(
        "PIs", "ploCode,piCode,piName,piWeight,piPassThreshold\nPLO9,PI9.1,X,1.0,0.6\n");

    assertThatThrownBy(
            () ->
                programImportService.importProgramCsv(
                    PROGRAM_ID,
                    "2026.1",
                    null,
                    null,
                    null,
                    xlsxFromSheets(missingPloSheets),
                    "actor-1"))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("PLO9");

    Map<String, String> badWeightSheets = new LinkedHashMap<>();
    badWeightSheets.put("PLOs", "ploCode,ploName,ploPassThreshold\nPLO1,A,0.6\n");
    badWeightSheets.put(
        "PIs", "ploCode,piCode,piName,piWeight,piPassThreshold\nPLO1,PI1.1,X,0.7,0.6\n");

    assertThatThrownBy(
            () ->
                programImportService.importProgramCsv(
                    PROGRAM_ID,
                    "2026.1",
                    null,
                    null,
                    null,
                    xlsxFromSheets(badWeightSheets),
                    "actor-1"))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("1.0");

    Map<String, String> wrongNamedSheets = new LinkedHashMap<>();
    wrongNamedSheets.put("Sheet1", "ploCode\nPLO1\n");
    wrongNamedSheets.put("Sheet2", "piCode\nPI1.1\n");

    assertThatThrownBy(
            () ->
                programImportService.importProgramCsv(
                    PROGRAM_ID,
                    "2026.1",
                    null,
                    null,
                    null,
                    xlsxFromSheets(wrongNamedSheets),
                    "actor-1"))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("PLOs");
  }
}
