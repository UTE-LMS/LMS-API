package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentCloResult;
import com.hcmute.lms.lmsapi.document.AssessmentCloWeight;
import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CloMeasurement;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.OutcomeMapping;
import com.hcmute.lms.lmsapi.document.Score;
import com.hcmute.lms.lmsapi.document.StudentResult;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.enums.ResultInputSourceType;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.enums.ResultStatus;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("CourseCloCalculationEngine — Kiểm tra ngưỡng đạt, tính CLO bài kiểm tra và cấp CLO")
class CourseCloCalculationEngineTest {

  private final CourseCloCalculationEngine engine = new CourseCloCalculationEngine();

  @Test
  @DisplayName(
      "Rule 02: CLO thiếu measurement hoặc passThreshold phải ném BusinessRuleViolationException")
  void extractCloThreshold_missingOrInvalid_throws() {
    Clo noMeasurement = Clo.builder().code("CLO1").build();
    assertThatThrownBy(() -> CourseCloCalculationEngine.extractCloThreshold(noMeasurement))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("CLO1");

    Clo zeroThreshold =
        Clo.builder()
            .code("CLO2")
            .measurement(CloMeasurement.builder().defaultPassThreshold(0.0).build())
            .build();
    assertThatThrownBy(() -> CourseCloCalculationEngine.extractCloThreshold(zeroThreshold))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("CLO2");
  }

  @Test
  @DisplayName("Trích xuất đúng passThreshold hợp lệ trong (0, 1]")
  void extractCloThreshold_valid_returnsValue() {
    Clo valid =
        Clo.builder()
            .code("CLO1")
            .measurement(CloMeasurement.builder().defaultPassThreshold(0.65).build())
            .build();
    assertThat(CourseCloCalculationEngine.extractCloThreshold(valid)).isEqualTo(0.65);
  }

  @Test
  @DisplayName(
      "ADR 0024: computeAssessmentCloAttainment tính đúng passed/failed/insufficient và summary")
  void computeAssessmentCloAttainment_calculatesResultsAndSummary() {
    String sectionId = new ObjectId().toHexString();
    String assessmentId = new ObjectId().toHexString();
    String cloId = new ObjectId().toHexString();
    String s1 = new ObjectId().toHexString();
    String s2 = new ObjectId().toHexString();
    String s3 = new ObjectId().toHexString();
    String q1 = new ObjectId().toHexString();
    String q2 = new ObjectId().toHexString();
    Instant now = Instant.parse("2026-12-16T00:00:00Z");

    CourseSection section = CourseSection.builder().id(sectionId).code("SE101-01").build();
    Assessment assessment =
        Assessment.builder()
            .id(assessmentId)
            .code("GK")
            .items(
                List.of(
                    AssessmentItem.builder()
                        .id(q1)
                        .code("Q1")
                        .outcomeMappings(
                            List.of(OutcomeMapping.builder().cloId(cloId).maxScore(4.0).build()))
                        .build(),
                    AssessmentItem.builder()
                        .id(q2)
                        .code("Q2")
                        .outcomeMappings(
                            List.of(OutcomeMapping.builder().cloId(cloId).maxScore(6.0).build()))
                        .build()))
            .build();
    Clo clo =
        Clo.builder()
            .id(cloId)
            .code("CLO1")
            .measurement(CloMeasurement.builder().defaultPassThreshold(0.6).build())
            .build();

    // s1: 3 + 5 = 8/10 = 0.8 >= 0.6 (PASSED); s2: 2 + 2 = 4/10 = 0.4 < 0.6 (FAILED); s3: chưa có
    // điểm (INSUFFICIENT_DATA)
    List<Score> scores =
        List.of(
            Score.builder()
                .id(new ObjectId().toHexString())
                .sectionId(sectionId)
                .assessmentId(assessmentId)
                .itemId(q1)
                .cloId(cloId)
                .studentId(s1)
                .rawScore(3.0)
                .maxScore(4.0)
                .build(),
            Score.builder()
                .id(new ObjectId().toHexString())
                .sectionId(sectionId)
                .assessmentId(assessmentId)
                .itemId(q2)
                .cloId(cloId)
                .studentId(s1)
                .rawScore(5.0)
                .maxScore(6.0)
                .build(),
            Score.builder()
                .id(new ObjectId().toHexString())
                .sectionId(sectionId)
                .assessmentId(assessmentId)
                .itemId(q1)
                .cloId(cloId)
                .studentId(s2)
                .rawScore(2.0)
                .maxScore(4.0)
                .build(),
            Score.builder()
                .id(new ObjectId().toHexString())
                .sectionId(sectionId)
                .assessmentId(assessmentId)
                .itemId(q2)
                .cloId(cloId)
                .studentId(s2)
                .rawScore(2.0)
                .maxScore(6.0)
                .build());

    CourseCloCalculationEngine.AssessmentAttainmentComputeResult result =
        engine.computeAssessmentCloAttainment(
            section, assessment, Map.of(cloId, clo), List.of(s1, s2, s3), scores, now);

    assertThat(result.studentResults()).hasSize(3);
    AssessmentCloResult r1 =
        result.studentResults().stream()
            .filter(r -> s1.equals(r.getStudentId()))
            .findFirst()
            .orElseThrow();
    assertThat(r1.getStatus()).isEqualTo(ResultStatus.COMPUTED);
    assertThat(r1.getValue()).isEqualTo(0.8);
    assertThat(r1.getPassed()).isTrue();
    assertThat(r1.getInputs()).hasSize(2);

    AssessmentCloResult r2 =
        result.studentResults().stream()
            .filter(r -> s2.equals(r.getStudentId()))
            .findFirst()
            .orElseThrow();
    assertThat(r2.getStatus()).isEqualTo(ResultStatus.COMPUTED);
    assertThat(r2.getValue()).isEqualTo(0.4);
    assertThat(r2.getPassed()).isFalse();

    AssessmentCloResult r3 =
        result.studentResults().stream()
            .filter(r -> s3.equals(r.getStudentId()))
            .findFirst()
            .orElseThrow();
    assertThat(r3.getStatus()).isEqualTo(ResultStatus.INSUFFICIENT_DATA);
    assertThat(r3.getValue()).isNull();
    assertThat(r3.getPassed()).isNull();
    assertThat(r3.getInputs()).isEmpty();

    assertThat(result.summary().getCalculatedAt()).isEqualTo(now);
    assertThat(result.summary().getEnrolledCount()).isEqualTo(3);
    assertThat(result.summary().getByClo()).hasSize(1);
    var cloSum = result.summary().getByClo().get(0);
    assertThat(cloSum.getPassed()).isEqualTo(1);
    assertThat(cloSum.getFailed()).isEqualTo(1);
    assertThat(cloSum.getInsufficientData()).isEqualTo(1);
    assertThat(cloSum.getMean()).isCloseTo(0.6, within(1e-9));
    assertThat(cloSum.getPassRate()).isEqualTo(0.5);
    assertThat(cloSum.getPassThreshold()).isEqualTo(0.6);
    assertThat(cloSum.getDataCompleteness()).isEqualTo(2.0 / 3.0);
  }

