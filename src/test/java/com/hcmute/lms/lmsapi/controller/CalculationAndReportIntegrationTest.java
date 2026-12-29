package com.hcmute.lms.lmsapi.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentCloWeight;
import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CloMeasurement;
import com.hcmute.lms.lmsapi.document.CloPiLink;
import com.hcmute.lms.lmsapi.document.Course;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Enrollment;
import com.hcmute.lms.lmsapi.document.Faculty;
import com.hcmute.lms.lmsapi.document.ImportBatch;
import com.hcmute.lms.lmsapi.document.OutcomeMapping;
import com.hcmute.lms.lmsapi.document.Pi;
import com.hcmute.lms.lmsapi.document.Plo;
import com.hcmute.lms.lmsapi.document.Program;
import com.hcmute.lms.lmsapi.document.ProgramVersion;
import com.hcmute.lms.lmsapi.document.Score;
import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.dto.calculation.CalculationRunRequest;
import com.hcmute.lms.lmsapi.dto.calculation.ReportCreateRequest;
import com.hcmute.lms.lmsapi.enums.AssessmentPhase;
import com.hcmute.lms.lmsapi.enums.AssessmentScope;
import com.hcmute.lms.lmsapi.enums.AssessmentStatus;
import com.hcmute.lms.lmsapi.enums.AssessmentType;
import com.hcmute.lms.lmsapi.enums.CalculationScope;
import com.hcmute.lms.lmsapi.enums.CalculationStatus;
import com.hcmute.lms.lmsapi.enums.EnrollmentStatus;
import com.hcmute.lms.lmsapi.enums.ImportBatchStatus;
import com.hcmute.lms.lmsapi.enums.ImportSourceSystem;
import com.hcmute.lms.lmsapi.enums.PloCategory;
import com.hcmute.lms.lmsapi.enums.ProgramVersionStatus;
import com.hcmute.lms.lmsapi.enums.ReimportPolicy;
import com.hcmute.lms.lmsapi.enums.ReportType;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.enums.SectionStatus;
import com.hcmute.lms.lmsapi.enums.StudentStatus;
import com.hcmute.lms.lmsapi.enums.SyllabusStatus;
import com.hcmute.lms.lmsapi.repository.AggregateResultRepository;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CalculationRunRepository;
import com.hcmute.lms.lmsapi.repository.CloPiLinkRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.EnrollmentRepository;
import com.hcmute.lms.lmsapi.repository.ImportBatchRepository;
import com.hcmute.lms.lmsapi.repository.PiRepository;
import com.hcmute.lms.lmsapi.repository.PloRepository;
import com.hcmute.lms.lmsapi.repository.ProgramVersionRepository;
import com.hcmute.lms.lmsapi.repository.ReportRepository;
import com.hcmute.lms.lmsapi.repository.ScoreRepository;
import com.hcmute.lms.lmsapi.repository.StudentRepository;
import com.hcmute.lms.lmsapi.repository.StudentResultRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.testsupport.IntegrationTestBase;
import com.jayway.jsonpath.JsonPath;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.assertj.core.api.Assertions;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MvcResult;

@DisplayName("F06 & F07: Engine đo lường 4 cấp độ, Báo cáo QA & Truy vết ngược")
class CalculationAndReportIntegrationTest extends IntegrationTestBase {

  @Autowired private ProgramVersionRepository programVersionRepository;
  @Autowired private PloRepository ploRepository;
  @Autowired private PiRepository piRepository;
  @Autowired private SyllabusRepository syllabusRepository;
  @Autowired private CloRepository cloRepository;
  @Autowired private CloPiLinkRepository cloPiLinkRepository;
  @Autowired private CourseSectionRepository courseSectionRepository;
  @Autowired private StudentRepository studentRepository;
  @Autowired private EnrollmentRepository enrollmentRepository;
  @Autowired private AssessmentRepository assessmentRepository;
  @Autowired private ImportBatchRepository importBatchRepository;
  @Autowired private ScoreRepository scoreRepository;
  @Autowired private CalculationRunRepository calculationRunRepository;
  @Autowired private StudentResultRepository studentResultRepository;
  @Autowired private AggregateResultRepository aggregateResultRepository;
  @Autowired private ReportRepository reportRepository;

  @Autowired
  private com.hcmute.lms.lmsapi.service.impl.CalculationStaleRunRecovery staleRunRecovery;

  private String createdRunId;
  private String createdReportId;
  private final List<String> extraReportIds = new ArrayList<>();

  @AfterEach
  void cleanupCalculationArtifacts() {
    if (createdReportId != null) {
      reportRepository.deleteById(createdReportId);
      createdReportId = null;
    }
    for (String extraId : extraReportIds) {
      reportRepository.deleteById(extraId);
    }
    extraReportIds.clear();
    if (createdRunId != null) {
      studentResultRepository.deleteAll(studentResultRepository.findByRunId(createdRunId));
      aggregateResultRepository.deleteAll(aggregateResultRepository.findByRunId(createdRunId));
      calculationRunRepository.deleteById(createdRunId);
      createdRunId = null;
    }
  }

