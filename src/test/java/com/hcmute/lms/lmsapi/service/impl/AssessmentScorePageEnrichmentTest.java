package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentAttainmentSummary;
import com.hcmute.lms.lmsapi.document.AssessmentCloResult;
import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CloMeasurement;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.OutcomeMapping;
import com.hcmute.lms.lmsapi.document.Score;
import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScorePageResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.score.StudentCloAttainmentDto;
import com.hcmute.lms.lmsapi.enums.AssessmentScope;
import com.hcmute.lms.lmsapi.enums.AssessmentStatus;
import com.hcmute.lms.lmsapi.enums.ResultStatus;
import com.hcmute.lms.lmsapi.repository.AssessmentCloResultRepository;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.EnrollmentRepository;
import com.hcmute.lms.lmsapi.repository.ScoreRepository;
import com.hcmute.lms.lmsapi.repository.StudentRepository;
import com.hcmute.lms.lmsapi.util.CsvUtils;
import com.hcmute.lms.lmsapi.util.ImportTemplateResponses;
import com.hcmute.lms.lmsapi.util.XlsxCsvConverter;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

@ExtendWith(MockitoExtension.class)
@DisplayName(
    "Scores page (#5): sectionCode + itemColumns đi kèm trang điểm (additive, không phá phân trang theo sinh viên)")
class AssessmentScorePageEnrichmentTest {

  private static final String SECTION = "671dcba5f123456789abc101";
  private static final String ASSESSMENT = "671dcba5f123456789abc102";
  private static final String ITEM = "671dcba5f123456789abc201";
  private static final String CLO1 = "671dcba5f123456789abc001";
  private static final String CLO2 = "671dcba5f123456789abc002";
  private static final String STUDENT1 = "671dcba5f123456789abc701";
  private static final String STUDENT2 = "671dcba5f123456789abc702";
  private static final String STUDENT3 = "671dcba5f123456789abc703";
  private static final String STUDENT4 = "671dcba5f123456789abc704";

  @Mock private AssessmentRepository assessmentRepository;
  @Mock private AssessmentCloResultRepository assessmentCloResultRepository;
  @Mock private CloRepository cloRepository;
  @Mock private ScoreRepository scoreRepository;
  @Mock private EnrollmentRepository enrollmentRepository;
  @Mock private StudentRepository studentRepository;
  @Mock private CourseSectionRepository sectionRepository;

  private AssessmentScoreQueryHelper helper;

  @BeforeEach
  void setUp() {
    AssessmentItemValidator validator =
        new AssessmentItemValidator(cloRepository, assessmentRepository);
    helper =
        new AssessmentScoreQueryHelper(
            assessmentRepository,
            assessmentCloResultRepository,
            cloRepository,
            scoreRepository,
            enrollmentRepository,
            studentRepository,
            validator,
            sectionRepository);
  }

  private Assessment sectionAssessment() {
    return Assessment.builder()
        .id(ASSESSMENT)
        .sectionId(SECTION)
        .code("KT1")
        .scope(AssessmentScope.SECTION)
        .status(AssessmentStatus.SCORE_ENTERED)
        .items(
            List.of(
                AssessmentItem.builder()
                    .id(ITEM)
                    .code("Q1")
                    .bloomLevel(2)
                    .outcomeMappings(
                        List.of(OutcomeMapping.builder().cloId(CLO1).maxScore(5.0).build()))
                    .build()))
        .build();
  }

