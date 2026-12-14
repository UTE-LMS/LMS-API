package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.OutcomeMapping;
import com.hcmute.lms.lmsapi.document.Score;
import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScorePageResponse;
import com.hcmute.lms.lmsapi.enums.AssessmentScope;
import com.hcmute.lms.lmsapi.enums.AssessmentStatus;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.EnrollmentRepository;
import com.hcmute.lms.lmsapi.repository.ScoreRepository;
import com.hcmute.lms.lmsapi.repository.StudentRepository;
import java.util.List;
import java.util.Optional;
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
  private static final String STUDENT1 = "671dcba5f123456789abc701";

  @Mock private AssessmentRepository assessmentRepository;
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
    when(cloRepository.findAllById(any()))
        .thenReturn(List.of(Clo.builder().id(CLO1).code("CLO1").build()));
    when(sectionRepository.findById(SECTION))
        .thenReturn(Optional.of(CourseSection.builder().id(SECTION).code("TEST101-01").build()));

    AssessmentScorePageResponse page = helper.getAssessmentScores(ASSESSMENT, null, 0, 20);

    assertThat(page.getSectionCode()).isEqualTo("TEST101-01");
    assertThat(page.getItemColumns()).hasSize(1);
    assertThat(page.getItemColumns().get(0).getItemCode()).isEqualTo("Q1");
    assertThat(page.getItemColumns().get(0).getCloCode()).isEqualTo("CLO1");
    assertThat(page.getItemColumns().get(0).getMaxScore()).isEqualTo(5.0);
    assertThat(page.getContent()).hasSize(1);
    assertThat(page.getTotalElements()).isEqualTo(1L);
  }

  @Test
  @DisplayName(
      "Bài chưa có điểm nào: vẫn trả sectionCode + itemColumns, content rỗng, totalElements=0")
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
  }
}
