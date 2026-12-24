package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentAttainmentSummary;
import com.hcmute.lms.lmsapi.document.AssessmentCloResult;
import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CloMeasurement;
import com.hcmute.lms.lmsapi.document.Enrollment;
import com.hcmute.lms.lmsapi.document.OutcomeMapping;
import com.hcmute.lms.lmsapi.document.Score;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreSummaryResponse;
import com.hcmute.lms.lmsapi.enums.AssessmentScope;
import com.hcmute.lms.lmsapi.enums.AssessmentStatus;
import com.hcmute.lms.lmsapi.enums.EnrollmentStatus;
import com.hcmute.lms.lmsapi.enums.ResultStatus;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.mapper.AssessmentMapper;
import com.hcmute.lms.lmsapi.repository.AssessmentCloResultRepository;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.EnrollmentRepository;
import com.hcmute.lms.lmsapi.repository.ScoreRepository;
import com.hcmute.lms.lmsapi.repository.StudentRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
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
    "AssessmentScoreSummary: thống kê Đạt/Không đạt & Phổ điểm toàn bài (không phân trang)")
class AssessmentScoreSummaryTest {

  private static final String SECTION_ID = "671dcba5f123456789abc101";
  private static final String OTHER_SECTION_ID = "671dcba5f123456789abc199";
  private static final String ASSESSMENT_ID = "671dcba5f123456789abc102";
  private static final String ITEM_1 = "671dcba5f123456789abc201";
  private static final String ITEM_2 = "671dcba5f123456789abc202";
  private static final String CLO_1 = "671dcba5f123456789abc001";
  private static final String CLO_2 = "671dcba5f123456789abc002";

  private static final String SV_1 = "671dcba5f123456789abc701";
  private static final String SV_2 = "671dcba5f123456789abc702";
  private static final String SV_3 = "671dcba5f123456789abc703";
  private static final String SV_4 = "671dcba5f123456789abc704";
  private static final String SV_5 = "671dcba5f123456789abc705";
  private static final String SV_6 = "671dcba5f123456789abc706";
  private static final String SV_7 = "671dcba5f123456789abc707";
  private static final String SV_WITHDRAWN = "671dcba5f123456789abc799";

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