  @Test
  @DisplayName(
      "Trang điểm kèm sectionCode và itemColumns (itemCode/cloCode/maxScore) trong cùng một response")
  void pageIncludesSectionCodeAndItemColumns() {
    when(assessmentRepository.findById(ASSESSMENT)).thenReturn(Optional.of(sectionAssessment()));
    when(scoreRepository.findBySectionIdAndAssessmentId(SECTION, ASSESSMENT))
        .thenReturn(
            List.of(
                Score.builder()
                    .id("671dcba5f123456789abc801")
                    .sectionId(SECTION)
                    .assessmentId(ASSESSMENT)
                    .itemId(ITEM)
                    .cloId(CLO1)
                    .studentId(STUDENT1)
                    .rawScore(4.0)
                    .maxScore(5.0)
                    .build()));
    when(studentRepository.findAllById(any()))
        .thenReturn(
            List.of(
                Student.builder()
                    .id(STUDENT1)
                    .studentCode("SV-A")
                    .fullName("Sinh viên A (DỮ LIỆU THỬ NGHIỆM)")
                    .build()));
    stubSectionAndClo1();
    when(assessmentCloResultRepository.findBySectionIdAndAssessmentIdAndStudentIdIn(
            eq(SECTION), eq(ASSESSMENT), eq(Set.of(STUDENT1))))
        .thenReturn(List.of(acr(STUDENT1, CLO1, ResultStatus.COMPUTED, true)));

    AssessmentScorePageResponse page = helper.getAssessmentScores(ASSESSMENT, null, 0, 20);

    assertThat(page.getSectionCode()).isEqualTo("TEST101-01");
    assertThat(page.getItemColumns()).hasSize(1);
    assertThat(page.getItemColumns().get(0).getItemCode()).isEqualTo("Q1");
    assertThat(page.getItemColumns().get(0).getCloCode()).isEqualTo("CLO1");
    assertThat(page.getItemColumns().get(0).getMaxScore()).isEqualTo(5.0);
    assertThat(page.getContent()).hasSize(1);
    assertThat(page.getTotalElements()).isEqualTo(1L);
    assertThat(page.getStudentPassed()).containsEntry(STUDENT1, true);
  }

  @Test
  @DisplayName(
      "Bài chưa có điểm nào: vẫn trả sectionCode + itemColumns, content rỗng, studentPassed rỗng, totalElements=0")
  void emptyScores_stillReturnsSectionCodeAndColumns() {
    when(assessmentRepository.findById(ASSESSMENT)).thenReturn(Optional.of(sectionAssessment()));
    when(scoreRepository.findBySectionIdAndAssessmentId(SECTION, ASSESSMENT)).thenReturn(List.of());
    when(sectionRepository.findById(SECTION))
        .thenReturn(Optional.of(CourseSection.builder().id(SECTION).code("TEST101-01").build()));
    when(cloRepository.findAllById(any()))
        .thenReturn(List.of(Clo.builder().id(CLO1).code("CLO1").build()));

    AssessmentScorePageResponse page = helper.getAssessmentScores(ASSESSMENT, null, 0, 20);

    assertThat(page.getContent()).isEmpty();
    assertThat(page.getTotalElements()).isZero();
    assertThat(page.getSectionCode()).isEqualTo("TEST101-01");
    assertThat(page.getItemColumns()).hasSize(1);
    assertThat(page.getCloColumns()).hasSize(1);
    assertThat(page.getCloColumns().get(0).getCloId()).isEqualTo(CLO1);
    assertThat(page.getCloColumns().get(0).getCloCode()).isEqualTo("CLO1");
    assertThat(page.getStudentPassed()).isEmpty();
    assertThat(page.getStudentCloAttainments()).isEmpty();
    verifyNoInteractions(assessmentCloResultRepository);
  }

