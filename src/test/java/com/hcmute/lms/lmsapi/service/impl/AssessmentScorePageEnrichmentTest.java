package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentCloResult;
import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.OutcomeMapping;
import com.hcmute.lms.lmsapi.document.Score;
import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScorePageResponse;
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
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
    assertThat(page.getStudentPassed()).isEmpty();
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
    when(cloRepository.findAllById(any()))
        .thenReturn(
            List.of(
                Clo.builder().id(CLO1).code("CLO1").build(),
                Clo.builder().id(CLO2).code("CLO2").build()));
    when(sectionRepository.findById(SECTION))
        .thenReturn(Optional.of(CourseSection.builder().id(SECTION).code("TEST101-01").build()));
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

  private void stubSectionAndClo1() {
    when(cloRepository.findAllById(any()))
        .thenReturn(List.of(Clo.builder().id(CLO1).code("CLO1").build()));
    when(sectionRepository.findById(SECTION))
        .thenReturn(Optional.of(CourseSection.builder().id(SECTION).code("TEST101-01").build()));
  }

  private Score score(String id, String studentId, double rawScore) {
    return Score.builder()
        .id(id)
        .sectionId(SECTION)
        .assessmentId(ASSESSMENT)
        .itemId(ITEM)
        .cloId(CLO1)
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
    return AssessmentCloResult.builder()
        .sectionId(SECTION)
        .assessmentId(ASSESSMENT)
        .studentId(studentId)
        .cloId(cloId)
        .status(status)
        .passed(passed)
        .build();
  }
}