  @Test
  @DisplayName(
      "Ca thường tính tay độc lập: tách riêng insufficientData khỏi failed, không quy đổi unscored thành 0")
  void summary_handCalculatedNormalCase_separatesInsufficientAndUnscored() {
    // Ma trận: Q1->CLO1 (max 5.0), Q2->CLO2 (max 5.0) => maxTotalScore = 10.0
    // 5 SV ENROLLED (SV_WITHDRAWN có điểm cũ nhưng không nằm trong ENROLLED => bỏ qua):
    // SV_1: 4.0 + 4.5 = 8.5 (85%) -> bucket 85-100%; CLO1 true, CLO2 true -> passed
    // SV_2: 3.5 + 3.5 = 7.0 (70%) -> bucket 70-<85%; CLO1 true, CLO2 true -> passed
    // SV_3: 3.0 + 2.5 = 5.5 (55%) -> bucket 55-<70%; CLO1 true, CLO2 false -> failed
    // SV_4: 2.0 + 2.0 = 4.0 (40%) -> bucket 40-<55%; CLO1 false, CLO2 false -> failed
    // SV_5: chưa có điểm, INSUFFICIENT_DATA cho cả 2 CLO -> insufficientData & unscored
    // Kỳ vọng tính tay:
    //   enrolled=5, evaluated=4, passed=2, failed=2, insufficientData=1
    //   passRate=2/4=0.5, passRateOfEnrolled=2/5=0.4
    //   CLO1: evaluated=4, passed=3, failed=1, insufficient=1, passRate=0.75,
    // passRateOfEnrolled=0.6
    //   CLO2: evaluated=4, passed=2, failed=2, insufficient=1, passRate=0.5, passRateOfEnrolled=0.4
    //   scoredCount=4, unscoredCount=1, mean=(8.5+7.0+5.5+4.0)/4=6.25, min=4.0, max=8.5
    //   buckets: [0, 1, 1, 1, 1]
    when(assessmentRepository.findById(ASSESSMENT_ID))
        .thenReturn(Optional.of(twoItemTenPointAssessment()));
    when(enrollmentRepository.findBySectionIdAndStatus(SECTION_ID, EnrollmentStatus.ENROLLED))
        .thenReturn(
            List.of(
                enrolled(SV_1), enrolled(SV_2), enrolled(SV_3), enrolled(SV_4), enrolled(SV_5)));
    stubTwoClos();
    when(assessmentCloResultRepository.findBySectionIdAndAssessmentId(SECTION_ID, ASSESSMENT_ID))
        .thenReturn(
            List.of(
                acr(SV_1, CLO_1, ResultStatus.COMPUTED, 0.8, 0.5, true),
                acr(SV_1, CLO_2, ResultStatus.COMPUTED, 0.9, 0.6, true),
                acr(SV_2, CLO_1, ResultStatus.COMPUTED, 0.7, 0.5, true),
                acr(SV_2, CLO_2, ResultStatus.COMPUTED, 0.7, 0.6, true),
                acr(SV_3, CLO_1, ResultStatus.COMPUTED, 0.6, 0.5, true),
                acr(SV_3, CLO_2, ResultStatus.COMPUTED, 0.5, 0.6, false),
                acr(SV_4, CLO_1, ResultStatus.COMPUTED, 0.4, 0.5, false),
                acr(SV_4, CLO_2, ResultStatus.COMPUTED, 0.4, 0.6, false),
                acr(SV_5, CLO_1, ResultStatus.INSUFFICIENT_DATA, null, 0.5, null),
                acr(SV_5, CLO_2, ResultStatus.INSUFFICIENT_DATA, null, 0.6, null),
                acr(SV_WITHDRAWN, CLO_1, ResultStatus.COMPUTED, 1.0, 0.5, true)));
    when(scoreRepository.findBySectionIdAndAssessmentId(SECTION_ID, ASSESSMENT_ID))
        .thenReturn(
            List.of(
                score(SV_1, ITEM_1, CLO_1, 4.0, 5.0),
                score(SV_1, ITEM_2, CLO_2, 4.5, 5.0),
                score(SV_2, ITEM_1, CLO_1, 3.5, 5.0),
                score(SV_2, ITEM_2, CLO_2, 3.5, 5.0),
                score(SV_3, ITEM_1, CLO_1, 3.0, 5.0),
                score(SV_3, ITEM_2, CLO_2, 2.5, 5.0),
                score(SV_4, ITEM_1, CLO_1, 2.0, 5.0),
                score(SV_4, ITEM_2, CLO_2, 2.0, 5.0),
                score(SV_WITHDRAWN, ITEM_1, CLO_1, 5.0, 5.0)));

    AssessmentScoreSummaryResponse summary = helper.getAssessmentScoreSummary(ASSESSMENT_ID);

    assertThat(summary.getAssessmentId()).isEqualTo(ASSESSMENT_ID);
    assertThat(summary.getSectionId()).isEqualTo(SECTION_ID);

    AssessmentScoreSummaryResponse.PassFailSummary pf = summary.getPassFail();
    assertThat(pf.getEnrolled()).isEqualTo(5L);
    assertThat(pf.getEvaluated()).isEqualTo(4L);
    assertThat(pf.getPassed()).isEqualTo(2L);
    assertThat(pf.getFailed()).isEqualTo(2L);
    assertThat(pf.getInsufficientData()).isEqualTo(1L);
    assertThat(pf.getPassRate()).isCloseTo(0.5, within(1e-9));
    assertThat(pf.getPassRateOfEnrolled()).isCloseTo(0.4, within(1e-9));

    assertThat(pf.getByClo()).hasSize(2);
    AssessmentScoreSummaryResponse.CloPassFailSummary clo1 = pf.getByClo().get(0);
    assertThat(clo1.getCloId()).isEqualTo(CLO_1);
    assertThat(clo1.getCloCode()).isEqualTo("CLO1");
    assertThat(clo1.getPassThreshold()).isCloseTo(0.5, within(1e-9));
    assertThat(clo1.getEvaluated()).isEqualTo(4L);
    assertThat(clo1.getPassed()).isEqualTo(3L);
    assertThat(clo1.getFailed()).isEqualTo(1L);
    assertThat(clo1.getInsufficientData()).isEqualTo(1L);
    assertThat(clo1.getPassRate()).isCloseTo(0.75, within(1e-9));
    assertThat(clo1.getPassRateOfEnrolled()).isCloseTo(0.6, within(1e-9));

    AssessmentScoreSummaryResponse.CloPassFailSummary clo2 = pf.getByClo().get(1);
    assertThat(clo2.getCloId()).isEqualTo(CLO_2);
    assertThat(clo2.getCloCode()).isEqualTo("CLO2");
    assertThat(clo2.getPassThreshold()).isCloseTo(0.6, within(1e-9));
    assertThat(clo2.getEvaluated()).isEqualTo(4L);
    assertThat(clo2.getPassed()).isEqualTo(2L);
    assertThat(clo2.getFailed()).isEqualTo(2L);
    assertThat(clo2.getInsufficientData()).isEqualTo(1L);
    assertThat(clo2.getPassRate()).isCloseTo(0.5, within(1e-9));
    assertThat(clo2.getPassRateOfEnrolled()).isCloseTo(0.4, within(1e-9));

    AssessmentScoreSummaryResponse.ScoreDistributionSummary dist = summary.getScoreDistribution();
    assertThat(dist.getMaxTotalScore()).isCloseTo(10.0, within(1e-9));
    assertThat(dist.getScoredCount()).isEqualTo(4L);
    assertThat(dist.getUnscoredCount()).isEqualTo(1L);
    assertThat(dist.getMean()).isCloseTo(6.25, within(1e-9));
    assertThat(dist.getMin()).isCloseTo(4.0, within(1e-9));
    assertThat(dist.getMax()).isCloseTo(8.5, within(1e-9));
    assertThat(dist.getBuckets())
        .extracting(AssessmentScoreSummaryResponse.ScoreBucket::getCount)
        .containsExactly(0L, 1L, 1L, 1L, 1L);
  }

