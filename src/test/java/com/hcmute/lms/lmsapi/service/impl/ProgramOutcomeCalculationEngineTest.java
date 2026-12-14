package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.CloPiLink;
import com.hcmute.lms.lmsapi.document.Pi;
import com.hcmute.lms.lmsapi.document.Plo;
import com.hcmute.lms.lmsapi.document.StudentResult;
import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.enums.CalculationScope;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.enums.ResultStatus;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Kiểm thử thuần cho {@link ProgramOutcomeCalculationEngine}:
 *
 * <ul>
 *   <li>Tầng PI theo đặc tả {@code doc/dac-ta-tinh-pi-theo-lan-hoc-gan-nhat-va-the-he-clo.md}
 *   <li>Tầng PLO (đủ PI, thiếu một phần PI chuẩn hóa theo §4.5, 0 PI -> INSUFFICIENT_DATA)
 *   <li>Từ chối ngưỡng đạt {@code passThreshold} rỗng/ngoài (0, 1] (không hardcode fallback 0.5)
 * </ul>
 */
@DisplayName("ProgramOutcomeCalculationEngine — PI theo lần học gần nhất & PLO chuẩn hóa")
class ProgramOutcomeCalculationEngineTest {

  private static final String PV_ID = "65f1a2b3c4d5e6f700000001";
  private static final String RUN_ID = "65f1a2b3c4d5e6f7000000aa";
  private static final String PI_ID = "65f1a2b3c4d5e6f700000010";
  private static final String PI2_ID = "65f1a2b3c4d5e6f700000012";
  private static final String PLO_ID = "65f1a2b3c4d5e6f700000020";
  private static final String STUDENT_A = "65f1a2b3c4d5e6f7000000a1";
  private static final String STUDENT_B = "65f1a2b3c4d5e6f7000000b1";
  private static final String STUDENT_C = "65f1a2b3c4d5e6f7000000c1";
  private static final String COURSE_ID = "65f1a2b3c4d5e6f7000000cc";
  private static final String COURSE2_ID = "65f1a2b3c4d5e6f7000000cd";
  private static final String SEC_A_HK1 = "65f1a2b3c4d5e6f700000051";
  private static final String SEC_B_HK1 = "65f1a2b3c4d5e6f700000052";
  private static final String SEC_B_HK3 = "65f1a2b3c4d5e6f700000053";
  private static final String SEC_C_HK1 = "65f1a2b3c4d5e6f700000054";
  private static final String SEC_C_HK3 = "65f1a2b3c4d5e6f700000055";
  private static final String SEC_C_HK4 = "65f1a2b3c4d5e6f700000056";

  private static final String SYL_OLD = "65f1a2b3c4d5e6f7000000d1";
  private static final String SYL_NEW = "65f1a2b3c4d5e6f7000000d2";
  private static final String CLO1_OLD = "65f1a2b3c4d5e6f7000000e1";
  private static final String CLO2_OLD = "65f1a2b3c4d5e6f7000000e2";
  private static final String CLO1_NEW = "65f1a2b3c4d5e6f7000000f1";
  private static final String CLO2_NEW = "65f1a2b3c4d5e6f7000000f2";

  private static final String TERM_HK1 = "65f1a2b3c4d5e6f700000011";
  private static final String TERM_HK3 = "65f1a2b3c4d5e6f700000013";
  private static final String TERM_HK4 = "65f1a2b3c4d5e6f700000014";

  private ProgramOutcomeCalculationEngine engine;
  private CalculationRun run;
  private Map<String, Term> termMap;
  private Map<String, String> courseIdByCloId;

  @BeforeEach
  void setUp() {
    engine = new ProgramOutcomeCalculationEngine();
    courseIdByCloId =
        Map.of(
            CLO1_OLD, COURSE_ID,
            CLO2_OLD, COURSE_ID,
            CLO1_NEW, COURSE_ID,
            CLO2_NEW, COURSE_ID);
    run = CalculationRun.builder().id(RUN_ID).build();
    termMap =
        Map.of(
            TERM_HK1, term(TERM_HK1, 20251),
            TERM_HK3, term(TERM_HK3, 20253),
            TERM_HK4, term(TERM_HK4, 20254));
  }

  private Term term(String id, int sortOrder) {
    return Term.builder().id(id).sortOrder(sortOrder).build();
  }

  private Pi pi() {
    return Pi.builder()
        .id(PI_ID)
        .programVersionId(PV_ID)
        .ploId(PLO_ID)
        .code("PI1.1")
        .weight(1.0)
        .passThreshold(0.6)
        .build();
  }

