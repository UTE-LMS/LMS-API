package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AggregateResult;
import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentAttainmentSummary;
import com.hcmute.lms.lmsapi.document.AssessmentCloResult;
import com.hcmute.lms.lmsapi.document.AssessmentCloWeight;
import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.OutcomeMapping;
import com.hcmute.lms.lmsapi.document.Score;
import com.hcmute.lms.lmsapi.document.StudentResult;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.enums.AggregateScopeType;
import com.hcmute.lms.lmsapi.enums.ResultInputSourceType;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.enums.ResultStatus;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bson.types.ObjectId;
import org.springframework.stereotype.Component;

/** Động cơ tính toán thuần cho mức đạt CLO bài kiểm tra và Cấp độ CLO toàn học phần (ADR 0024). */
@Component
class CourseCloCalculationEngine {

  static final double WEIGHT_TOLERANCE = 1e-4;

  /**
   * Tính kết quả đạt từng CLO cho một bài kiểm tra (lưu vào {@code assessment_clo_results}) kèm tóm
   * tắt nhúng vào {@code assessments.attainmentSummary}.
   */
  AssessmentAttainmentComputeResult computeAssessmentCloAttainment(
      CourseSection section,
      Assessment assessment,
      Map<String, Clo> cloMap,
      List<String> studentIds,
      List<Score> assessmentScores,
      Instant calculatedAt) {
    Map<String, List<Score>> scoresByCloStudent = new HashMap<>();
    for (Score sc : assessmentScores) {
      if (sc.getCloId() != null && sc.getStudentId() != null) {
        scoresByCloStudent
            .computeIfAbsent(sc.getCloId() + ":" + sc.getStudentId(), k -> new ArrayList<>())
            .add(sc);
      }
    }

    Map<String, Double> cloMaxTotal = new LinkedHashMap<>();
    for (AssessmentItem item : CalculationServiceImpl.safeList(assessment.getItems())) {
      for (OutcomeMapping mapping : CalculationServiceImpl.safeList(item.getOutcomeMappings())) {
        cloMaxTotal.merge(mapping.getCloId(), mapping.getMaxScore(), Double::sum);
      }
    }

    List<AssessmentCloResult> results = new ArrayList<>();
    List<AssessmentAttainmentSummary.CloAttainment> byClo = new ArrayList<>();

    for (Map.Entry<String, Double> entry : cloMaxTotal.entrySet()) {
      String cloId = entry.getKey();
      double maxTotal = entry.getValue();
      Clo clo = cloMap.get(cloId);
      if (clo == null || maxTotal <= 0.0) {
        continue;
      }
      double threshold = extractCloThreshold(clo);
      List<AssessmentCloResult> cloResults = new ArrayList<>(studentIds.size());

      int passedCount = 0;
      int computedCount = 0;
      double sumValues = 0.0;

      for (String studentId : studentIds) {
        List<Score> matchedScores =
            scoresByCloStudent.getOrDefault(cloId + ":" + studentId, List.of());

        AssessmentCloResult acr;
        if (!matchedScores.isEmpty()) {
          double sumScore = matchedScores.stream().mapToDouble(Score::getRawScore).sum();
          double value = clamp01(sumScore / maxTotal);
          boolean passed = ThresholdComparison.meetsThreshold(value, threshold);
          List<AssessmentCloResult.ScoreInput> inputs =
              matchedScores.stream()
                  .map(
                      sc ->
                          AssessmentCloResult.ScoreInput.builder()
                              .refId(sc.getId())
                              .normalizedValue(
                                  sc.getMaxScore() != null && sc.getMaxScore() > 0
                                      ? clamp01(sc.getRawScore() / sc.getMaxScore())
                                      : 0.0)
                              .weight(sc.getMaxScore())
                              .build())
                  .toList();
          acr =
              AssessmentCloResult.builder()
                  .id(new ObjectId().toHexString())
                  .sectionId(section.getId())
                  .assessmentId(assessment.getId())
                  .cloId(cloId)
                  .studentId(studentId)
                  .status(ResultStatus.COMPUTED)
                  .value(value)
                  .passThreshold(threshold)
                  .passed(passed)
                  .inputs(inputs)
                  .build();
          computedCount++;
          sumValues += value;
          if (passed) {
            passedCount++;
          }
        } else {
          acr =
              AssessmentCloResult.builder()
                  .id(new ObjectId().toHexString())
                  .sectionId(section.getId())
                  .assessmentId(assessment.getId())
                  .cloId(cloId)
                  .studentId(studentId)
                  .status(ResultStatus.INSUFFICIENT_DATA)
                  .value(null)
                  .passThreshold(threshold)
                  .passed(null)
                  .inputs(List.of())
                  .build();
        }
        cloResults.add(acr);
      }

      results.addAll(cloResults);
      int enrolled = studentIds.size();
      int failedCount = computedCount - passedCount;
      int insufficientCount = enrolled - computedCount;
      Double mean = computedCount == 0 ? null : sumValues / computedCount;
      Double passRate = computedCount == 0 ? null : (double) passedCount / computedCount;
      double dataCompleteness = enrolled > 0 ? (double) computedCount / enrolled : 0.0;

      byClo.add(
          AssessmentAttainmentSummary.CloAttainment.builder()
              .cloId(cloId)
              .passed(passedCount)
              .failed(failedCount)
              .insufficientData(insufficientCount)
              .mean(mean)
              .passRate(passRate)
              .passThreshold(threshold)
              .dataCompleteness(dataCompleteness)
              .build());
    }

    AssessmentAttainmentSummary summary =
        AssessmentAttainmentSummary.builder()
            .calculatedAt(calculatedAt)
            .enrolledCount(studentIds.size())
            .byClo(byClo)
            .build();
    return new AssessmentAttainmentComputeResult(results, summary);
  }