  @Test
  @DisplayName(
      "Ca biên: bài chưa nhập điểm nhưng có sinh viên ghi danh -> passRate=null, mean/min/max=null")
  void summary_noScoresYet_returnsNullRatesAndDistributionStats() {
    when(assessmentRepository.findById(ASSESSMENT_ID))
        .thenReturn(Optional.of(twoItemTenPointAssessment()));
    when(enrollmentRepository.findBySectionIdAndStatus(SECTION_ID, EnrollmentStatus.ENROLLED))
        .thenReturn(List.of(enrolled(SV_1), enrolled(SV_2), enrolled(SV_3)));
    stubTwoClos();
    when(assessmentCloResultRepository.findBySectionIdAndAssessmentId(SECTION_ID, ASSESSMENT_ID))
        .thenReturn(List.of());
    when(scoreRepository.findBySectionIdAndAssessmentId(SECTION_ID, ASSESSMENT_ID))
        .thenReturn(List.of());

    AssessmentScoreSummaryResponse summary = helper.getAssessmentScoreSummary(ASSESSMENT_ID);

    assertThat(summary.getPassFail().getEnrolled()).isEqualTo(3L);
    assertThat(summary.getPassFail().getEvaluated()).isZero();
    assertThat(summary.getPassFail().getPassed()).isZero();
    assertThat(summary.getPassFail().getFailed()).isZero();
    assertThat(summary.getPassFail().getInsufficientData()).isEqualTo(3L);
    assertThat(summary.getPassFail().getPassRate()).isNull();
    assertThat(summary.getPassFail().getPassRateOfEnrolled()).isCloseTo(0.0, within(1e-9));
    assertThat(summary.getPassFail().getByClo())
        .allSatisfy(
            c -> {
              assertThat(c.getEvaluated()).isZero();
              assertThat(c.getInsufficientData()).isEqualTo(3L);
              assertThat(c.getPassRate()).isNull();
              assertThat(c.getPassRateOfEnrolled()).isCloseTo(0.0, within(1e-9));
            });

    AssessmentScoreSummaryResponse.ScoreDistributionSummary dist = summary.getScoreDistribution();
    assertThat(dist.getMaxTotalScore()).isCloseTo(10.0, within(1e-9));
    assertThat(dist.getScoredCount()).isZero();
    assertThat(dist.getUnscoredCount()).isEqualTo(3L);
    assertThat(dist.getMean()).isNull();
    assertThat(dist.getMin()).isNull();
    assertThat(dist.getMax()).isNull();
    assertThat(dist.getBuckets())
        .extracting(AssessmentScoreSummaryResponse.ScoreBucket::getCount)
        .containsExactly(0L, 0L, 0L, 0L, 0L);
  }

