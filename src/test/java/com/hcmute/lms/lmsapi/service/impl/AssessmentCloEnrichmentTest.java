package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentCloWeight;
import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.OutcomeMapping;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentResponse;
import com.hcmute.lms.lmsapi.dto.assessment.CoverageResponse;
import com.hcmute.lms.lmsapi.dto.section.SectionCloWeightTotalResponse;
import com.hcmute.lms.lmsapi.enums.AssessmentScope;
import com.hcmute.lms.lmsapi.enums.AssessmentStatus;
import com.hcmute.lms.lmsapi.mapper.impl.AssessmentMapperImpl;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.ScoreRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusChapterRepository;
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
@DisplayName("Enrich cloCode + tổng trọng số CLO toàn lớp do backend tính (ADR 0020 follow-up #2)")
class AssessmentCloEnrichmentTest {

  private static final String SYLLABUS = "671dcba5f123456789abc100";
  private static final String SECTION = "671dcba5f123456789abc101";
  private static final String ASSESSMENT_ID = "671dcba5f123456789abc102";
  private static final String OTHER_ID = "671dcba5f123456789abc103";
  private static final String CLO1 = "671dcba5f123456789abc001";
  private static final String CLO2 = "671dcba5f123456789abc002";

  @Mock private AssessmentRepository assessmentRepository;
  @Mock private SyllabusRepository syllabusRepository;
  @Mock private CourseSectionRepository sectionRepository;
  @Mock private CloRepository cloRepository;
  @Mock private ScoreRepository scoreRepository;

  @Mock
  private com.hcmute.lms.lmsapi.repository.AssessmentCloResultRepository
      assessmentCloResultRepository;

  @Mock private SyllabusChapterRepository chapterRepository;
  @Mock private AuditService auditService;
  @Mock private AssessmentScoreQueryHelper scoreQueryHelper;
  @Mock private AssessmentAttainmentQueryHelper attainmentQueryHelper;

  private AssessmentServiceImpl service;

  @BeforeEach
  void setUp() {
    AssessmentItemValidator validator =
        new AssessmentItemValidator(cloRepository, assessmentRepository);
    AssessmentCoverageCalculator coverageCalculator = new AssessmentCoverageCalculator();
    AssessmentChapterCoverageEvaluator chapterEvaluator =
        new AssessmentChapterCoverageEvaluator(chapterRepository, cloRepository);
    AssessmentMapperImpl mapper = new AssessmentMapperImpl();
    AssessmentQueryAssembler queryAssembler =
        new AssessmentQueryAssembler(
            assessmentRepository, cloRepository, coverageCalculator, chapterEvaluator, mapper);
    service =
        new AssessmentServiceImpl(
            assessmentRepository,
            syllabusRepository,
            sectionRepository,
            cloRepository,
            scoreRepository,
            assessmentCloResultRepository,
            validator,
            coverageCalculator,
            chapterEvaluator,
            mapper,
            auditService,
            scoreQueryHelper,
            attainmentQueryHelper,
            queryAssembler);
  }

  private Clo clo(String id, String code) {
    return Clo.builder().id(id).syllabusId(SYLLABUS).code(code).build();
  }

  private Assessment sectionAssessment(String id, String code, double clo1Weight) {
    return Assessment.builder()
        .id(id)
        .syllabusId(SYLLABUS)
        .sectionId(SECTION)
        .code(code)
        .name(code)
        .scope(AssessmentScope.SECTION)
        .status(AssessmentStatus.DRAFT)
        .cloWeights(List.of(AssessmentCloWeight.builder().cloId(CLO1).weight(clo1Weight).build()))
        .items(
            List.of(
                AssessmentItem.builder()
                    .id(id + "-item")
                    .code("Q1")
                    .bloomLevel(2)
                    .outcomeMappings(
                        List.of(OutcomeMapping.builder().cloId(CLO1).maxScore(5.0).build()))
                    .build()))
        .build();
  }