  List<StudentResult> computeLevel2CourseClo(
      CalculationRun run,
      CourseSection section,
      Syllabus syllabus,
      String programVersionId,
      List<Clo> clos,
      List<Assessment> assessments,
      List<String> studentIds,
      Map<String, Map<String, AssessmentCloResult>> level1ByAssessmentClo,
      CalculationAccumulator acc) {
    List<StudentResult> allLevel2 = new ArrayList<>();

    for (Clo clo : clos) {
      List<AssessmentWeightPair> contributing = new ArrayList<>();
      for (Assessment assessment : assessments) {
        for (AssessmentCloWeight w : CalculationServiceImpl.safeList(assessment.getCloWeights())) {
          if (clo.getId().equals(w.getCloId()) && w.getWeight() > 0) {
            contributing.add(new AssessmentWeightPair(assessment.getId(), w.getWeight()));
          }
        }
      }
      if (contributing.isEmpty()) {
        continue;
      }

      double weightSum = contributing.stream().mapToDouble(AssessmentWeightPair::weight).sum();
      if (Math.abs(weightSum - 1.0) > WEIGHT_TOLERANCE) {
        throw new BusinessRuleViolationException(
            "Tổng trọng số các bài đánh giá cho CLO "
                + clo.getCode()
                + " ở lớp "
                + section.getCode()
                + " phải bằng 1.0 (hiện tại: "
                + weightSum
                + ")");
      }

      double threshold = extractCloThreshold(clo);
      List<StudentResult> batchResults = new ArrayList<>();

      for (String studentId : studentIds) {
        boolean allComputed = true;
        double weightedValue = 0.0;
        int availableCount = 0;
        List<StudentResult.ResultInput> inputs = new ArrayList<>();

        for (AssessmentWeightPair pair : contributing) {
          Map<String, AssessmentCloResult> byStudent =
              level1ByAssessmentClo.getOrDefault(pair.assessmentId() + ":" + clo.getId(), Map.of());
          AssessmentCloResult l1 = byStudent.get(studentId);
          if (l1 != null && l1.getStatus() == ResultStatus.COMPUTED && l1.getValue() != null) {
            weightedValue += pair.weight() * l1.getValue();
            availableCount++;
            inputs.add(
                StudentResult.ResultInput.builder()
                    .sourceType(ResultInputSourceType.ASSESSMENT_CLO_RESULT)
                    .refId(l1.getId())
                    .normalizedValue(l1.getValue())
                    .weight(pair.weight())
                    .build());
          } else {
            allComputed = false;
          }
        }

        StudentResult sr;
        if (allComputed) {
          double value = clamp01(weightedValue);
          sr =
              StudentResult.builder()
                  .id(new ObjectId().toHexString())
                  .runId(run.getId())
                  .level(ResultLevel.CLO)
                  .subjectId(clo.getId())
                  .sectionId(section.getId())
                  .assessmentId(null)
                  .studentId(studentId)
                  .termId(section.getTermId())
                  .status(ResultStatus.COMPUTED)
                  .value(value)
                  .passThreshold(threshold)
                  .passed(ThresholdComparison.meetsThreshold(value, threshold))
                  .completeness(
                      StudentResult.Completeness.builder()
                          .requiredCount(contributing.size())
                          .availableCount(availableCount)
                          .ratio(1.0)
                          .build())
                  .inputs(inputs)
                  .programVersionId(programVersionId)
                  .syllabusId(syllabus.getId())
                  .build();
        } else {
          sr =
              insufficientResult(
                  run.getId(),
                  ResultLevel.CLO,
                  clo.getId(),
                  section.getId(),
                  null,
                  studentId,
                  section.getTermId(),
                  threshold,
                  contributing.size(),
                  programVersionId,
                  syllabus.getId());
        }
        batchResults.add(sr);
      }

      acc.studentResults.addAll(batchResults);
      allLevel2.addAll(batchResults);

      AggregateResult agg =
          buildAggregate(
              run.getId(),
              ResultLevel.CLO,
              clo.getId(),
              section.getId(),
              null,
              AggregateResult.Scope.builder()
                  .type(AggregateScopeType.SECTION)
                  .refId(section.getId())
                  .termId(section.getTermId())
                  .build(),
              studentIds.size(),
              batchResults,
              threshold,
              programVersionId);
      acc.aggregateResults.add(agg);
    }
    return allLevel2;
  }