  private CloPiLink link(String syllabusId, String cloId, double weight) {
    return link(syllabusId, cloId, PI_ID, weight);
  }

  private CloPiLink link(String syllabusId, String cloId, String piId, double weight) {
    return CloPiLink.builder()
        .programVersionId(PV_ID)
        .syllabusId(syllabusId)
        .cloId(cloId)
        .piId(piId)
        .weight(weight)
        .build();
  }

  private StudentResult cloResult(
      String id,
      String studentId,
      String cloId,
      String syllabusId,
      String termId,
      double value,
      ResultStatus status) {
    String sectionId;
    if (STUDENT_A.equals(studentId)) {
      sectionId = SEC_A_HK1;
    } else if (STUDENT_B.equals(studentId)) {
      sectionId = TERM_HK1.equals(termId) ? SEC_B_HK1 : SEC_B_HK3;
    } else if (TERM_HK1.equals(termId)) {
      sectionId = SEC_C_HK1;
    } else if (TERM_HK3.equals(termId)) {
      sectionId = SEC_C_HK3;
    } else {
      sectionId = SEC_C_HK4;
    }
    return StudentResult.builder()
        .id(id)
        .runId(RUN_ID)
        .level(ResultLevel.CLO)
        .subjectId(cloId)
        .sectionId(sectionId)
        .studentId(studentId)
        .syllabusId(syllabusId)
        .termId(termId)
        .status(status)
        .value(status == ResultStatus.COMPUTED ? value : null)
        .build();
  }

  private CourseCloCalculationEngine.CalculationAccumulator runPi(
      Set<String> students, List<StudentResult> cloResults, List<CloPiLink> links) {
    return runProgram(List.of(pi()), List.of(), links, courseIdByCloId, students, cloResults);
  }

  private CourseCloCalculationEngine.CalculationAccumulator runProgram(
      List<Pi> pis,
      List<Plo> plos,
      List<CloPiLink> links,
      Map<String, String> cloCourseMap,
      Set<String> students,
      List<StudentResult> cloResults) {
    CourseCloCalculationEngine.CalculationAccumulator acc =
        new CourseCloCalculationEngine.CalculationAccumulator();
    engine.computeProgramLevels(
        run,
        CalculationScope.PROGRAM,
        null,
        null,
        PV_ID,
        pis,
        plos,
        links,
        cloCourseMap,
        students,
        cloResults,
        termMap,
        acc);
    return acc;
  }

  private StudentResult resultFor(
      CourseCloCalculationEngine.CalculationAccumulator acc,
      ResultLevel level,
      String subjectId,
      String studentId) {
    return acc.studentResults.stream()
        .filter(
            r ->
                r.getLevel() == level
                    && subjectId.equals(r.getSubjectId())
                    && studentId.equals(r.getStudentId()))
        .findFirst()
        .orElseThrow(
            () ->
                new AssertionError(
                    "Thiếu kết quả " + level + " cho subject " + subjectId + " SV " + studentId));
  }

  private StudentResult piResult(
      CourseCloCalculationEngine.CalculationAccumulator acc, String studentId) {
    return resultFor(acc, ResultLevel.PI, PI_ID, studentId);
  }