  @Test
  @DisplayName(
      "Ca biên: lớp có enrolled=0 -> cả passRate và passRateOfEnrolled đều null, không query điểm")
  void summary_zeroEnrolled_returnsNullRatesAndSkipsScoreQueries() {
    when(assessmentRepository.findById(ASSESSMENT_ID))
        .thenReturn(Optional.of(twoItemTenPointAssessment()));
    when(enrollmentRepository.findBySectionIdAndStatus(SECTION_ID, EnrollmentStatus.ENROLLED))
        .thenReturn(List.of());
    stubTwoClos();

    AssessmentScoreSummaryResponse summary = helper.getAssessmentScoreSummary(ASSESSMENT_ID);

    assertThat(summary.getPassFail().getEnrolled()).isZero();
    assertThat(summary.getPassFail().getEvaluated()).isZero();
    assertThat(summary.getPassFail().getInsufficientData()).isZero();
    assertThat(summary.getPassFail().getPassRate()).isNull();
    assertThat(summary.getPassFail().getPassRateOfEnrolled()).isNull();
    assertThat(summary.getPassFail().getByClo())
        .allSatisfy(
            c -> {
              assertThat(c.getPassRate()).isNull();
              assertThat(c.getPassRateOfEnrolled()).isNull();
            });

    assertThat(summary.getScoreDistribution().getScoredCount()).isZero();
    assertThat(summary.getScoreDistribution().getUnscoredCount()).isZero();
    assertThat(summary.getScoreDistribution().getMean()).isNull();
    assertThat(summary.getScoreDistribution().getMin()).isNull();
    assertThat(summary.getScoreDistribution().getMax()).isNull();
    verifyNoInteractions(assessmentCloResultRepository, scoreRepository);
  }