  @Test
  @DisplayName(
      "Chạy đo lường 4 cấp độ -> Sinh báo cáo QA -> Xuất CSV -> Truy vết về Score & ImportBatch")
  void fullCalculationReportAndTraceabilityFlow() throws Exception {
    Program program = fixtures.program();
    Course course = fixtures.course();
    Term term = fixtures.term();

    ProgramVersion pv =
        programVersionRepository.save(
            ProgramVersion.builder()
                .programId(program.getId())
                .version("2026-F06-" + System.nanoTime())
                .status(ProgramVersionStatus.ACTIVE)
                .build());

    Plo plo =
        ploRepository.save(
            Plo.builder()
                .programVersionId(pv.getId())
                .code("PLO1")
                .contentOriginal("Kiến thức chuyên môn")
                .category(PloCategory.SPECIALIZED)
                .passThreshold(0.6)
                .build());

    Pi pi =
        piRepository.save(
            Pi.builder()
                .programVersionId(pv.getId())
                .ploId(plo.getId())
                .code("PI1.1")
                .contentOriginal("Phân tích yêu cầu")
                .weight(1.0)
                .passThreshold(0.6)
                .build());

    Syllabus syllabus =
        syllabusRepository.save(
            Syllabus.builder()
                .courseId(course.getId())
                .version("1.0")
                .status(SyllabusStatus.CONFIRMED)
                .build());

    Clo clo =
        cloRepository.save(
            Clo.builder()
                .syllabusId(syllabus.getId())
                .courseId(course.getId())
                .code("CLO1")
                .contentOriginal("Thiết kế giải pháp")
                .bloomLevel(3)
                .measurement(CloMeasurement.builder().defaultPassThreshold(0.5).build())
                .build());

    cloPiLinkRepository.save(
        CloPiLink.builder()
            .programVersionId(pv.getId())
            .syllabusId(syllabus.getId())
            .cloId(clo.getId())
            .piId(pi.getId())
            .weight(1.0)
            .build());

    CourseSection section =
        courseSectionRepository.save(
            CourseSection.builder()
                .code("SEC-F06-" + System.nanoTime())
                .courseId(course.getId())
                .syllabusId(syllabus.getId())
                .termId(term.getId())
                .enrolledCount(2)
                .status(SectionStatus.OPEN)
                .build());

    Student s1 =
        studentRepository.save(
            Student.builder()
                .studentCode("SV_F06_1_" + System.nanoTime())
                .fullName("Sinh viên F06 1")
                .cohort("K2024")
                .programVersionId(pv.getId())
                .status(StudentStatus.GRADUATED)
                .build());
    Student s2 =
        studentRepository.save(
            Student.builder()
                .studentCode("SV_F06_2_" + System.nanoTime())
                .fullName("Sinh viên F06 2")
                .cohort("K2024")
                .programVersionId(pv.getId())
                .status(StudentStatus.GRADUATED)
                .build());

    enrollmentRepository.save(
        Enrollment.builder()
            .sectionId(section.getId())
            .studentId(s1.getId())
            .status(EnrollmentStatus.ENROLLED)
            .enrolledAt(Instant.now())
            .build());
    enrollmentRepository.save(
        Enrollment.builder()
            .sectionId(section.getId())
            .studentId(s2.getId())
            .status(EnrollmentStatus.ENROLLED)
            .enrolledAt(Instant.now())
            .build());

    String itemId = new ObjectId().toHexString();
    Assessment assessment =
        assessmentRepository.save(
            Assessment.builder()
                .syllabusId(syllabus.getId())
                .sectionId(section.getId())
                .code("GK1")
                .name("Giữa kỳ")
                .scope(AssessmentScope.SECTION)
                .type(AssessmentType.MIDTERM)
                .phase(AssessmentPhase.MIDTERM)
                .status(AssessmentStatus.SCORE_ENTERED)
                .cloWeights(
                    List.of(AssessmentCloWeight.builder().cloId(clo.getId()).weight(1.0).build()))
                .items(
                    List.of(
                        AssessmentItem.builder()
                            .id(itemId)
                            .code("Câu 1")
                            .bloomLevel(3)
                            .outcomeMappings(
                                List.of(
                                    OutcomeMapping.builder()
                                        .cloId(clo.getId())
                                        .maxScore(10.0)
                                        .build()))
                            .build()))
                .build());

    ImportBatch batch =
        importBatchRepository.save(
            ImportBatch.builder()
                .sectionId(section.getId())
                .assessmentId(assessment.getId())
                .sourceSystem(ImportSourceSystem.CSV)
                .fileName("diem-gk1.csv")
                .fileChecksum("hash-" + System.nanoTime())
                .reimportPolicy(ReimportPolicy.REJECT_ON_CONFLICT)
                .status(ImportBatchStatus.CONFIRMED)
                .uploadedBy(new ObjectId().toHexString())
                .createdAt(Instant.now())
                .build());

    // s1: 8/10 = 0.8 (PASS >= 0.6), s2: thiếu điểm -> INSUFFICIENT_DATA
    Score score1 =
        scoreRepository.save(
            Score.builder()
                .sectionId(section.getId())
                .assessmentId(assessment.getId())
                .itemId(itemId)
                .cloId(clo.getId())
                .studentId(s1.getId())
                .rawScore(8.0)
                .maxScore(10.0)
                .importBatchId(batch.getId())
                .sourceRow(2)
                .updatedAt(Instant.now())
                .build());

    String qaToken = fixtures.bearerFor(Role.ADMIN);
    String otherLecturerToken = fixtures.bearerFor(Role.LECTURER);

    CalculationRunRequest runReq =
        CalculationRunRequest.builder()
            .scope(CalculationScope.SECTION)
            .sectionIds(List.of(section.getId()))
            .programVersionId(pv.getId())
            .official(true)
            .build();

    // Giảng viên ngoài phạm vi -> 403
    mockMvc
        .perform(postAs(otherLecturerToken, "/api/v1/calculation-runs", runReq))
        .andExpect(status().isForbidden());

    // QA chạy tính toán 4 cấp độ -> 201 SUCCESS
    MvcResult runRes =
        mockMvc
            .perform(postAs(qaToken, "/api/v1/calculation-runs", runReq))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("SUCCESS"))
            .andExpect(jsonPath("$.programCode").value(program.getCode()))
            .andExpect(jsonPath("$.programName").value(program.getName()))
            .andExpect(jsonPath("$.programVersion").value(pv.getVersion()))
            .andExpect(jsonPath("$.termCode").value(term.getCode()))
            .andExpect(jsonPath("$.sectionCodes[0]").value(section.getCode()))
            .andExpect(jsonPath("$.courseCode").value(course.getCode()))
            .andExpect(jsonPath("$.courseName").value(course.getName()))
            .andExpect(jsonPath("$.studentResultCount").value(6))
            .andExpect(jsonPath("$.aggregateResultCount").value(3))
            .andReturn();
    createdRunId = JsonPath.read(runRes.getResponse().getContentAsString(), "$.id");