  @Test
  @DisplayName(
      "AC-PI-02/03: học lại đổi đề cương chỉ tính CLO mới; cùng một run người chưa học lại vẫn tính CLO cũ")
  void retakeWithNewSyllabusUsesOnlyNewGeneration() {
    List<CloPiLink> links =
        List.of(
            link(SYL_OLD, CLO1_OLD, 0.5),
            link(SYL_OLD, CLO2_OLD, 0.5),
            link(SYL_NEW, CLO1_NEW, 0.6),
            link(SYL_NEW, CLO2_NEW, 0.4));

    List<StudentResult> cloResults =
        List.of(
            cloResult("r-a1", STUDENT_A, CLO1_OLD, SYL_OLD, TERM_HK1, 0.8, ResultStatus.COMPUTED),
            cloResult("r-a2", STUDENT_A, CLO2_OLD, SYL_OLD, TERM_HK1, 0.4, ResultStatus.COMPUTED),
            cloResult("r-b1", STUDENT_B, CLO1_OLD, SYL_OLD, TERM_HK1, 0.8, ResultStatus.COMPUTED),
            cloResult("r-b2", STUDENT_B, CLO2_OLD, SYL_OLD, TERM_HK1, 0.4, ResultStatus.COMPUTED),
            cloResult("r-b3", STUDENT_B, CLO1_NEW, SYL_NEW, TERM_HK3, 0.9, ResultStatus.COMPUTED),
            cloResult("r-b4", STUDENT_B, CLO2_NEW, SYL_NEW, TERM_HK3, 0.5, ResultStatus.COMPUTED));

    var acc = runPi(Set.of(STUDENT_A, STUDENT_B), cloResults, links);

    StudentResult piA = piResult(acc, STUDENT_A);
    assertThat(piA.getStatus()).isEqualTo(ResultStatus.COMPUTED);
    assertThat(piA.getValue()).isCloseTo(0.60, org.assertj.core.data.Offset.offset(1e-9));
    assertThat(piA.getCompleteness().getRequiredCount()).isEqualTo(2);
    assertThat(piA.getCompleteness().getAvailableCount()).isEqualTo(2);
    assertThat(piA.getInputs())
        .extracting(StudentResult.ResultInput::getRefId)
        .containsExactlyInAnyOrder("r-a1", "r-a2");

    StudentResult piB = piResult(acc, STUDENT_B);
    assertThat(piB.getStatus()).isEqualTo(ResultStatus.COMPUTED);
    assertThat(piB.getValue()).isCloseTo(0.74, org.assertj.core.data.Offset.offset(1e-9));
    assertThat(piB.getCompleteness().getRequiredCount()).isEqualTo(2);
    assertThat(piB.getCompleteness().getAvailableCount()).isEqualTo(2);
    assertThat(piB.getInputs())
        .extracting(StudentResult.ResultInput::getRefId)
        .containsExactlyInAnyOrder("r-b3", "r-b4");
  }

  @Test
  @DisplayName(
      "AC-PI-01: học lại cùng đề cương chỉ lấy lần học sau, không cộng/trung bình với lần trước")
  void retakeWithSameSyllabusUsesLatestAttemptOnly() {
    List<CloPiLink> links = List.of(link(SYL_OLD, CLO1_OLD, 1.0));

    List<StudentResult> cloResults =
        List.of(
            cloResult(
                "r-c1-old", STUDENT_C, CLO1_OLD, SYL_OLD, TERM_HK1, 0.2, ResultStatus.COMPUTED),
            cloResult(
                "r-c1-new", STUDENT_C, CLO1_OLD, SYL_OLD, TERM_HK3, 0.9, ResultStatus.COMPUTED));

    var acc = runPi(Set.of(STUDENT_C), cloResults, links);

    StudentResult piC = piResult(acc, STUDENT_C);
    assertThat(piC.getStatus()).isEqualTo(ResultStatus.COMPUTED);
    assertThat(piC.getValue()).isCloseTo(0.9, org.assertj.core.data.Offset.offset(1e-9));
    assertThat(piC.getInputs())
        .extracting(StudentResult.ResultInput::getRefId)
        .containsExactly("r-c1-new");
  }

  @Test
  @DisplayName(
      "AC-PI-04: học trễ (lần học đầu tiên ở học kỳ muộn) vẫn tính bình thường bằng đề cương của lần học đó")
  void lateFirstAttemptUsesItsOwnSyllabus() {
    List<CloPiLink> links = List.of(link(SYL_OLD, CLO1_OLD, 0.5), link(SYL_NEW, CLO1_NEW, 1.0));

    List<StudentResult> cloResults =
        List.of(
            cloResult(
                "r-c-late", STUDENT_C, CLO1_NEW, SYL_NEW, TERM_HK4, 0.7, ResultStatus.COMPUTED));

    var acc = runPi(Set.of(STUDENT_C), cloResults, links);

    StudentResult piC = piResult(acc, STUDENT_C);
    assertThat(piC.getStatus()).isEqualTo(ResultStatus.COMPUTED);
    assertThat(piC.getValue()).isCloseTo(0.7, org.assertj.core.data.Offset.offset(1e-9));
    assertThat(piC.getCompleteness().getRequiredCount()).isEqualTo(1);
    assertThat(piC.getCompleteness().getAvailableCount()).isEqualTo(1);
  }