  @Test
  @DisplayName(
      "Ca biên: ranh giới chính xác 5 bucket trên thang điểm lẻ 15.0 (0%, <40%, 40%, 55%, 70%, 85%, 100%)")
  void summary_bucketBoundariesOnNonTenScale_classifiedAccurately() {
    // maxTotalScore = 15.0:
    //   SV_1: 0.00  (0.00%)  -> bucket 0 (0 - <40%)
    //   SV_2: 5.99  (39.93%) -> bucket 0 (0 - <40%)
    //   SV_3: 6.00  (40.00%) -> bucket 1 (40 - <55%)
    //   SV_4: 8.25  (55.00%) -> bucket 2 (55 - <70%)
    //   SV_5: 10.50 (70.00%) -> bucket 3 (70 - <85%)
    //   SV_6: 12.75 (85.00%) -> bucket 4 (85 - 100%)
    //   SV_7: 15.00 (100.0%) -> bucket 4 (85 - 100%)
    Assessment fifteenPointAssessment =
        Assessment.builder()
            .id(ASSESSMENT_ID)
            .sectionId(SECTION_ID)
            .code("KT-15")
            .scope(AssessmentScope.SECTION)
            .status(AssessmentStatus.SCORE_ENTERED)
            .items(
                List.of(
                    AssessmentItem.builder()
                        .id(ITEM_1)
                        .code("Q1")
                        .outcomeMappings(
                            List.of(OutcomeMapping.builder().cloId(CLO_1).maxScore(15.0).build()))
                        .build()))
            .build();
    when(assessmentRepository.findById(ASSESSMENT_ID))
        .thenReturn(Optional.of(fifteenPointAssessment));
    when(enrollmentRepository.findBySectionIdAndStatus(SECTION_ID, EnrollmentStatus.ENROLLED))
        .thenReturn(
            List.of(
                enrolled(SV_1),
                enrolled(SV_2),
                enrolled(SV_3),
                enrolled(SV_4),
                enrolled(SV_5),
                enrolled(SV_6),
                enrolled(SV_7)));
    when(cloRepository.findAllById(any()))
        .thenReturn(List.of(Clo.builder().id(CLO_1).code("CLO1").build()));
    when(assessmentCloResultRepository.findBySectionIdAndAssessmentId(SECTION_ID, ASSESSMENT_ID))
        .thenReturn(List.of());
    when(scoreRepository.findBySectionIdAndAssessmentId(SECTION_ID, ASSESSMENT_ID))
        .thenReturn(
            List.of(
                score(SV_1, ITEM_1, CLO_1, 0.00, 15.0),
                score(SV_2, ITEM_1, CLO_1, 5.99, 15.0),
                score(SV_3, ITEM_1, CLO_1, 6.00, 15.0),
                score(SV_4, ITEM_1, CLO_1, 8.25, 15.0),
                score(SV_5, ITEM_1, CLO_1, 10.50, 15.0),
                score(SV_6, ITEM_1, CLO_1, 12.75, 15.0),
                score(SV_7, ITEM_1, CLO_1, 15.00, 15.0)));

    AssessmentScoreSummaryResponse summary =
        helper.getSectionAssessmentScoreSummary(SECTION_ID, ASSESSMENT_ID);

    AssessmentScoreSummaryResponse.ScoreDistributionSummary dist = summary.getScoreDistribution();
    assertThat(dist.getMaxTotalScore()).isCloseTo(15.0, within(1e-9));
    assertThat(dist.getScoredCount()).isEqualTo(7L);
    assertThat(dist.getUnscoredCount()).isZero();
    assertThat(dist.getMin()).isCloseTo(0.0, within(1e-9));
    assertThat(dist.getMax()).isCloseTo(15.0, within(1e-9));
    // mean = (0 + 5.99 + 6.00 + 8.25 + 10.50 + 12.75 + 15.00) / 7 = 58.49 / 7 = 8.3557142857...
    assertThat(dist.getMean()).isCloseTo(58.49 / 7.0, within(1e-9));
    assertThat(dist.getBuckets())
        .extracting(
            AssessmentScoreSummaryResponse.ScoreBucket::getLabel,
            AssessmentScoreSummaryResponse.ScoreBucket::getMinRatio,
            AssessmentScoreSummaryResponse.ScoreBucket::getMaxRatio,
            AssessmentScoreSummaryResponse.ScoreBucket::isInclusiveMax,
            AssessmentScoreSummaryResponse.ScoreBucket::getCount)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple("0 - <40%", 0.0, 0.4, false, 2L),
            org.assertj.core.groups.Tuple.tuple("40 - <55%", 0.4, 0.55, false, 1L),
            org.assertj.core.groups.Tuple.tuple("55 - <70%", 0.55, 0.7, false, 1L),
            org.assertj.core.groups.Tuple.tuple("70 - <85%", 0.7, 0.85, false, 1L),
            org.assertj.core.groups.Tuple.tuple("85 - 100%", 0.85, 1.0, true, 2L));
  }

  @Test
  @DisplayName(
      "Ca biên: sinh viên thiếu dữ liệu từng phần (1 CLO đạt + 1 CLO thiếu) -> insufficientData; 1 CLO rớt + 1 CLO thiếu -> failed")
  void summary_partialInsufficientData_followsResolveStudentPassedLogic() {
    when(assessmentRepository.findById(ASSESSMENT_ID))
        .thenReturn(Optional.of(twoItemTenPointAssessment()));
    when(enrollmentRepository.findBySectionIdAndStatus(SECTION_ID, EnrollmentStatus.ENROLLED))
        .thenReturn(List.of(enrolled(SV_1), enrolled(SV_2), enrolled(SV_3)));
    stubTwoClos();
    when(assessmentCloResultRepository.findBySectionIdAndAssessmentId(SECTION_ID, ASSESSMENT_ID))
        .thenReturn(
            List.of(
                // SV_1: CLO1 đạt, CLO2 INSUFFICIENT_DATA -> tổng thể insufficientData (null)
                acr(SV_1, CLO_1, ResultStatus.COMPUTED, 0.8, 0.5, true),
                acr(SV_1, CLO_2, ResultStatus.INSUFFICIENT_DATA, null, 0.6, null),
                // SV_2: CLO1 rớt, CLO2 NOT_APPLICABLE -> tổng thể failed (false)
                acr(SV_2, CLO_1, ResultStatus.COMPUTED, 0.3, 0.5, false),
                acr(SV_2, CLO_2, ResultStatus.NOT_APPLICABLE, null, 0.6, null)
                // SV_3: chưa có bản ghi attainment nào -> tổng thể insufficientData (null)
                ));
    when(scoreRepository.findBySectionIdAndAssessmentId(SECTION_ID, ASSESSMENT_ID))
        .thenReturn(List.of());

    AssessmentScoreSummaryResponse summary = helper.getAssessmentScoreSummary(ASSESSMENT_ID);

    assertThat(summary.getPassFail().getEnrolled()).isEqualTo(3L);
    assertThat(summary.getPassFail().getEvaluated()).isEqualTo(1L);
    assertThat(summary.getPassFail().getPassed()).isZero();
    assertThat(summary.getPassFail().getFailed()).isEqualTo(1L);
    assertThat(summary.getPassFail().getInsufficientData()).isEqualTo(2L);
    assertThat(summary.getPassFail().getPassRate()).isCloseTo(0.0, within(1e-9));
  }

  @Test
  @DisplayName("Ca biên: bài chưa có ma trận câu hỏi -> maxTotalScore=null, buckets đều 0")
  void summary_withoutMatrix_returnsNullMaxTotalScoreAndZeroBuckets() {
    Assessment noItems =
        Assessment.builder()
            .id(ASSESSMENT_ID)
            .sectionId(SECTION_ID)
            .code("KT-EMPTY")
            .scope(AssessmentScope.SECTION)
            .status(AssessmentStatus.DRAFT)
            .items(List.of())
            .build();
    when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(noItems));
    when(enrollmentRepository.findBySectionIdAndStatus(SECTION_ID, EnrollmentStatus.ENROLLED))
        .thenReturn(List.of(enrolled(SV_1)));
    when(assessmentCloResultRepository.findBySectionIdAndAssessmentId(SECTION_ID, ASSESSMENT_ID))
        .thenReturn(List.of());
    when(scoreRepository.findBySectionIdAndAssessmentId(SECTION_ID, ASSESSMENT_ID))
        .thenReturn(List.of());

    AssessmentScoreSummaryResponse summary = helper.getAssessmentScoreSummary(ASSESSMENT_ID);

    assertThat(summary.getScoreDistribution().getMaxTotalScore()).isNull();
    assertThat(summary.getScoreDistribution().getBuckets())
        .hasSize(5)
        .extracting(AssessmentScoreSummaryResponse.ScoreBucket::getCount)
        .containsOnly(0L);
  }

  @Test
  @DisplayName(
      "Ca âm: bài không tồn tại hoặc không thuộc section -> 404; bài khung template -> 422")
  void summary_notFoundOrWrongSectionOrTemplate_throwsExpectedExceptions() {
    when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> helper.getAssessmentScoreSummary(ASSESSMENT_ID))
        .isInstanceOf(ResourceNotFoundException.class);

    when(assessmentRepository.findById(ASSESSMENT_ID))
        .thenReturn(Optional.of(twoItemTenPointAssessment()));
    assertThatThrownBy(
            () -> helper.getSectionAssessmentScoreSummary(OTHER_SECTION_ID, ASSESSMENT_ID))
        .isInstanceOf(ResourceNotFoundException.class);

    Assessment template =
        Assessment.builder()
            .id(ASSESSMENT_ID)
            .scope(AssessmentScope.SYLLABUS_TEMPLATE)
            .code("TPL1")
            .build();
    when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(template));
    assertThatThrownBy(() -> helper.getAssessmentScoreSummary(ASSESSMENT_ID))
        .isInstanceOf(BusinessRuleViolationException.class);
  }

  @Test
  @DisplayName("AssessmentServiceImpl ủy quyền trực tiếp cả 2 method summary sang helper")
  void serviceImpl_delegatesSummaryCallsToHelper() {
    AssessmentScoreQueryHelper mockHelper = mock(AssessmentScoreQueryHelper.class);
    AssessmentServiceImpl service =
        new AssessmentServiceImpl(
            assessmentRepository,
            mock(SyllabusRepository.class),
            sectionRepository,
            cloRepository,
            scoreRepository,
            assessmentCloResultRepository,
            mock(AssessmentItemValidator.class),
            mock(AssessmentCoverageCalculator.class),
            mock(AssessmentChapterCoverageEvaluator.class),
            mock(AssessmentMapper.class),
            mock(AuditService.class),
            mockHelper,
            mock(AssessmentAttainmentQueryHelper.class),
            mock(AssessmentQueryAssembler.class));
    AssessmentScoreSummaryResponse expected =
        AssessmentScoreSummaryResponse.builder()
            .assessmentId(ASSESSMENT_ID)
            .sectionId(SECTION_ID)
            .build();
    when(mockHelper.getAssessmentScoreSummary(ASSESSMENT_ID)).thenReturn(expected);
    when(mockHelper.getSectionAssessmentScoreSummary(SECTION_ID, ASSESSMENT_ID))
        .thenReturn(expected);

    assertThat(service.getAssessmentScoreSummary(ASSESSMENT_ID)).isSameAs(expected);
    assertThat(service.getSectionAssessmentScoreSummary(SECTION_ID, ASSESSMENT_ID))
        .isSameAs(expected);
    verify(mockHelper).getAssessmentScoreSummary(ASSESSMENT_ID);
    verify(mockHelper).getSectionAssessmentScoreSummary(SECTION_ID, ASSESSMENT_ID);
  }

  private Assessment twoItemTenPointAssessment() {
    return Assessment.builder()
        .id(ASSESSMENT_ID)
        .sectionId(SECTION_ID)
        .code("KT1")
        .scope(AssessmentScope.SECTION)
        .status(AssessmentStatus.SCORE_ENTERED)
        .items(
            List.of(
                AssessmentItem.builder()
                    .id(ITEM_1)
                    .code("Q1")
                    .outcomeMappings(
                        List.of(OutcomeMapping.builder().cloId(CLO_1).maxScore(5.0).build()))
                    .build(),
                AssessmentItem.builder()
                    .id(ITEM_2)
                    .code("Q2")
                    .outcomeMappings(
                        List.of(OutcomeMapping.builder().cloId(CLO_2).maxScore(5.0).build()))
                    .build()))
        .attainmentSummary(
            AssessmentAttainmentSummary.builder()
                .byClo(
                    List.of(
                        AssessmentAttainmentSummary.CloAttainment.builder()
                            .cloId(CLO_1)
                            .passThreshold(0.5)
                            .build(),
                        AssessmentAttainmentSummary.CloAttainment.builder()
                            .cloId(CLO_2)
                            .passThreshold(0.6)
                            .build()))
                .build())
        .build();
  }

  private void stubTwoClos() {
    when(cloRepository.findAllById(any()))
        .thenReturn(
            List.of(
                Clo.builder()
                    .id(CLO_1)
                    .code("CLO1")
                    .measurement(CloMeasurement.builder().defaultPassThreshold(0.5).build())
                    .build(),
                Clo.builder()
                    .id(CLO_2)
                    .code("CLO2")
                    .measurement(CloMeasurement.builder().defaultPassThreshold(0.6).build())
                    .build()));
  }

  private Enrollment enrolled(String studentId) {
    return Enrollment.builder()
        .sectionId(SECTION_ID)
        .studentId(studentId)
        .status(EnrollmentStatus.ENROLLED)
        .build();
  }

  private Score score(
      String studentId, String itemId, String cloId, double rawScore, double maxScore) {
    return Score.builder()
        .sectionId(SECTION_ID)
        .assessmentId(ASSESSMENT_ID)
        .studentId(studentId)
        .itemId(itemId)
        .cloId(cloId)
        .rawScore(rawScore)
        .maxScore(maxScore)
        .build();
  }

  private AssessmentCloResult acr(
      String studentId,
      String cloId,
      ResultStatus status,
      Double value,
      Double passThreshold,
      Boolean passed) {
    return AssessmentCloResult.builder()
        .sectionId(SECTION_ID)
        .assessmentId(ASSESSMENT_ID)
        .studentId(studentId)
        .cloId(cloId)
        .status(status)
        .value(value)
        .passThreshold(passThreshold)
        .passed(passed)
        .build();
  }
}
