package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.CloPiLink;
import com.hcmute.lms.lmsapi.document.Pi;
import com.hcmute.lms.lmsapi.document.StudentResult;
import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.document.Verification;
import com.hcmute.lms.lmsapi.dto.CalculationRunRequest;
import com.hcmute.lms.lmsapi.enums.CalculationScope;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.enums.ResultStatus;
import com.hcmute.lms.lmsapi.enums.VerificationStatus;
import com.hcmute.lms.lmsapi.repository.CloPiLinkRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.PiRepository;
import com.hcmute.lms.lmsapi.repository.PloRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;

/**
 * Kiểm thử tầng PI theo đặc tả {@code doc/dac-ta-tinh-pi-theo-lan-hoc-gan-nhat-va-the-he-clo.md}:
 * chọn đúng một lần học gần nhất theo môn trong phạm vi chạy và tính PI chỉ bằng CLO/link của đề
 * cương thuộc lần học đó.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("ProgramOutcomeCalculationEngine — PI theo lần học gần nhất và thế hệ CLO")
class ProgramOutcomeCalculationEngineTest {

  private static final String PV_ID = "65f1a2b3c4d5e6f700000001";
  private static final String RUN_ID = "65f1a2b3c4d5e6f7000000aa";
  private static final String PI_ID = "65f1a2b3c4d5e6f700000010";
  private static final String PLO_ID = "65f1a2b3c4d5e6f700000020";
  private static final String STUDENT_A = "65f1a2b3c4d5e6f7000000a1";
  private static final String STUDENT_B = "65f1a2b3c4d5e6f7000000b1";
  private static final String STUDENT_C = "65f1a2b3c4d5e6f7000000c1";
  private static final String COURSE_ID = "65f1a2b3c4d5e6f7000000cc";
  // Một sectionId riêng cho mỗi lần học; engine nhận diện lần học bằng sectionId.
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

  @Mock private CloPiLinkRepository cloPiLinkRepository;
  @Mock private PiRepository piRepository;
  @Mock private PloRepository ploRepository;
  @Mock private CloRepository cloRepository;
  @Mock private MongoTemplate mongoTemplate;

  private ProgramOutcomeCalculationEngine engine;
  private CalculationRun run;
  private CalculationRunRequest request;
  private Map<String, Term> termMap;

  @BeforeEach
  void setUp() {
    engine =
        new ProgramOutcomeCalculationEngine(
            cloPiLinkRepository, piRepository, ploRepository, cloRepository, mongoTemplate);
    // Cả hai thế hệ CLO đều thuộc cùng một môn OOP.
    when(cloRepository.findAllById(org.mockito.ArgumentMatchers.anyIterable()))
        .thenReturn(
            List.of(
                com.hcmute.lms.lmsapi.document.Clo.builder()
                    .id(CLO1_OLD)
                    .courseId(COURSE_ID)
                    .syllabusId(SYL_OLD)
                    .build(),
                com.hcmute.lms.lmsapi.document.Clo.builder()
                    .id(CLO2_OLD)
                    .courseId(COURSE_ID)
                    .syllabusId(SYL_OLD)
                    .build(),
                com.hcmute.lms.lmsapi.document.Clo.builder()
                    .id(CLO1_NEW)
                    .courseId(COURSE_ID)
                    .syllabusId(SYL_NEW)
                    .build(),
                com.hcmute.lms.lmsapi.document.Clo.builder()
                    .id(CLO2_NEW)
                    .courseId(COURSE_ID)
                    .syllabusId(SYL_NEW)
                    .build()));
    run = CalculationRun.builder().id(RUN_ID).build();
    request =
        CalculationRunRequest.builder().scope(CalculationScope.PROGRAM).official(true).build();
    termMap =
        Map.of(
            TERM_HK1, term(TERM_HK1, 20251),
            TERM_HK3, term(TERM_HK3, 20253),
            TERM_HK4, term(TERM_HK4, 20254));
    when(piRepository.findByProgramVersionIdOrderByCodeAsc(PV_ID)).thenReturn(List.of(pi()));
    when(ploRepository.findByProgramVersionIdOrderByCodeAsc(PV_ID)).thenReturn(List.of());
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
    return CloPiLink.builder()
        .programVersionId(PV_ID)
        .syllabusId(syllabusId)
        .cloId(cloId)
        .piId(PI_ID)
        .weight(weight)
        .verification(Verification.builder().status(VerificationStatus.VERIFIED).build())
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
    return cloResult(id, studentId, cloId, syllabusId, termId, value, status, sectionFor(id));
  }

  private String sectionFor(String resultId) {
    return switch (resultId) {
      case "r-a1", "r-a2" -> SEC_A_HK1;
      case "r-b1", "r-b2" -> SEC_B_HK1;
      case "r-b3", "r-b4" -> SEC_B_HK3;
      case "r-c1-old" -> SEC_C_HK1;
      case "r-c1-new" -> SEC_C_HK3;
      case "r-c-late" -> SEC_C_HK4;
      default -> SEC_A_HK1;
    };
  }

  private StudentResult cloResult(
      String id,
      String studentId,
      String cloId,
      String syllabusId,
      String termId,
      double value,
      ResultStatus status,
      String sectionId) {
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
      Set<String> students, List<StudentResult> cloResults) {
    CourseCloCalculationEngine.CalculationAccumulator acc =
        new CourseCloCalculationEngine.CalculationAccumulator();
    engine.computeProgramLevels(run, request, PV_ID, students, cloResults, termMap, acc);
    return acc;
  }

  private StudentResult piResult(
      CourseCloCalculationEngine.CalculationAccumulator acc, String studentId) {
    return acc.studentResults.stream()
        .filter(
            r ->
                r.getLevel() == ResultLevel.PI
                    && PI_ID.equals(r.getSubjectId())
                    && studentId.equals(r.getStudentId()))
        .findFirst()
        .orElseThrow(() -> new AssertionError("Thiếu kết quả PI cho sinh viên " + studentId));
  }

  @Test
  @DisplayName(
      "AC-PI-02/03: học lại đổi đề cương chỉ tính CLO mới; cùng một run người chưa học lại vẫn tính CLO cũ")
  void retakeWithNewSyllabusUsesOnlyNewGeneration() {
    when(cloPiLinkRepository.findByProgramVersionId(PV_ID))
        .thenReturn(
            List.of(
                link(SYL_OLD, CLO1_OLD, 0.5),
                link(SYL_OLD, CLO2_OLD, 0.5),
                link(SYL_NEW, CLO1_NEW, 0.6),
                link(SYL_NEW, CLO2_NEW, 0.4)));

    // A: chỉ học lần đầu bằng đề cương cũ ở HK1.
    // B: học lần đầu bằng đề cương cũ ở HK1, học lại bằng đề cương mới ở HK3.
    List<StudentResult> cloResults =
        List.of(
            cloResult("r-a1", STUDENT_A, CLO1_OLD, SYL_OLD, TERM_HK1, 0.8, ResultStatus.COMPUTED),
            cloResult("r-a2", STUDENT_A, CLO2_OLD, SYL_OLD, TERM_HK1, 0.4, ResultStatus.COMPUTED),
            cloResult("r-b1", STUDENT_B, CLO1_OLD, SYL_OLD, TERM_HK1, 0.8, ResultStatus.COMPUTED),
            cloResult("r-b2", STUDENT_B, CLO2_OLD, SYL_OLD, TERM_HK1, 0.4, ResultStatus.COMPUTED),
            cloResult("r-b3", STUDENT_B, CLO1_NEW, SYL_NEW, TERM_HK3, 0.9, ResultStatus.COMPUTED),
            cloResult("r-b4", STUDENT_B, CLO2_NEW, SYL_NEW, TERM_HK3, 0.5, ResultStatus.COMPUTED));

    var acc = runPi(Set.of(STUDENT_A, STUDENT_B), cloResults);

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
    // Chỉ thế hệ mới: (0.6*0.9 + 0.4*0.5) / 1.0 = 0.74 — không phải 0.67 của cách cộng cả hai thế
    // hệ.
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
    when(cloPiLinkRepository.findByProgramVersionId(PV_ID))
        .thenReturn(List.of(link(SYL_OLD, CLO1_OLD, 1.0)));

    List<StudentResult> cloResults =
        List.of(
            cloResult(
                "r-c1-old", STUDENT_C, CLO1_OLD, SYL_OLD, TERM_HK1, 0.2, ResultStatus.COMPUTED),
            cloResult(
                "r-c1-new", STUDENT_C, CLO1_OLD, SYL_OLD, TERM_HK3, 0.9, ResultStatus.COMPUTED));

    var acc = runPi(Set.of(STUDENT_C), cloResults);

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
    when(cloPiLinkRepository.findByProgramVersionId(PV_ID))
        .thenReturn(List.of(link(SYL_OLD, CLO1_OLD, 0.5), link(SYL_NEW, CLO1_NEW, 1.0)));

    // C học môn này lần đầu ở HK4 bằng đề cương mới (học trễ so với tiến độ chuẩn).
    List<StudentResult> cloResults =
        List.of(
            cloResult(
                "r-c-late", STUDENT_C, CLO1_NEW, SYL_NEW, TERM_HK4, 0.7, ResultStatus.COMPUTED));

    var acc = runPi(Set.of(STUDENT_C), cloResults);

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
    when(cloPiLinkRepository.findByProgramVersionId(PV_ID))
        .thenReturn(
            List.of(
                link(SYL_OLD, CLO1_OLD, 0.5),
                link(SYL_OLD, CLO2_OLD, 0.5),
                link(SYL_NEW, CLO1_NEW, 0.6),
                link(SYL_NEW, CLO2_NEW, 0.4)));

    // B học lại bằng đề cương mới nhưng cấp 2 là INSUFFICIENT_DATA; điểm cũ HK1 vẫn COMPUTED.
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

    var acc = runPi(Set.of(STUDENT_B), cloResults);

    StudentResult piB = piResult(acc, STUDENT_B);
    assertThat(piB.getStatus()).isEqualTo(ResultStatus.INSUFFICIENT_DATA);
    assertThat(piB.getValue()).isNull();
    assertThat(piB.getInputs()).isEmpty();
    // requiredCount vẫn đếm 2 link của thế hệ mới (lần học đã chọn), availableCount = 0.
    assertThat(piB.getCompleteness().getRequiredCount()).isEqualTo(2);
    assertThat(piB.getCompleteness().getAvailableCount()).isEqualTo(0);
    assertThat(piB.getCompleteness().getRatio()).isEqualTo(0.0);
  }

  @Test
  @DisplayName(
      "AC-PI-06: đề cương mới chưa có link VERIFIED trong CTĐT của sinh viên thì đóng góp của môn bị thiếu (không tự suy theo mã CLO)")
  void missingLinksForNewSyllabusYieldsInsufficientPi() {
    // Chỉ có link của đề cương cũ; đề cương mới chưa được import liên kết.
    when(cloPiLinkRepository.findByProgramVersionId(PV_ID))
        .thenReturn(List.of(link(SYL_OLD, CLO1_OLD, 0.5), link(SYL_OLD, CLO2_OLD, 0.5)));

    List<StudentResult> cloResults =
        List.of(
            cloResult("r-b1", STUDENT_B, CLO1_OLD, SYL_OLD, TERM_HK1, 0.8, ResultStatus.COMPUTED),
            cloResult("r-b2", STUDENT_B, CLO2_OLD, SYL_OLD, TERM_HK1, 0.4, ResultStatus.COMPUTED),
            cloResult("r-b3", STUDENT_B, CLO1_NEW, SYL_NEW, TERM_HK3, 0.9, ResultStatus.COMPUTED),
            cloResult("r-b4", STUDENT_B, CLO2_NEW, SYL_NEW, TERM_HK3, 0.5, ResultStatus.COMPUTED));

    var acc = runPi(Set.of(STUDENT_B), cloResults);

    StudentResult piB = piResult(acc, STUDENT_B);
    assertThat(piB.getStatus()).isEqualTo(ResultStatus.INSUFFICIENT_DATA);
    assertThat(piB.getInputs()).isEmpty();
  }
}