  @Test
  @DisplayName(
      "AC-PI-05: lần học gần nhất thiếu dữ liệu thì môn không đóng góp, không fallback về điểm cũ")
  void latestAttemptInsufficientDataDoesNotFallBackToPreviousAttempt() {
    List<CloPiLink> links =
        List.of(
            link(SYL_OLD, CLO1_OLD, 0.5),
            link(SYL_OLD, CLO2_OLD, 0.5),
            link(SYL_NEW, CLO1_NEW, 0.6),
            link(SYL_NEW, CLO2_NEW, 0.4));

    List<StudentResult> cloResults =
        List.of(
            cloResult("r-b1", STUDENT_B, CLO1_OLD, SYL_OLD, TERM_HK1, 0.8, ResultStatus.COMPUTED),
            cloResult("r-b2", STUDENT_B, CLO2_OLD, SYL_OLD, TERM_HK1, 0.4, ResultStatus.COMPUTED),
            cloResult(
                "r-b3",
                STUDENT_B,
                CLO1_NEW,
                SYL_NEW,
                TERM_HK3,
                0.0,
                ResultStatus.INSUFFICIENT_DATA),
            cloResult(
                "r-b4",
                STUDENT_B,
                CLO2_NEW,
                SYL_NEW,
                TERM_HK3,
                0.0,
                ResultStatus.INSUFFICIENT_DATA));

    var acc = runPi(Set.of(STUDENT_B), cloResults, links);

    StudentResult piB = piResult(acc, STUDENT_B);
    assertThat(piB.getStatus()).isEqualTo(ResultStatus.INSUFFICIENT_DATA);
    assertThat(piB.getValue()).isNull();
    assertThat(piB.getInputs()).isEmpty();
    assertThat(piB.getCompleteness().getRequiredCount()).isEqualTo(2);
    assertThat(piB.getCompleteness().getAvailableCount()).isEqualTo(0);
    assertThat(piB.getCompleteness().getRatio()).isEqualTo(0.0);
  }

  @Test
  @DisplayName(
      "AC-PI-06: đề cương mới chưa có link trong CTĐT của sinh viên thì đóng góp của môn bị thiếu")
  void missingLinksForNewSyllabusYieldsInsufficientPi() {
    List<CloPiLink> links = List.of(link(SYL_OLD, CLO1_OLD, 0.5), link(SYL_OLD, CLO2_OLD, 0.5));

    List<StudentResult> cloResults =
        List.of(
            cloResult("r-b1", STUDENT_B, CLO1_OLD, SYL_OLD, TERM_HK1, 0.8, ResultStatus.COMPUTED),
            cloResult("r-b2", STUDENT_B, CLO2_OLD, SYL_OLD, TERM_HK1, 0.4, ResultStatus.COMPUTED),
            cloResult("r-b3", STUDENT_B, CLO1_NEW, SYL_NEW, TERM_HK3, 0.9, ResultStatus.COMPUTED),
            cloResult("r-b4", STUDENT_B, CLO2_NEW, SYL_NEW, TERM_HK3, 0.5, ResultStatus.COMPUTED));

    var acc = runPi(Set.of(STUDENT_B), cloResults, links);

    StudentResult piB = piResult(acc, STUDENT_B);
    assertThat(piB.getStatus()).isEqualTo(ResultStatus.INSUFFICIENT_DATA);
    assertThat(piB.getInputs()).isEmpty();
  }

  @Test
  @DisplayName("Rule 02: PI thiếu passThreshold (null) phải ném BusinessRuleViolationException")
  void nullPiPassThresholdThrows() {
    Pi badPi =
        Pi.builder()
            .id(PI_ID)
            .programVersionId(PV_ID)
            .ploId(PLO_ID)
            .code("PI1.1")
            .weight(1.0)
            .passThreshold(null)
            .build();
    List<CloPiLink> links = List.of(link(SYL_OLD, CLO1_OLD, 1.0));
    List<StudentResult> cloResults =
        List.of(
            cloResult("r-a1", STUDENT_A, CLO1_OLD, SYL_OLD, TERM_HK1, 0.8, ResultStatus.COMPUTED));

    assertThatThrownBy(
            () ->
                runProgram(
                    List.of(badPi),
                    List.of(),
                    links,
                    courseIdByCloId,
                    Set.of(STUDENT_A),
                    cloResults))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("PI1.1");
  }

  @Test
  @DisplayName("Rule 02: PLO thiếu passThreshold (null) phải ném BusinessRuleViolationException")
  void nullPloPassThresholdThrows() {
    Plo badPlo =
        Plo.builder().id(PLO_ID).programVersionId(PV_ID).code("PLO1").passThreshold(null).build();
    List<CloPiLink> links = List.of(link(SYL_OLD, CLO1_OLD, 1.0));
    List<StudentResult> cloResults =
        List.of(
            cloResult("r-a1", STUDENT_A, CLO1_OLD, SYL_OLD, TERM_HK1, 0.8, ResultStatus.COMPUTED));

    assertThatThrownBy(
            () ->
                runProgram(
                    List.of(pi()),
                    List.of(badPlo),
                    links,
                    courseIdByCloId,
                    Set.of(STUDENT_A),
                    cloResults))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("PLO1");
  }