  @Test
  @DisplayName(
      "studentPassed tổng hợp từ assessment_clo_results: true (đạt hết), false (có CLO rớt), null (thiếu dữ liệu hoặc không có bản ghi)")
  void studentPassed_aggregatesPassFailInsufficientAndMissing() {
    when(assessmentRepository.findById(ASSESSMENT)).thenReturn(Optional.of(sectionAssessment()));
    when(scoreRepository.findBySectionIdAndAssessmentId(SECTION, ASSESSMENT))
        .thenReturn(
            List.of(
                score("s1", STUDENT1, 4.0),
                score("s2", STUDENT2, 2.0),
                score("s3", STUDENT3, 4.0),
                score("s4", STUDENT4, 3.0)));
    when(studentRepository.findAllById(any()))
        .thenReturn(
            List.of(
                student(STUDENT1, "SV-1"),
                student(STUDENT2, "SV-2"),
                student(STUDENT3, "SV-3"),
                student(STUDENT4, "SV-4")));
    stubSectionAndTwoClos();
    when(assessmentCloResultRepository.findBySectionIdAndAssessmentIdAndStudentIdIn(
            eq(SECTION), eq(ASSESSMENT), eq(Set.of(STUDENT1, STUDENT2, STUDENT3, STUDENT4))))
        .thenReturn(
            List.of(
                acr(STUDENT1, CLO1, ResultStatus.COMPUTED, true),
                acr(STUDENT1, CLO2, ResultStatus.COMPUTED, true),
                acr(STUDENT2, CLO1, ResultStatus.COMPUTED, true),
                acr(STUDENT2, CLO2, ResultStatus.COMPUTED, false),
                acr(STUDENT3, CLO1, ResultStatus.COMPUTED, true),
                acr(STUDENT3, CLO2, ResultStatus.INSUFFICIENT_DATA, null)));

    AssessmentScorePageResponse page = helper.getAssessmentScores(ASSESSMENT, null, 0, 20);

    assertThat(page.getStudentPassed()).hasSize(4);
    assertThat(page.getStudentPassed().get(STUDENT1)).isTrue();
    assertThat(page.getStudentPassed().get(STUDENT2)).isFalse();
    assertThat(page.getStudentPassed()).containsKey(STUDENT3);
    assertThat(page.getStudentPassed().get(STUDENT3)).isNull();
    assertThat(page.getStudentPassed()).containsKey(STUDENT4);
    assertThat(page.getStudentPassed().get(STUDENT4)).isNull();
    verify(assessmentCloResultRepository, times(1))
        .findBySectionIdAndAssessmentIdAndStudentIdIn(
            eq(SECTION), eq(ASSESSMENT), eq(Set.of(STUDENT1, STUDENT2, STUDENT3, STUDENT4)));
  }

  @Test
  @DisplayName(
      "studentPassed với phân trang và search chỉ truy vấn batch 1 lần cho đúng sinh viên trên trang hiện tại")
  void studentPassed_respectsPaginationAndSearchWithoutNPlusOne() {
    when(assessmentRepository.findById(ASSESSMENT)).thenReturn(Optional.of(sectionAssessment()));
    when(scoreRepository.findBySectionIdAndAssessmentId(SECTION, ASSESSMENT))
        .thenReturn(
            List.of(
                score("s1", STUDENT1, 4.0),
                score("s2", STUDENT2, 2.0),
                score("s3", STUDENT3, 4.0)));
    when(studentRepository.findAllById(any()))
        .thenReturn(
            List.of(
                student(STUDENT1, "SV-1"), student(STUDENT2, "SV-2"), student(STUDENT3, "SV-3")));
    stubSectionAndClo1();
    when(assessmentCloResultRepository.findBySectionIdAndAssessmentIdAndStudentIdIn(
            eq(SECTION), eq(ASSESSMENT), eq(Set.of(STUDENT1, STUDENT2))))
        .thenReturn(
            List.of(
                acr(STUDENT1, CLO1, ResultStatus.COMPUTED, true),
                acr(STUDENT2, CLO1, ResultStatus.COMPUTED, false)));
    when(assessmentCloResultRepository.findBySectionIdAndAssessmentIdAndStudentIdIn(
            eq(SECTION), eq(ASSESSMENT), eq(Set.of(STUDENT3))))
        .thenReturn(List.of(acr(STUDENT3, CLO1, ResultStatus.INSUFFICIENT_DATA, null)));

    AssessmentScorePageResponse page0 = helper.getAssessmentScores(ASSESSMENT, null, 0, 2);
    assertThat(page0.getStudentPassed()).containsOnlyKeys(STUDENT1, STUDENT2);
    assertThat(page0.getStudentPassed().get(STUDENT1)).isTrue();
    assertThat(page0.getStudentPassed().get(STUDENT2)).isFalse();

    AssessmentScorePageResponse page1 = helper.getAssessmentScores(ASSESSMENT, null, 1, 2);
    assertThat(page1.getStudentPassed()).containsOnlyKeys(STUDENT3);
    assertThat(page1.getStudentPassed().get(STUDENT3)).isNull();

    AssessmentScorePageResponse searched = helper.getAssessmentScores(ASSESSMENT, "SV-3", 0, 20);
    assertThat(searched.getStudentPassed()).containsOnlyKeys(STUDENT3);
    assertThat(searched.getStudentPassed().get(STUDENT3)).isNull();

    verify(assessmentCloResultRepository, times(1))
        .findBySectionIdAndAssessmentIdAndStudentIdIn(
            eq(SECTION), eq(ASSESSMENT), eq(Set.of(STUDENT1, STUDENT2)));
    verify(assessmentCloResultRepository, times(2))
        .findBySectionIdAndAssessmentIdAndStudentIdIn(
            eq(SECTION), eq(ASSESSMENT), eq(Set.of(STUDENT3)));
  }