    // Kiểm tra danh sách & chi tiết lượt tính (đếm theo index/aggregation thay vì tải toàn bộ
    // kết quả)
    mockMvc
        .perform(
            getAs(
                qaToken,
                "/api/v1/calculation-runs?programVersionId={pvId}&page=0&size=20",
                pv.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].id").value(createdRunId))
        .andExpect(jsonPath("$.content[0].programCode").value(program.getCode()))
        .andExpect(jsonPath("$.content[0].programVersion").value(pv.getVersion()))
        .andExpect(jsonPath("$.content[0].termCode").value(term.getCode()))
        .andExpect(jsonPath("$.content[0].sectionCodes[0]").value(section.getCode()))
        .andExpect(jsonPath("$.content[0].courseCode").value(course.getCode()))
        .andExpect(jsonPath("$.content[0].studentResultCount").value(6))
        .andExpect(jsonPath("$.content[0].aggregateResultCount").value(3))
        .andExpect(jsonPath("$.totalElements").value(1));

    mockMvc
        .perform(getAs(qaToken, "/api/v1/calculation-runs/{id}", createdRunId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(createdRunId))
        .andExpect(jsonPath("$.programCode").value(program.getCode()))
        .andExpect(jsonPath("$.sectionCodes[0]").value(section.getCode()))
        .andExpect(jsonPath("$.studentResultCount").value(6))
        .andExpect(jsonPath("$.aggregateResultCount").value(3));

    mockMvc
        .perform(getAs(qaToken, "/api/v1/calculation-runs?size=0"))
        .andExpect(status().isBadRequest());

    // Kiểm tra mức độ đạt CLO hiển thị trực tiếp ngay trong bài kiểm tra (ADR 0024)
    mockMvc
        .perform(getAs(qaToken, "/api/v1/assessments/{id}/attainment", assessment.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.assessmentId").value(assessment.getId()))
        .andExpect(jsonPath("$.assessmentName").value("Giữa kỳ"))
        .andExpect(jsonPath("$.attainmentSummary.enrolledCount").value(2))
        .andExpect(jsonPath("$.attainmentSummary.byClo", hasSize(1)))
        .andExpect(jsonPath("$.attainmentSummary.byClo[0].passed").value(1))
        .andExpect(jsonPath("$.attainmentSummary.byClo[0].insufficientData").value(1))
        .andExpect(jsonPath("$.studentResults.totalElements").value(2));

    // Kiểm tra aggregate PLO (1 passed / 2 enrolled -> passRateOfEnrolled = 0.5, dataCompleteness =
    // 0.5)
    mockMvc
        .perform(
            getAs(
                qaToken, "/api/v1/calculation-runs/{id}/aggregate-results?level=PLO", createdRunId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content", hasSize(1)))
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].subjectCode").value("PLO1"))
        .andExpect(jsonPath("$.content[0].programCode").value(program.getCode()))
        .andExpect(jsonPath("$.content[0].programVersion").value(pv.getVersion()))
        .andExpect(jsonPath("$.content[0].counts.enrolled").value(2))
        .andExpect(jsonPath("$.content[0].counts.passed").value(1))
        .andExpect(jsonPath("$.content[0].insufficientData").value(1))
        .andExpect(jsonPath("$.content[0].passRateOfEnrolled").value(0.5));

    // Phân trang: size ngoài biên [1, 100] bị từ chối 400
    mockMvc
        .perform(
            getAs(
                qaToken,
                "/api/v1/calculation-runs/{id}/aggregate-results?level=PLO&size=0",
                createdRunId))
        .andExpect(status().isBadRequest());

    // Sinh báo cáo PROGRAM_PLO cho QA
    ReportCreateRequest reportReq =
        ReportCreateRequest.builder().type(ReportType.PROGRAM_PLO).runId(createdRunId).build();
    MvcResult repRes =
        mockMvc
            .perform(postAs(qaToken, "/api/v1/reports", reportReq))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.type").value("PROGRAM_PLO"))
            .andExpect(
                jsonPath(
                    "$.limitations",
                    containsString("Chưa đủ dữ liệu để kết luận toàn chương trình")))
            .andReturn();
    createdReportId = JsonPath.read(repRes.getResponse().getContentAsString(), "$.id");

    // Xuất CSV báo cáo
    mockMvc
        .perform(postAs(qaToken, "/api/v1/reports/{id}/export", null, createdReportId))
        .andExpect(status().isOk())
        .andExpect(
            header()
                .string(
                    HttpHeaders.CONTENT_DISPOSITION,
                    containsString("report-" + createdReportId + ".csv")))
        .andExpect(content().string(containsString("PLO1")));

    // Xuất Excel .xlsx báo cáo -> ghi nhận thêm mục xlsx vào exports[]
    MvcResult xlsxRes =
        mockMvc
            .perform(
                postAs(qaToken, "/api/v1/reports/{id}/export?format=xlsx", null, createdReportId))
            .andExpect(status().isOk())
            .andExpect(
                header()
                    .string(
                        HttpHeaders.CONTENT_TYPE,
                        containsString(
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")))
            .andExpect(
                header()
                    .string(
                        HttpHeaders.CONTENT_DISPOSITION,
                        containsString("report-" + createdReportId + ".xlsx")))
            .andReturn();

    try (Workbook wb =
        new XSSFWorkbook(new ByteArrayInputStream(xlsxRes.getResponse().getContentAsByteArray()))) {
      Sheet sheet = wb.getSheet("BaoCao");
      Assertions.assertThat(sheet).isNotNull();
      Row ploRow = findRowContaining(sheet, "PLO", "PLO1");
      Assertions.assertThat(ploRow).isNotNull();
      Assertions.assertThat(ploRow.getCell(2).getNumericCellValue()).isEqualTo(2.0);
      Assertions.assertThat(ploRow.getCell(4).getNumericCellValue()).isEqualTo(1.0);
      Assertions.assertThat(ploRow.getCell(9).getNumericCellValue()).isEqualTo(0.5);
    }

    // Lịch sử exports[] ghi đủ cả csv và xlsx
    mockMvc
        .perform(getAs(qaToken, "/api/v1/reports/{id}", createdReportId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.exports", hasSize(2)))
        .andExpect(jsonPath("$.exports[0].format").value("csv"))
        .andExpect(jsonPath("$.exports[1].format").value("xlsx"));

    // Định dạng không hợp lệ bị từ chối 400
    mockMvc
        .perform(postAs(qaToken, "/api/v1/reports/{id}/export?format=pdf", null, createdReportId))
        .andExpect(status().isBadRequest());

    // Truy vết ngược: PLO -> PI -> CLO -> ASSESSMENT_CLO_RESULT -> SCORE -> ImportBatch
    MvcResult cloSrRes =
        mockMvc
            .perform(
                getAs(
                    qaToken,
                    "/api/v1/calculation-runs/{id}/student-results?level=CLO",
                    createdRunId))
            .andExpect(status().isOk())
            .andReturn();
    String cloResultId =
        JsonPath.read(
                cloSrRes.getResponse().getContentAsString(),
                "$.content[?(@.status=='COMPUTED')].id")
            .toString()
            .replaceAll("[\\[\\]\"]", "");
    MvcResult cloTraceRes =
        mockMvc
            .perform(getAs(qaToken, "/api/v1/trace/student-results/{id}", cloResultId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.level").value("CLO"))
            .andExpect(jsonPath("$.inputs", hasSize(1)))
            .andExpect(jsonPath("$.inputs[0].sourceType").value("ASSESSMENT_CLO_RESULT"))
            .andReturn();
    String acrId =
        JsonPath.read(cloTraceRes.getResponse().getContentAsString(), "$.inputs[0].refId");
    mockMvc
        .perform(getAs(qaToken, "/api/v1/trace/assessment-clo-results/{id}", acrId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.assessmentId").value(assessment.getId()))
        .andExpect(jsonPath("$.inputs", hasSize(1)));
    MvcResult ploSrRes =
        mockMvc
            .perform(
                getAs(
                    qaToken,
                    "/api/v1/calculation-runs/{id}/student-results?level=PLO",
                    createdRunId))
            .andExpect(status().isOk())
            .andReturn();
    String ploResultId =
        JsonPath.read(
                ploSrRes.getResponse().getContentAsString(),
                "$.content[?(@.status=='COMPUTED')].id")
            .toString()
            .replaceAll("[\\[\\]\"]", "");

    mockMvc
        .perform(getAs(qaToken, "/api/v1/trace/student-results/{id}", ploResultId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.level").value("PLO"))
        .andExpect(jsonPath("$.inputs", hasSize(1)))
        .andExpect(jsonPath("$.inputs[0].sourceType").value("STUDENT_RESULT"));

    mockMvc
        .perform(getAs(qaToken, "/api/v1/trace/scores/{id}", score1.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fileName").value("diem-gk1.csv"))
        .andExpect(jsonPath("$.sourceRow").value(2))
        .andExpect(jsonPath("$.rawScore").value(8.0));
  }

  @Test
  @DisplayName("Kiểm thử phân quyền tính toán & báo cáo: LECTURER (Phương án A) và PROGRAM_MANAGER")
  void strictScopeAuthorizationForLecturerAndProgramManager() throws Exception {
    String adminToken = fixtures.bearerFor(Role.ADMIN);

    com.hcmute.lms.lmsapi.document.User lecturer1 = fixtures.user(Role.LECTURER);
    com.hcmute.lms.lmsapi.document.User lecturer2 = fixtures.user(Role.LECTURER);
    String lec1Token = fixtures.bearer(lecturer1);
    String lec2Token = fixtures.bearer(lecturer2);

    Faculty fac1 = fixtures.faculty();
    Faculty fac2 = fixtures.faculty();
    com.hcmute.lms.lmsapi.document.User pm1 = fixtures.user(Role.DEAN);
    pm1.setFacultyId(fac1.getId());
    mongo().save(pm1);
    String pm1Token = fixtures.bearer(pm1);

    Program prog1 = fixtures.program();
    prog1.setFacultyId(fac1.getId());
    mongo().save(prog1);

    Program prog2 = fixtures.program();
    prog2.setFacultyId(fac2.getId());
    mongo().save(prog2);

    ProgramVersion pv1 =
        programVersionRepository.save(
            ProgramVersion.builder()
                .programId(prog1.getId())
                .version("2026-PV1-" + System.nanoTime())
                .status(ProgramVersionStatus.ACTIVE)
                .build());

    ProgramVersion pv2 =
        programVersionRepository.save(
            ProgramVersion.builder()
                .programId(prog2.getId())
                .version("2026-PV2-" + System.nanoTime())
                .status(ProgramVersionStatus.ACTIVE)
                .build());

    Course course1 = fixtures.course();
    Term term1 = fixtures.term();

    Syllabus syl1 =
        syllabusRepository.save(
            Syllabus.builder()
                .courseId(course1.getId())
                .version("1.0-" + System.nanoTime())
                .status(SyllabusStatus.CONFIRMED)
                .build());

    CourseSection sec1 =
        courseSectionRepository.save(
            CourseSection.builder()
                .courseId(course1.getId())
                .syllabusId(syl1.getId())
                .termId(term1.getId())
                .code("SEC1-" + System.nanoTime())
                .status(SectionStatus.OPEN)
                .lecturerIds(List.of(lecturer1.getId()))
                .build());

    CourseSection sec2 =
        courseSectionRepository.save(
            CourseSection.builder()
                .courseId(course1.getId())
                .syllabusId(syl1.getId())
                .termId(term1.getId())
                .code("SEC2-" + System.nanoTime())
                .status(SectionStatus.OPEN)
                .lecturerIds(List.of(lecturer2.getId()))
                .build());

    // 1. LECTURER POST /api/v1/calculation-runs:
    // 1.1 Scope != SECTION -> 403 Forbidden
    CalculationRunRequest programReq =
        CalculationRunRequest.builder()
            .scope(CalculationScope.PROGRAM)
            .programVersionId(pv1.getId())
            .build();
    mockMvc
        .perform(postAs(lec1Token, "/api/v1/calculation-runs", programReq))
        .andExpect(status().isForbidden());

    // 1.2 Scope SECTION nhưng truyền programVersionId -> 403 Forbidden
    CalculationRunRequest secWithPvReq =
        CalculationRunRequest.builder()
            .scope(CalculationScope.SECTION)
            .sectionIds(List.of(sec1.getId()))
            .programVersionId(pv1.getId())
            .build();
    mockMvc
        .perform(postAs(lec1Token, "/api/v1/calculation-runs", secWithPvReq))
        .andExpect(status().isForbidden());

    // 1.3 Scope SECTION nhưng section thuộc về giảng viên khác -> 403 Forbidden
    CalculationRunRequest sec2Req =
        CalculationRunRequest.builder()
            .scope(CalculationScope.SECTION)
            .sectionIds(List.of(sec2.getId()))
            .build();
    mockMvc
        .perform(postAs(lec1Token, "/api/v1/calculation-runs", sec2Req))
        .andExpect(status().isForbidden());

    // 1.4 Scope SECTION với đúng lớp phụ trách -> 201 Created
    CalculationRunRequest sec1Req =
        CalculationRunRequest.builder()
            .scope(CalculationScope.SECTION)
            .sectionIds(List.of(sec1.getId()))
            .build();
    MvcResult lec1RunRes =
        mockMvc
            .perform(postAs(lec1Token, "/api/v1/calculation-runs", sec1Req))
            .andExpect(status().isCreated())
            .andReturn();
    String lec1RunId = JsonPath.read(lec1RunRes.getResponse().getContentAsString(), "$.id");

    // 2. LECTURER GET /api/v1/calculation-runs: chỉ thấy các run thuộc lớp mình phụ trách
    // Admin chạy 1 run cho sec2
    MvcResult adminRunRes =
        mockMvc
            .perform(postAs(adminToken, "/api/v1/calculation-runs", sec2Req))
            .andExpect(status().isCreated())
            .andReturn();
    String adminRunId = JsonPath.read(adminRunRes.getResponse().getContentAsString(), "$.id");

    mockMvc
        .perform(getAs(lec1Token, "/api/v1/calculation-runs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[?(@.id == '" + lec1RunId + "')]").exists())
        .andExpect(jsonPath("$.content[?(@.id == '" + adminRunId + "')]").doesNotExist());

    mockMvc
        .perform(getAs(lec2Token, "/api/v1/calculation-runs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[?(@.id == '" + lec1RunId + "')]").doesNotExist())
        .andExpect(jsonPath("$.content[?(@.id == '" + adminRunId + "')]").exists());

    // 3. LECTURER GET student-results / aggregate-results:
    // Cố tình xem PLO/PI -> 403 Forbidden
    mockMvc
        .perform(
            getAs(lec1Token, "/api/v1/calculation-runs/{id}/student-results?level=PLO", lec1RunId))
        .andExpect(status().isForbidden());

    mockMvc
        .perform(
            getAs(lec1Token, "/api/v1/calculation-runs/{id}/aggregate-results?level=PI", lec1RunId))
        .andExpect(status().isForbidden());

    // Xem lớp của giảng viên khác -> 403 Forbidden
    mockMvc
        .perform(
            getAs(
                lec1Token,
                "/api/v1/calculation-runs/{id}/student-results?level=CLO&sectionId={secId}",
                adminRunId,
                sec2.getId()))
        .andExpect(status().isForbidden());

    // 4. LECTURER Báo cáo:
    // 4.1 Báo cáo COURSE_PI / PROGRAM_PLO -> 403 Forbidden
    ReportCreateRequest ploReportReq =
        ReportCreateRequest.builder().type(ReportType.PROGRAM_PLO).runId(lec1RunId).build();
    mockMvc
        .perform(postAs(lec1Token, "/api/v1/reports", ploReportReq))
        .andExpect(status().isForbidden());

    // 4.2 Báo cáo SECTION_CLO với lớp của giảng viên khác -> 403 Forbidden
    ReportCreateRequest sec2ReportReq =
        ReportCreateRequest.builder()
            .type(ReportType.SECTION_CLO)
            .runId(adminRunId)
            .sectionId(sec2.getId())
            .build();
    mockMvc
        .perform(postAs(lec1Token, "/api/v1/reports", sec2ReportReq))
        .andExpect(status().isForbidden());

    // 4.3 Báo cáo SECTION_CLO với lớp mình phụ trách -> 201 Created
    ReportCreateRequest sec1ReportReq =
        ReportCreateRequest.builder()
            .type(ReportType.SECTION_CLO)
            .runId(lec1RunId)
            .sectionId(sec1.getId())
            .build();
    MvcResult repRes =
        mockMvc
            .perform(postAs(lec1Token, "/api/v1/reports", sec1ReportReq))
            .andExpect(status().isCreated())
            .andReturn();
    String report1Id = JsonPath.read(repRes.getResponse().getContentAsString(), "$.id");
    extraReportIds.add(report1Id);

    // 5. PROGRAM_MANAGER kiểm soát theo Khoa:
    // PM khoa 1 cố tình chạy tính toán trên CTĐT khoa 2 -> 403 Forbidden
    CalculationRunRequest foreignPmReq =
        CalculationRunRequest.builder()
            .scope(CalculationScope.PROGRAM)
            .programVersionId(pv2.getId())
            .build();
    mockMvc
        .perform(postAs(pm1Token, "/api/v1/calculation-runs", foreignPmReq))
        .andExpect(status().isForbidden());

    // Cleanup extra runs
    calculationRunRepository.deleteById(lec1RunId);
    calculationRunRepository.deleteById(adminRunId);
  }

  @Test
  @DisplayName(
      "Cùng một lớp gồm sinh viên hai phiên bản CTĐT khác nhau: mỗi sinh viên được tính PI/PLO theo"
          + " phiên bản của mình; sinh viên chưa gán phiên bản chỉ có kết quả tới cấp CLO")
  void mixedProgramVersionsInOneSection_eachStudentMeasuredAgainstOwnVersion() throws Exception {
    Program program = fixtures.program();
    Course course = fixtures.course();
    Term term = fixtures.term();

    ProgramVersion pvA =
        programVersionRepository.save(
            ProgramVersion.builder()
                .programId(program.getId())
                .version("2026-MIX-A-" + System.nanoTime())
                .status(ProgramVersionStatus.ACTIVE)
                .build());
    ProgramVersion pvB =
        programVersionRepository.save(
            ProgramVersion.builder()
                .programId(program.getId())
                .version("2026-MIX-B-" + System.nanoTime())
                .status(ProgramVersionStatus.ACTIVE)
                .build());

    Plo ploA =
        ploRepository.save(
            Plo.builder()
                .programVersionId(pvA.getId())
                .code("PLO1")
                .contentOriginal("PLO cua version A")
                .category(PloCategory.SPECIALIZED)
                .passThreshold(0.6)
                .build());
    Plo ploB =
        ploRepository.save(
            Plo.builder()
                .programVersionId(pvB.getId())
                .code("PLO1")
                .contentOriginal("PLO cua version B")
                .category(PloCategory.SPECIALIZED)
                .passThreshold(0.6)
                .build());

    Pi piA =
        piRepository.save(
            Pi.builder()
                .programVersionId(pvA.getId())
                .ploId(ploA.getId())
                .code("PI1.1")
                .contentOriginal("PI cua version A")
                .weight(1.0)
                .passThreshold(0.6)
                .build());
    Pi piB =
        piRepository.save(
            Pi.builder()
                .programVersionId(pvB.getId())
                .ploId(ploB.getId())
                .code("PI1.1")
                .contentOriginal("PI cua version B")
                .weight(1.0)
                .passThreshold(0.6)
                .build());

    Syllabus syllabus =
        syllabusRepository.save(
            Syllabus.builder()
                .courseId(course.getId())
                .version("1.0-MIX-" + System.nanoTime())
                .status(SyllabusStatus.CONFIRMED)
                .build());

    Clo clo =
        cloRepository.save(
            Clo.builder()
                .syllabusId(syllabus.getId())
                .courseId(course.getId())
                .code("CLO1")
                .contentOriginal("CLO dung chung cho ca hai version")
                .bloomLevel(3)
                .measurement(CloMeasurement.builder().defaultPassThreshold(0.5).build())
                .build());

    cloPiLinkRepository.save(
        CloPiLink.builder()
            .programVersionId(pvA.getId())
            .syllabusId(syllabus.getId())
            .cloId(clo.getId())
            .piId(piA.getId())
            .weight(1.0)
            .build());
    cloPiLinkRepository.save(
        CloPiLink.builder()
            .programVersionId(pvB.getId())
            .syllabusId(syllabus.getId())
            .cloId(clo.getId())
            .piId(piB.getId())
            .weight(1.0)
            .build());

    CourseSection section =
        courseSectionRepository.save(
            CourseSection.builder()
                .code("SEC-MIX-" + System.nanoTime())
                .courseId(course.getId())
                .syllabusId(syllabus.getId())
                .termId(term.getId())
                .enrolledCount(3)
                .status(SectionStatus.OPEN)
                .build());

    Student studentA =
        studentRepository.save(
            Student.builder()
                .studentCode("SV_MIX_A_" + System.nanoTime())
                .fullName("Sinh vien version A")
                .cohort("K2024")
                .programVersionId(pvA.getId())
                .status(StudentStatus.GRADUATED)
                .build());
    Student studentB =
        studentRepository.save(
            Student.builder()
                .studentCode("SV_MIX_B_" + System.nanoTime())
                .fullName("Sinh vien version B")
                .cohort("K2025")
                .programVersionId(pvB.getId())
                .status(StudentStatus.GRADUATED)
                .build());
    Student studentUnassigned =
        studentRepository.save(
            Student.builder()
                .studentCode("SV_MIX_NONE_" + System.nanoTime())
                .fullName("Sinh vien chua gan version")
                .cohort("K2026")
                .build());

    for (Student enrolled : List.of(studentA, studentB, studentUnassigned)) {
      enrollmentRepository.save(
          Enrollment.builder()
              .sectionId(section.getId())
              .studentId(enrolled.getId())
              .status(EnrollmentStatus.ENROLLED)
              .enrolledAt(Instant.now())
              .build());
    }

    String itemId = new ObjectId().toHexString();
    Assessment assessment =
        assessmentRepository.save(
            Assessment.builder()
                .syllabusId(syllabus.getId())
                .sectionId(section.getId())
                .code("GK-MIX")
                .name("Giua ky mix version")
                .scope(AssessmentScope.SECTION)
                .type(AssessmentType.MIDTERM)
                .phase(AssessmentPhase.MIDTERM)
                .status(AssessmentStatus.SCORE_ENTERED)
                .cloWeights(
                    List.of(AssessmentCloWeight.builder().cloId(clo.getId()).weight(1.0).build()))
                .items(
                    List.of(
                        AssessmentItem.builder()
                            .id(itemId)
                            .code("Cau 1")
                            .bloomLevel(3)
                            .outcomeMappings(
                                List.of(
                                    OutcomeMapping.builder()
                                        .cloId(clo.getId())
                                        .maxScore(10.0)
                                        .build()))
                            .build()))
                .build());

    ImportBatch batch =
        importBatchRepository.save(
            ImportBatch.builder()
                .sectionId(section.getId())
                .assessmentId(assessment.getId())
                .sourceSystem(ImportSourceSystem.CSV)
                .fileName("diem-mix.csv")
                .fileChecksum("hash-mix-" + System.nanoTime())
                .reimportPolicy(ReimportPolicy.REJECT_ON_CONFLICT)
                .status(ImportBatchStatus.CONFIRMED)
                .uploadedBy(new ObjectId().toHexString())
                .createdAt(Instant.now())
                .build());

    for (Student scored : List.of(studentA, studentB, studentUnassigned)) {
      scoreRepository.save(
          Score.builder()
              .sectionId(section.getId())
              .assessmentId(assessment.getId())
              .itemId(itemId)
              .cloId(clo.getId())
              .studentId(scored.getId())
              .rawScore(8.0)
              .maxScore(10.0)
              .importBatchId(batch.getId())
              .sourceRow(2)
              .updatedAt(Instant.now())
              .build());
    }

    String qaToken = fixtures.bearerFor(Role.ADMIN);
    CalculationRunRequest runReq =
        CalculationRunRequest.builder()
            .scope(CalculationScope.SECTION)
            .sectionIds(List.of(section.getId()))
            .official(true)
            .build();

    MvcResult runRes =
        mockMvc
            .perform(postAs(qaToken, "/api/v1/calculation-runs", runReq))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("SUCCESS"))
            .andReturn();
    createdRunId = JsonPath.read(runRes.getResponse().getContentAsString(), "$.id");

    List<com.hcmute.lms.lmsapi.document.StudentResult> piResults =
        studentResultRepository.findByRunIdAndLevel(createdRunId, ResultLevel.PI);
    // SV version A chi co PI cua A, SV version B chi co PI cua B, SV chua gan version khong co dong
    // PI nao.
    Assertions.assertThat(piResults)
        .filteredOn(r -> r.getStudentId().equals(studentA.getId()))
        .hasSize(1)
        .allSatisfy(r -> Assertions.assertThat(r.getSubjectId()).isEqualTo(piA.getId()));
    Assertions.assertThat(piResults)
        .filteredOn(r -> r.getStudentId().equals(studentB.getId()))
        .hasSize(1)
        .allSatisfy(r -> Assertions.assertThat(r.getSubjectId()).isEqualTo(piB.getId()));
    Assertions.assertThat(piResults)
        .filteredOn(r -> r.getStudentId().equals(studentUnassigned.getId()))
        .isEmpty();

    List<com.hcmute.lms.lmsapi.document.StudentResult> ploResults =
        studentResultRepository.findByRunIdAndLevel(createdRunId, ResultLevel.PLO);
    Assertions.assertThat(ploResults)
        .filteredOn(r -> r.getStudentId().equals(studentA.getId()))
        .hasSize(1)
        .allSatisfy(r -> Assertions.assertThat(r.getSubjectId()).isEqualTo(ploA.getId()));
    Assertions.assertThat(ploResults)
        .filteredOn(r -> r.getStudentId().equals(studentB.getId()))
        .hasSize(1)
        .allSatisfy(r -> Assertions.assertThat(r.getSubjectId()).isEqualTo(ploB.getId()));
    Assertions.assertThat(ploResults)
        .filteredOn(r -> r.getStudentId().equals(studentUnassigned.getId()))
        .isEmpty();

    // Ca ba sinh vien van co ket qua cap CLO (cap 1-2 khong phu thuoc version).
    Assertions.assertThat(
            studentResultRepository.findByRunIdAndLevel(createdRunId, ResultLevel.CLO))
        .hasSize(3);
  }

  @Test
  @DisplayName(
      "Trùng lockKey đang PROCESSING -> 422; thu hồi lượt kẹt -> giải phóng lockKey để chạy lại")
  void processingLockBlocksDuplicateAndStaleRecoveryFreesLock() throws Exception {
    Program program = fixtures.program();
    Course course = fixtures.course();
    Term term = fixtures.term();
    ProgramVersion pv =
        programVersionRepository.save(
            ProgramVersion.builder()
                .programId(program.getId())
                .version("2026-LOCK-" + System.nanoTime())
                .status(ProgramVersionStatus.ACTIVE)
                .build());
    Syllabus syllabus =
        syllabusRepository.save(
            Syllabus.builder()
                .courseId(course.getId())
                .version("1.0")
                .status(SyllabusStatus.CONFIRMED)
                .build());
    CourseSection section =
        courseSectionRepository.save(
            CourseSection.builder()
                .code("SEC-LOCK-" + System.nanoTime())
                .courseId(course.getId())
                .syllabusId(syllabus.getId())
                .termId(term.getId())
                .status(SectionStatus.OPEN)
                .build());

    String lockKey = "SECTION:" + pv.getId() + ":" + section.getId() + ":NONE";
    com.hcmute.lms.lmsapi.document.CalculationRun stuckRun =
        calculationRunRepository.save(
            com.hcmute.lms.lmsapi.document.CalculationRun.builder()
                .scope(CalculationScope.SECTION)
                .scopeRef(
                    com.hcmute.lms.lmsapi.document.CalculationRun.ScopeRef.builder()
                        .sectionIds(List.of(section.getId()))
                        .build())
                .lockKey(lockKey)
                .programVersionId(pv.getId())
                .status(CalculationStatus.PROCESSING)
                .startedAt(Instant.now().minusSeconds(3600))
                .build());
    try {
      String adminToken = fixtures.bearerFor(Role.ADMIN);
      CalculationRunRequest req =
          CalculationRunRequest.builder()
              .scope(CalculationScope.SECTION)
              .sectionIds(List.of(section.getId()))
              .programVersionId(pv.getId())
              .build();

      mockMvc
          .perform(postAs(adminToken, "/api/v1/calculation-runs", req))
          .andExpect(status().isUnprocessableEntity());

      int recovered = staleRunRecovery.recoverStaleProcessingRuns();
      Assertions.assertThat(recovered).isGreaterThanOrEqualTo(1);
      com.hcmute.lms.lmsapi.document.CalculationRun updated =
          calculationRunRepository.findById(stuckRun.getId()).orElseThrow();
      Assertions.assertThat(updated.getStatus()).isEqualTo(CalculationStatus.FAILED);
      Assertions.assertThat(updated.getErrorMessage()).isNotBlank();

      MvcResult retryRes =
          mockMvc
              .perform(postAs(adminToken, "/api/v1/calculation-runs", req))
              .andExpect(status().isCreated())
              .andExpect(jsonPath("$.status").value("SUCCESS"))
              .andReturn();
      createdRunId = JsonPath.read(retryRes.getResponse().getContentAsString(), "$.id");
    } finally {
      calculationRunRepository.deleteById(stuckRun.getId());
    }
  }

  @Test
  @DisplayName(
      "ADR 0029: PROGRAM calculation blocks when 0 GRADUATED students exist, then filters only"
          + " GRADUATED for PI/PLO and exposes excluded-students endpoint")
  void programCalculation_FiltersOnlyGraduatedStudentsAndExposesExcludedStudents()
      throws Exception {
    Program program = fixtures.program();
    Course course = fixtures.course();
    Term term = fixtures.term();
    ProgramVersion pv =
        programVersionRepository.save(
            ProgramVersion.builder()
                .programId(program.getId())
                .version("2026-GRAD-" + System.nanoTime())
                .status(ProgramVersionStatus.ACTIVE)
                .build());
    Plo plo =
        ploRepository.save(
            Plo.builder()
                .programVersionId(pv.getId())
                .code("PLO1")
                .contentOriginal("PLO 1")
                .category(PloCategory.SPECIALIZED)
                .passThreshold(0.5)
                .build());
    Pi pi =
        piRepository.save(
            Pi.builder()
                .programVersionId(pv.getId())
                .ploId(plo.getId())
                .code("PI1.1")
                .contentOriginal("PI 1.1")
                .weight(1.0)
                .passThreshold(0.5)
                .courseIds(List.of(course.getId()))
                .build());
    Syllabus syllabus =
        syllabusRepository.save(
            Syllabus.builder()
                .courseId(course.getId())
                .version("1.0")
                .status(SyllabusStatus.CONFIRMED)
                .build());
    Clo clo =
        cloRepository.save(
            Clo.builder()
                .syllabusId(syllabus.getId())
                .courseId(course.getId())
                .code("CLO1")
                .contentOriginal("CLO 1")
                .bloomLevel(3)
                .measurement(CloMeasurement.builder().defaultPassThreshold(0.5).build())
                .build());
    cloPiLinkRepository.save(
        CloPiLink.builder()
            .programVersionId(pv.getId())
            .syllabusId(syllabus.getId())
            .cloId(clo.getId())
            .piId(pi.getId())
            .weight(1.0)
            .build());
    CourseSection section =
        courseSectionRepository.save(
            CourseSection.builder()
                .code("SEC-GRAD-" + System.nanoTime())
                .courseId(course.getId())
                .syllabusId(syllabus.getId())
                .termId(term.getId())
                .enrolledCount(2)
                .status(SectionStatus.OPEN)
                .build());

    Student firstStudent =
        studentRepository.save(
            Student.builder()
                .studentCode("SV_GRAD_1_" + System.nanoTime())
                .fullName("Sinh vien dang hoc")
                .cohort("K2022")
                .programVersionId(pv.getId())
                .status(StudentStatus.ACTIVE)
                .build());
    Student secondStudent =
        studentRepository.save(
            Student.builder()
                .studentCode("SV_GRAD_2_" + System.nanoTime())
                .fullName("Sinh vien thoi hoc")
                .cohort("K2022")
                .programVersionId(pv.getId())
                .status(StudentStatus.DROPPED_OUT)
                .build());

    for (Student enrolled : List.of(firstStudent, secondStudent)) {
      enrollmentRepository.save(
          Enrollment.builder()
              .sectionId(section.getId())
              .studentId(enrolled.getId())
              .status(EnrollmentStatus.ENROLLED)
              .enrolledAt(Instant.now())
              .build());
    }

    String itemId = new ObjectId().toHexString();
    Assessment assessment =
        assessmentRepository.save(
            Assessment.builder()
                .scope(AssessmentScope.SECTION)
                .sectionId(section.getId())
                .syllabusId(syllabus.getId())
                .code("CK")
                .name("Cuoi ky")
                .type(AssessmentType.MIDTERM)
                .phase(AssessmentPhase.MIDTERM)
                .status(AssessmentStatus.SCORE_ENTERED)
                .cloWeights(
                    List.of(AssessmentCloWeight.builder().cloId(clo.getId()).weight(1.0).build()))
                .items(
                    List.of(
                        AssessmentItem.builder()
                            .id(itemId)
                            .code("Q1")
                            .bloomLevel(3)
                            .outcomeMappings(
                                List.of(
                                    OutcomeMapping.builder()
                                        .cloId(clo.getId())
                                        .maxScore(10.0)
                                        .build()))
                            .build()))
                .build());
    ImportBatch batch =
        importBatchRepository.save(
            ImportBatch.builder()
                .sectionId(section.getId())
                .assessmentId(assessment.getId())
                .sourceSystem(ImportSourceSystem.CSV)
                .fileName("grad-scores.csv")
                .fileChecksum("hash-" + System.nanoTime())
                .reimportPolicy(ReimportPolicy.OVERWRITE)
                .status(ImportBatchStatus.CONFIRMED)
                .uploadedBy(new ObjectId().toHexString())
                .createdAt(Instant.now())
                .build());
    for (Student enrolled : List.of(firstStudent, secondStudent)) {
      scoreRepository.save(
          Score.builder()
              .sectionId(section.getId())
              .assessmentId(assessment.getId())
              .itemId(itemId)
              .cloId(clo.getId())
              .studentId(enrolled.getId())
              .rawScore(8.0)
              .maxScore(10.0)
              .importBatchId(batch.getId())
              .build());
    }

    String adminToken = fixtures.bearerFor(Role.ADMIN);
    CalculationRunRequest programReq =
        CalculationRunRequest.builder()
            .scope(CalculationScope.PROGRAM)
            .sectionIds(List.of(section.getId()))
            .programVersionId(pv.getId())
            .build();

    // 1. Chạy khi 0 SV GRADUATED -> FAILED kèm thống kê lý do cụ thể & tra cứu được
    // excluded-students
    MvcResult failedRes =
        mockMvc
            .perform(postAs(adminToken, "/api/v1/calculation-runs", programReq))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("FAILED"))
            .andExpect(jsonPath("$.errorMessage", containsString("GRADUATED")))
            .andExpect(jsonPath("$.errorMessage", containsString("1 đang học (ACTIVE)")))
            .andExpect(jsonPath("$.errorMessage", containsString("1 thôi học (DROPPED_OUT)")))
            .andExpect(jsonPath("$.eligibilitySummary.eligibleGraduatedCount").value(0))
            .andExpect(jsonPath("$.eligibilitySummary.excludedActiveCount").value(1))
            .andExpect(jsonPath("$.eligibilitySummary.excludedDroppedOutCount").value(1))
            .andExpect(jsonPath("$.eligibilitySummary.totalExcludedCount").value(2))
            .andReturn();
    String failedRunId = JsonPath.read(failedRes.getResponse().getContentAsString(), "$.id");

    mockMvc
        .perform(getAs(adminToken, "/api/v1/calculation-runs/{id}/excluded-students", failedRunId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content", hasSize(2)));

    mockMvc
        .perform(
            getAs(
                adminToken,
                "/api/v1/calculation-runs/{id}/excluded-students?status=DROPPED_OUT",
                failedRunId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content", hasSize(1)))
        .andExpect(jsonPath("$.content[0].studentId").value(secondStudent.getId()))
        .andExpect(jsonPath("$.content[0].statusAtRun").value("DROPPED_OUT"));

    // 2. Chuyển 1 SV sang GRADUATED -> SUCCESS, PI/PLO chỉ tính trên 1 SV, CLO vẫn đủ 2 SV
    firstStudent.setStatus(StudentStatus.GRADUATED);
    studentRepository.save(firstStudent);

    MvcResult okRes =
        mockMvc
            .perform(postAs(adminToken, "/api/v1/calculation-runs", programReq))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("SUCCESS"))
            .andExpect(jsonPath("$.eligibilitySummary.eligibleGraduatedCount").value(1))
            .andExpect(jsonPath("$.eligibilitySummary.excludedDroppedOutCount").value(1))
            .andExpect(jsonPath("$.eligibilitySummary.totalExcludedCount").value(1))
            .andReturn();
    String okRunId = JsonPath.read(okRes.getResponse().getContentAsString(), "$.id");
    createdRunId = okRunId;

    mockMvc
        .perform(
            getAs(adminToken, "/api/v1/calculation-runs/{id}/aggregate-results?level=PLO", okRunId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].counts.enrolled").value(1));

    mockMvc
        .perform(
            getAs(adminToken, "/api/v1/calculation-runs/{id}/student-results?level=CLO", okRunId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content", hasSize(2)));

    mockMvc
        .perform(getAs(adminToken, "/api/v1/calculation-runs/{id}/excluded-students", okRunId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content", hasSize(1)))
        .andExpect(jsonPath("$.content[0].studentId").value(secondStudent.getId()));

    // Dọn dẹp run FAILED phụ
    calculationRunRepository.deleteById(failedRunId);
  }

  private static Row findRowContaining(Sheet sheet, String col0, String col1) {
    for (Row row : sheet) {
      Cell c0 = row.getCell(0);
      Cell c1 = row.getCell(1);
      if (c0 != null
          && c1 != null
          && c0.getCellType() == CellType.STRING
          && c1.getCellType() == CellType.STRING
          && col0.equals(c0.getStringCellValue())
          && col1.equals(c1.getStringCellValue())) {
        return row;
      }
    }
    return null;
  }
}