  @Test
  @DisplayName(
      "Đặc tả §4.5 Level 4 PLO: đủ tất cả PI, thiếu một phần PI (chuẩn hóa), và 0 PI (INSUFFICIENT_DATA)")
  void level4PloFullPartialAndZeroEvaluatedPis() {
    Pi pi1 =
        Pi.builder()
            .id(PI_ID)
            .programVersionId(PV_ID)
            .ploId(PLO_ID)
            .code("PI1.1")
            .weight(0.4)
            .passThreshold(0.5)
            .build();
    Pi pi2 =
        Pi.builder()
            .id(PI2_ID)
            .programVersionId(PV_ID)
            .ploId(PLO_ID)
            .code("PI1.2")
            .weight(0.6)
            .passThreshold(0.5)
            .build();
    Plo plo =
        Plo.builder().id(PLO_ID).programVersionId(PV_ID).code("PLO1").passThreshold(0.65).build();

    List<CloPiLink> links =
        List.of(link(SYL_OLD, CLO1_OLD, PI_ID, 1.0), link(SYL_OLD, CLO2_OLD, PI2_ID, 1.0));
    Map<String, String> twoCourseMap = Map.of(CLO1_OLD, COURSE_ID, CLO2_OLD, COURSE2_ID);

    // STUDENT_A: có cả PI1 (0.5) và PI2 (0.8) -> 0.4*0.5 + 0.6*0.8 = 0.68 >= 0.65 (PASSED)
    // STUDENT_B: chỉ có PI1 (0.7) -> chuẩn hóa theo §4.5: (0.4*0.7)/0.4 = 0.70 >= 0.65 (PASSED)
    // STUDENT_C: không có PI nào -> INSUFFICIENT_DATA
    List<StudentResult> cloResults =
        List.of(
            cloResult("r-a1", STUDENT_A, CLO1_OLD, SYL_OLD, TERM_HK1, 0.5, ResultStatus.COMPUTED),
            cloResult("r-a2", STUDENT_A, CLO2_OLD, SYL_OLD, TERM_HK1, 0.8, ResultStatus.COMPUTED),
            cloResult("r-b1", STUDENT_B, CLO1_OLD, SYL_OLD, TERM_HK1, 0.7, ResultStatus.COMPUTED));

    var acc =
        runProgram(
            List.of(pi1, pi2),
            List.of(plo),
            links,
            twoCourseMap,
            Set.of(STUDENT_A, STUDENT_B, STUDENT_C),
            cloResults);

    StudentResult ploA = resultFor(acc, ResultLevel.PLO, PLO_ID, STUDENT_A);
    assertThat(ploA.getStatus()).isEqualTo(ResultStatus.COMPUTED);
    assertThat(ploA.getValue()).isCloseTo(0.68, org.assertj.core.data.Offset.offset(1e-9));
    assertThat(ploA.getPassed()).isTrue();
    assertThat(ploA.getCompleteness().getRequiredCount()).isEqualTo(2);
    assertThat(ploA.getCompleteness().getAvailableCount()).isEqualTo(2);

    StudentResult ploB = resultFor(acc, ResultLevel.PLO, PLO_ID, STUDENT_B);
    assertThat(ploB.getStatus()).isEqualTo(ResultStatus.COMPUTED);
    assertThat(ploB.getValue()).isCloseTo(0.70, org.assertj.core.data.Offset.offset(1e-9));
    assertThat(ploB.getPassed()).isTrue();
    assertThat(ploB.getCompleteness().getRequiredCount()).isEqualTo(2);
    assertThat(ploB.getCompleteness().getAvailableCount()).isEqualTo(1);
    assertThat(ploB.getCompleteness().getRatio())
        .isCloseTo(0.5, org.assertj.core.data.Offset.offset(1e-9));

    StudentResult ploC = resultFor(acc, ResultLevel.PLO, PLO_ID, STUDENT_C);
    assertThat(ploC.getStatus()).isEqualTo(ResultStatus.INSUFFICIENT_DATA);
    assertThat(ploC.getValue()).isNull();
    assertThat(ploC.getInputs()).isEmpty();
  }
}