  @Test
  @DisplayName(
      "US-24/AC-1: Trang nhiều SV và nhiều CLO trả cloColumns đúng thứ tự và studentCloAttainments batch 1 lần")
  void multiStudentMultiClo_returnsCloColumnsAndBatchAttainmentsWithoutNPlusOne() {
    Assessment assessment = multiCloAssessment(true);
    when(assessmentRepository.findById(ASSESSMENT)).thenReturn(Optional.of(assessment));
    when(scoreRepository.findBySectionIdAndAssessmentId(SECTION, ASSESSMENT))
        .thenReturn(
            List.of(
                score("s1-c1", STUDENT1, 4.0, CLO1),
                score("s1-c2", STUDENT1, 3.0, CLO2),
                score("s2-c1", STUDENT2, 2.0, CLO1),
                score("s2-c2", STUDENT2, 4.0, CLO2),
                score("s3-c1", STUDENT3, 5.0, CLO1)));
    when(studentRepository.findAllById(any()))
        .thenReturn(
            List.of(
                student(STUDENT1, "SV-1"), student(STUDENT2, "SV-2"), student(STUDENT3, "SV-3")));
    when(cloRepository.findAllById(any()))
        .thenReturn(
            List.of(
                Clo.builder()
                    .id(CLO1)
                    .code("CLO1")
                    .measurement(CloMeasurement.builder().defaultPassThreshold(0.5).build())
                    .build(),
                Clo.builder()
                    .id(CLO2)
                    .code("CLO2")
                    .measurement(CloMeasurement.builder().defaultPassThreshold(0.6).build())
                    .build()));
    when(sectionRepository.findById(SECTION))
        .thenReturn(Optional.of(CourseSection.builder().id(SECTION).code("TEST101-01").build()));

    when(assessmentCloResultRepository.findBySectionIdAndAssessmentIdAndStudentIdIn(
            eq(SECTION), eq(ASSESSMENT), eq(Set.of(STUDENT1, STUDENT2))))
        .thenReturn(
            List.of(
                acr("res-11", STUDENT1, CLO1, ResultStatus.COMPUTED, 0.8, 0.5, true),
                acr("res-12", STUDENT1, CLO2, ResultStatus.COMPUTED, 0.75, 0.65, true),
                acr("res-21", STUDENT2, CLO1, ResultStatus.COMPUTED, 0.4, 0.5, false),
                acr("res-22", STUDENT2, CLO2, ResultStatus.COMPUTED, 0.8, 0.65, true)));

    AssessmentScorePageResponse page0 = helper.getAssessmentScores(ASSESSMENT, null, 0, 2);

    assertThat(page0.getCloColumns())
        .extracting(
            AssessmentScorePageResponse.CloColumn::getCloId,
            AssessmentScorePageResponse.CloColumn::getCloCode,
            AssessmentScorePageResponse.CloColumn::getPassThreshold)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple(CLO1, "CLO1", 0.5),
            org.assertj.core.groups.Tuple.tuple(CLO2, "CLO2", 0.65));

    assertThat(page0.getStudentCloAttainments()).containsOnlyKeys(STUDENT1, STUDENT2);
    StudentCloAttainmentDto s1c1 = page0.getStudentCloAttainments().get(STUDENT1).get(CLO1);
    assertThat(s1c1.getResultId()).isEqualTo("res-11");
    assertThat(s1c1.getStatus()).isEqualTo(ResultStatus.COMPUTED);
    assertThat(s1c1.getValue()).isEqualTo(0.8);
    assertThat(s1c1.getPassThreshold()).isEqualTo(0.5);
    assertThat(s1c1.getPassed()).isTrue();