  @Test
  @DisplayName(
      "ADR 0024: computeLevel2CourseClo tái sử dụng AssessmentCloResult và gán sourceType ASSESSMENT_CLO_RESULT")
  void computeLevel2CourseClo_consumesPrecomputedAssessmentCloResults() {
    String sectionId = new ObjectId().toHexString();
    String syllabusId = new ObjectId().toHexString();
    String runId = new ObjectId().toHexString();
    String pvId = new ObjectId().toHexString();
    String cloId = new ObjectId().toHexString();
    String a1Id = new ObjectId().toHexString();
    String a2Id = new ObjectId().toHexString();
    String s1 = new ObjectId().toHexString();
    String acr1Id = new ObjectId().toHexString();
    String acr2Id = new ObjectId().toHexString();

    CalculationRun run = CalculationRun.builder().id(runId).build();
    CourseSection section = CourseSection.builder().id(sectionId).code("SE101-01").build();
    Syllabus syllabus = Syllabus.builder().id(syllabusId).build();
    Clo clo =
        Clo.builder()
            .id(cloId)
            .code("CLO1")
            .measurement(CloMeasurement.builder().defaultPassThreshold(0.7).build())
            .build();
    List<Assessment> assessments =
        List.of(
            Assessment.builder()
                .id(a1Id)
                .cloWeights(List.of(AssessmentCloWeight.builder().cloId(cloId).weight(0.4).build()))
                .build(),
            Assessment.builder()
                .id(a2Id)
                .cloWeights(List.of(AssessmentCloWeight.builder().cloId(cloId).weight(0.6).build()))
                .build());

    AssessmentCloResult acr1 =
        AssessmentCloResult.builder()
            .id(acr1Id)
            .sectionId(sectionId)
            .assessmentId(a1Id)
            .cloId(cloId)
            .studentId(s1)
            .status(ResultStatus.COMPUTED)
            .value(0.6)
            .passThreshold(0.7)
            .passed(false)
            .build();
    AssessmentCloResult acr2 =
        AssessmentCloResult.builder()
            .id(acr2Id)
            .sectionId(sectionId)
            .assessmentId(a2Id)
            .cloId(cloId)
            .studentId(s1)
            .status(ResultStatus.COMPUTED)
            .value(0.8)
            .passThreshold(0.7)
            .passed(true)
            .build();

    CourseCloCalculationEngine.CalculationAccumulator acc =
        new CourseCloCalculationEngine.CalculationAccumulator();
    // 0.6 * 0.4 + 0.8 * 0.6 = 0.24 + 0.48 = 0.72 >= 0.7 -> PASSED (ví dụ minh họa)
    List<StudentResult> l2 =
        engine.computeLevel2CourseClo(
            run,
            section,
            syllabus,
            pvId,
            List.of(clo),
            assessments,
            List.of(s1),
            Map.of(a1Id + ":" + cloId, Map.of(s1, acr1), a2Id + ":" + cloId, Map.of(s1, acr2)),
            acc);

    assertThat(l2).hasSize(1);
    StudentResult sr = l2.get(0);
    assertThat(sr.getLevel()).isEqualTo(ResultLevel.CLO);
    assertThat(sr.getValue()).isEqualTo(0.72);
    assertThat(sr.getPassed()).isTrue();
    assertThat(sr.getInputs()).hasSize(2);
    assertThat(sr.getInputs().get(0).getSourceType())
        .isEqualTo(ResultInputSourceType.ASSESSMENT_CLO_RESULT);
    assertThat(sr.getInputs().get(0).getRefId()).isEqualTo(acr1Id);
    assertThat(sr.getInputs().get(1).getRefId()).isEqualTo(acr2Id);
  }
}