  static AggregateResult buildAggregate(
      String runId,
      ResultLevel level,
      String subjectId,
      String sectionId,
      String assessmentId,
      AggregateResult.Scope scope,
      int enrolledCount,
      List<StudentResult> studentResults,
      double threshold,
      String programVersionId) {
    List<StudentResult> computed =
        studentResults.stream()
            .filter(r -> r.getStatus() == ResultStatus.COMPUTED && r.getValue() != null)
            .toList();
    int passed = (int) computed.stream().filter(r -> Boolean.TRUE.equals(r.getPassed())).count();
    int failed = computed.size() - passed;
    Double mean =
        computed.isEmpty()
            ? null
            : computed.stream().mapToDouble(StudentResult::getValue).average().orElse(0.0);
    Double passRate = computed.isEmpty() ? null : (double) passed / computed.size();
    double dataCompleteness = enrolledCount > 0 ? (double) computed.size() / enrolledCount : 0.0;

    return AggregateResult.builder()
        .id(new ObjectId().toHexString())
        .runId(runId)
        .level(level)
        .subjectId(subjectId)
        .sectionId(sectionId)
        .assessmentId(assessmentId)
        .scope(scope)
        .counts(
            AggregateResult.Counts.builder()
                .enrolled(enrolledCount)
                .passed(passed)
                .failed(failed)
                .build())
        .mean(mean)
        .passRate(passRate)
        .passThreshold(threshold)
        .dataCompleteness(dataCompleteness)
        .programVersionId(programVersionId)
        .build();
  }

  static StudentResult insufficientResult(
      String runId,
      ResultLevel level,
      String subjectId,
      String sectionId,
      String assessmentId,
      String studentId,
      String termId,
      double threshold,
      int requiredCount,
      String programVersionId,
      String syllabusId) {
    return StudentResult.builder()
        .id(new ObjectId().toHexString())
        .runId(runId)
        .level(level)
        .subjectId(subjectId)
        .sectionId(sectionId)
        .assessmentId(assessmentId)
        .studentId(studentId)
        .termId(termId)
        .status(ResultStatus.INSUFFICIENT_DATA)
        .value(null)
        .passThreshold(threshold)
        .passed(null)
        .completeness(
            StudentResult.Completeness.builder()
                .requiredCount(requiredCount)
                .availableCount(0)
                .ratio(0.0)
                .build())
        .inputs(List.of())
        .programVersionId(programVersionId)
        .syllabusId(syllabusId)
        .build();
  }

  static double extractCloThreshold(Clo clo) {
    Double threshold =
        clo != null && clo.getMeasurement() != null
            ? clo.getMeasurement().getDefaultPassThreshold()
            : null;
    if (threshold == null || threshold <= 0.0 || threshold > 1.0) {
      String code = clo != null ? clo.getCode() : "unknown";
      throw new BusinessRuleViolationException(
          "CLO " + code + " chưa có ngưỡng đạt (passThreshold) hợp lệ trong khoảng (0, 1]");
    }
    return threshold;
  }

  static double clamp01(double value) {
    return Math.max(0.0, Math.min(1.0, value));
  }

  record AssessmentAttainmentComputeResult(
      List<AssessmentCloResult> studentResults, AssessmentAttainmentSummary summary) {}

  private record AssessmentWeightPair(String assessmentId, double weight) {}

  static final class CalculationAccumulator {
    final List<StudentResult> studentResults = new ArrayList<>();
    final List<AggregateResult> aggregateResults = new ArrayList<>();
  }
}