    StudentCloAttainmentDto s2c1 = page0.getStudentCloAttainments().get(STUDENT2).get(CLO1);
    assertThat(s2c1.getResultId()).isEqualTo("res-21");
    assertThat(s2c1.getValue()).isEqualTo(0.4);
    assertThat(s2c1.getPassed()).isFalse();

    verify(assessmentCloResultRepository, times(1))
        .findBySectionIdAndAssessmentIdAndStudentIdIn(
            eq(SECTION), eq(ASSESSMENT), eq(Set.of(STUDENT1, STUDENT2)));
  }

  @Test
  @DisplayName(
      "Ca biên: bài chưa có dữ liệu attainment trả studentCloAttainments = {} và không tự điền 0/false")
  void noAttainmentData_returnsEmptyMapAndPreservesCloColumns() {
    when(assessmentRepository.findById(ASSESSMENT)).thenReturn(Optional.of(sectionAssessment()));
    when(scoreRepository.findBySectionIdAndAssessmentId(SECTION, ASSESSMENT))
        .thenReturn(List.of(score("s1", STUDENT1, 4.0)));
    when(studentRepository.findAllById(any())).thenReturn(List.of(student(STUDENT1, "SV-1")));
    when(cloRepository.findAllById(any()))
        .thenReturn(
            List.of(
                Clo.builder()
                    .id(CLO1)
                    .code("CLO1")
                    .measurement(CloMeasurement.builder().defaultPassThreshold(0.55).build())
                    .build()));
    when(sectionRepository.findById(SECTION))
        .thenReturn(Optional.of(CourseSection.builder().id(SECTION).code("TEST101-01").build()));
    when(assessmentCloResultRepository.findBySectionIdAndAssessmentIdAndStudentIdIn(
            eq(SECTION), eq(ASSESSMENT), eq(Set.of(STUDENT1))))
        .thenReturn(List.of());

    AssessmentScorePageResponse page = helper.getAssessmentScores(ASSESSMENT, null, 0, 20);

    assertThat(page.getStudentCloAttainments()).isEmpty();
    assertThat(page.getStudentPassed()).containsEntry(STUDENT1, null);
    assertThat(page.getCloColumns()).hasSize(1);
    assertThat(page.getCloColumns().get(0).getPassThreshold()).isEqualTo(0.55);
  }

  @Test
  @DisplayName(
      "Ca biên: sinh viên INSUFFICIENT_DATA và NOT_APPLICABLE giữ value=null, passed=null và search + phân trang")
  void insufficientAndNotApplicableWithSearchAndPagination() {
    Assessment assessment = multiCloAssessment(false);
    when(assessmentRepository.findById(ASSESSMENT)).thenReturn(Optional.of(assessment));
    when(scoreRepository.findBySectionIdAndAssessmentId(SECTION, ASSESSMENT))
        .thenReturn(
            List.of(
                score("s1-c1", STUDENT1, 4.0, CLO1),
                score("s2-c1", STUDENT2, 3.0, CLO1),
                score("s3-c1", STUDENT3, 2.0, CLO1)));
    when(studentRepository.findAllById(any()))
        .thenReturn(
            List.of(
                student(STUDENT1, "SV-A1"),
                student(STUDENT2, "SV-B1"),
                student(STUDENT3, "SV-B2")));
    stubSectionAndTwoClos();

    when(assessmentCloResultRepository.findBySectionIdAndAssessmentIdAndStudentIdIn(
            eq(SECTION), eq(ASSESSMENT), eq(Set.of(STUDENT3))))
        .thenReturn(
            List.of(
                acr("res-31", STUDENT3, CLO1, ResultStatus.INSUFFICIENT_DATA, null, 0.5, null),
                acr("res-32", STUDENT3, CLO2, ResultStatus.NOT_APPLICABLE, null, 0.6, null)));

    AssessmentScorePageResponse searchedPage1 =
        helper.getAssessmentScores(ASSESSMENT, "SV-B", 1, 1);

    assertThat(searchedPage1.getTotalElements()).isEqualTo(2L);
    assertThat(searchedPage1.getStudentPassed()).containsOnlyKeys(STUDENT3);
    assertThat(searchedPage1.getStudentPassed().get(STUDENT3)).isNull();
    assertThat(searchedPage1.getCloColumns())
        .extracting(AssessmentScorePageResponse.CloColumn::getPassThreshold)
        .containsExactly(0.5, 0.6);

    StudentCloAttainmentDto ins = searchedPage1.getStudentCloAttainments().get(STUDENT3).get(CLO1);
    assertThat(ins.getStatus()).isEqualTo(ResultStatus.INSUFFICIENT_DATA);
    assertThat(ins.getValue()).isNull();
    assertThat(ins.getPassed()).isNull();

    StudentCloAttainmentDto na = searchedPage1.getStudentCloAttainments().get(STUDENT3).get(CLO2);
    assertThat(na.getStatus()).isEqualTo(ResultStatus.NOT_APPLICABLE);
    assertThat(na.getValue()).isNull();
    assertThat(na.getPassed()).isNull();
  }

  @Test
  @DisplayName(
      "Export CSV và XLSX bổ sung cột mức đạt CLO, hiển thị rõ thiếu dữ liệu/không áp dụng và không xuất 0%")
  void exportCsvAndXlsx_includesCloColumnsAndHandlesMissingDataWithoutZeroPercent()
      throws Exception {
    Assessment assessment = multiCloAssessment(true);
    when(assessmentRepository.findById(ASSESSMENT)).thenReturn(Optional.of(assessment));
    when(scoreRepository.findBySectionIdAndAssessmentId(SECTION, ASSESSMENT))
        .thenReturn(
            List.of(
                score("s1-c1", STUDENT1, 4.0, CLO1),
                score("s1-c2", STUDENT1, 3.0, CLO2),
                score("s2-c1", STUDENT2, 2.0, CLO1),
                score("s3-c1", STUDENT3, 1.0, CLO1)));
    when(studentRepository.findAllById(any()))
        .thenReturn(
            List.of(
                student(STUDENT1, "SV-1"), student(STUDENT2, "SV-2"), student(STUDENT3, "SV-3")));
    when(cloRepository.findAllById(any()))
        .thenReturn(
            List.of(
                Clo.builder().id(CLO1).code("CLO1").build(),
                Clo.builder().id(CLO2).code("CLO2").build()));
    when(assessmentCloResultRepository.findBySectionIdAndAssessmentIdAndStudentIdIn(
            eq(SECTION), eq(ASSESSMENT), eq(Set.of(STUDENT1, STUDENT2, STUDENT3))))
        .thenReturn(
            List.of(
                acr("r11", STUDENT1, CLO1, ResultStatus.COMPUTED, 0.8, 0.5, true),
                acr("r12", STUDENT1, CLO2, ResultStatus.COMPUTED, 0.45, 0.65, false),
                acr("r21", STUDENT2, CLO1, ResultStatus.INSUFFICIENT_DATA, null, 0.5, null),
                acr("r22", STUDENT2, CLO2, ResultStatus.NOT_APPLICABLE, null, 0.65, null)));

    AssessmentScoreTemplate csvTemplate = helper.exportAssessmentScores(ASSESSMENT, null);
    List<List<String>> csvRows =
        CsvUtils.parse(new ByteArrayInputStream(csvTemplate.content()), StandardCharsets.UTF_8);

    assertThat(csvRows).hasSize(4);
    assertThat(csvRows.get(0))
        .containsSubsequence("CLO1 (%)", "CLO1 (Kết quả)", "CLO2 (%)", "CLO2 (Kết quả)");
    // SV-1: CLO1 80% Đạt, CLO2 45% Chưa đạt
    assertThat(csvRows.get(1)).endsWith("80%", "Đạt", "45%", "Chưa đạt");
    // SV-2: INSUFFICIENT_DATA -> "-" / "Thiếu dữ liệu"; NOT_APPLICABLE -> "-" / "Không áp dụng"
    assertThat(csvRows.get(2)).endsWith("-", "Thiếu dữ liệu", "-", "Không áp dụng");
    // SV-3: chưa có bản ghi attainment -> "-" / "-" (không xuất 0%)
    assertThat(csvRows.get(3)).endsWith("-", "-", "-", "-");

    ResponseEntity<byte[]> xlsxResponse = ImportTemplateResponses.of(csvTemplate, "xlsx");
    List<List<String>> xlsxRows =
        CsvUtils.parse(
            new ByteArrayInputStream(XlsxCsvConverter.toCsv(xlsxResponse.getBody())),
            StandardCharsets.UTF_8);
    assertThat(xlsxRows).hasSize(4);
    assertThat(xlsxRows.get(0))
        .containsSubsequence("CLO1 (%)", "CLO1 (Kết quả)", "CLO2 (%)", "CLO2 (Kết quả)");
    assertThat(xlsxRows.get(1)).endsWith("80%", "Đạt", "45%", "Chưa đạt");
    assertThat(xlsxRows.get(2)).endsWith("-", "Thiếu dữ liệu", "-", "Không áp dụng");
    assertThat(xlsxRows.get(3)).endsWith("-", "-", "-", "-");

    verify(assessmentCloResultRepository, times(1))
        .findBySectionIdAndAssessmentIdAndStudentIdIn(
            eq(SECTION), eq(ASSESSMENT), eq(Set.of(STUDENT1, STUDENT2, STUDENT3)));
  }

  private Assessment multiCloAssessment(boolean withSummary) {
    Assessment.AssessmentBuilder builder =
        Assessment.builder()
            .id(ASSESSMENT)
            .sectionId(SECTION)
            .code("KT1")
            .scope(AssessmentScope.SECTION)
            .status(AssessmentStatus.SCORE_ENTERED)
            .items(
                List.of(
                    AssessmentItem.builder()
                        .id(ITEM)
                        .code("Q1")
                        .bloomLevel(2)
                        .outcomeMappings(
                            List.of(
                                OutcomeMapping.builder().cloId(CLO1).maxScore(5.0).build(),
                                OutcomeMapping.builder().cloId(CLO2).maxScore(5.0).build()))
                        .build()));
    if (withSummary) {
      builder.attainmentSummary(
          AssessmentAttainmentSummary.builder()
              .byClo(
                  List.of(
                      AssessmentAttainmentSummary.CloAttainment.builder()
                          .cloId(CLO1)
                          .passThreshold(0.5)
                          .build(),
                      AssessmentAttainmentSummary.CloAttainment.builder()
                          .cloId(CLO2)
                          .passThreshold(0.65)
                          .build()))
              .build());
    }
    return builder.build();
  }

  private void stubSectionAndTwoClos() {
    when(cloRepository.findAllById(any()))
        .thenReturn(
            List.of(
                Clo.builder().id(CLO1).code("CLO1").build(),
                Clo.builder().id(CLO2).code("CLO2").build()));
    when(sectionRepository.findById(SECTION))
        .thenReturn(Optional.of(CourseSection.builder().id(SECTION).code("TEST101-01").build()));
  }

  private void stubSectionAndClo1() {
    when(cloRepository.findAllById(any()))
        .thenReturn(List.of(Clo.builder().id(CLO1).code("CLO1").build()));
    when(sectionRepository.findById(SECTION))
        .thenReturn(Optional.of(CourseSection.builder().id(SECTION).code("TEST101-01").build()));
  }

  private Score score(String id, String studentId, double rawScore) {
    return score(id, studentId, rawScore, CLO1);
  }

  private Score score(String id, String studentId, double rawScore, String cloId) {
    return Score.builder()
        .id(id)
        .sectionId(SECTION)
        .assessmentId(ASSESSMENT)
        .itemId(ITEM)
        .cloId(cloId)
        .studentId(studentId)
        .rawScore(rawScore)
        .maxScore(5.0)
        .build();
  }

  private Student student(String id, String code) {
    return Student.builder().id(id).studentCode(code).fullName("Sinh viên " + code).build();
  }

  private AssessmentCloResult acr(
      String studentId, String cloId, ResultStatus status, Boolean passed) {
    return acr("acr-" + studentId + "-" + cloId, studentId, cloId, status, null, null, passed);
  }

  private AssessmentCloResult acr(
      String id,
      String studentId,
      String cloId,
      ResultStatus status,
      Double value,
      Double passThreshold,
      Boolean passed) {
    return AssessmentCloResult.builder()
        .id(id)
        .sectionId(SECTION)
        .assessmentId(ASSESSMENT)
        .studentId(studentId)
        .cloId(cloId)
        .status(status)
        .value(value)
        .passThreshold(passThreshold)
        .passed(passed)
        .build();
  }
}