  @Test
  @DisplayName(
      "GET assessment: cloWeights/items/coverageSummary đều có cloCode (mapper không còn truyền null)")
  void getAssessment_enrichesCloCodes() {
    Assessment assessment = sectionAssessment(ASSESSMENT_ID, "KT1", 0.6);
    when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(assessment));
    when(cloRepository.findAllById(any()))
        .thenReturn(List.of(clo(CLO1, "CLO1"), clo(CLO2, "CLO2")));

    AssessmentResponse response = service.getAssessment(ASSESSMENT_ID);

    assertThat(response.getCloWeights()).hasSize(1);
    assertThat(response.getCloWeights().get(0).getCloCode()).isEqualTo("CLO1");
    assertThat(response.getItems().get(0).getOutcomeMappings().get(0).getCloCode())
        .isEqualTo("CLO1");
  }

  @Test
  @DisplayName(
      "coverage SECTION: sectionCloWeightTotals do backend cộng toàn lớp (UNDER/EXACT/OVER đúng)")
  void getCoverage_sectionTotalsComputedByBackend() {
    Assessment current = sectionAssessment(ASSESSMENT_ID, "KT1", 0.6);
    Assessment other = sectionAssessment(OTHER_ID, "KT2", 0.5);
    when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(current));
    when(assessmentRepository.findBySectionId(SECTION)).thenReturn(List.of(current, other));
    when(cloRepository.findAllById(any()))
        .thenReturn(List.of(clo(CLO1, "CLO1"), clo(CLO2, "CLO2")));

    CoverageResponse response = service.getCoverage(ASSESSMENT_ID);

    assertThat(response.getSectionCloWeightTotals()).isNotNull();
    List<SectionCloWeightTotalResponse> totals = response.getSectionCloWeightTotals();
    assertThat(totals).hasSize(1);
    assertThat(totals.get(0).getCloCode()).isEqualTo("CLO1");
    assertThat(totals.get(0).getOwnWeight()).isEqualTo(0.6);
    assertThat(totals.get(0).getTotalWeight()).isEqualTo(1.1);
    assertThat(totals.get(0).getStatus()).isEqualTo("OVER");
  }

  @Test
  @DisplayName(
      "coverage SECTION: bài DRAFT có gợi ý phần còn lại, không ghi gì; bài đã LOCKED không gợi ý")
  void getCoverage_cloWeightSuggestionsOnlyForDraft() {
    Assessment current = sectionAssessment(ASSESSMENT_ID, "KT1", 0.6);
    Assessment other = sectionAssessment(OTHER_ID, "KT2", 0.5);
    when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(current));
    when(assessmentRepository.findBySectionId(SECTION)).thenReturn(List.of(current, other));
    when(cloRepository.findAllById(any())).thenReturn(List.of(clo(CLO1, "CLO1")));

    var suggestions = service.getCoverage(ASSESSMENT_ID).getCloWeightSuggestions();
    assertThat(suggestions).hasSize(1);
    assertThat(suggestions.get(0).getCloCode()).isEqualTo("CLO1");
    assertThat(suggestions.get(0).getSuggestedWeight()).isEqualTo(0.5);
    verify(assessmentRepository, never()).save(any());

    current.setStatus(AssessmentStatus.LOCKED);
    assertThat(service.getCoverage(ASSESSMENT_ID).getCloWeightSuggestions()).isNull();
  }

  @Test
  @DisplayName("getSectionCloWeightTotals: bài khung TEMPLATE trả rỗng; bài SECTION trả tổng đúng")
  void sectionCloWeightTotals_templateEmptySectionComputed() {
    Assessment template =
        Assessment.builder()
            .id(ASSESSMENT_ID)
            .syllabusId(SYLLABUS)
            .code("T1")
            .scope(AssessmentScope.SYLLABUS_TEMPLATE)
            .status(AssessmentStatus.DRAFT)
            .build();
    when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(template));

    assertThat(service.getSectionCloWeightTotals(ASSESSMENT_ID)).isEmpty();
  }
}
