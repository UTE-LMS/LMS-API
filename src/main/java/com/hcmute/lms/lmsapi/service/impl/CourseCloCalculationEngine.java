package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AggregateResult;
import com.hcmute.lms.lmsapi.document.Assessment;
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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bson.types.ObjectId;
import org.springframework.stereotype.Component;

/** Động cơ tính toán thuần cho Cấp độ 1 (ASSESSMENT_CLO) và Cấp độ 2 (CLO toàn học phần). */
@Component
class CourseCloCalculationEngine {

  static final double WEIGHT_TOLERANCE = 1e-4;

  Map<String, Map<String, StudentResult>> computeLevel1AssessmentClo(
      CalculationRun run,
      CourseSection section,
      Syllabus syllabus,
      String programVersionId,
      Map<String, Clo> cloMap,
      List<Assessment> assessments,
      List<String> studentIds,
      List<Score> sectionScores,
      CalculationAccumulator acc) {
    Map<String, Map<String, StudentResult>> level1Map = new HashMap<>();
    Map<String, List<Score>> scoresByKey = new HashMap<>();
    for (Score sc : sectionScores) {
      if (sc.getAssessmentId() != null && sc.getCloId() != null && sc.getStudentId() != null) {
        scoresByKey
            .computeIfAbsent(
                sc.getAssessmentId() + ":" + sc.getCloId() + ":" + sc.getStudentId(),
                k -> new ArrayList<>())
            .add(sc);
      }
    }

    for (Assessment assessment : assessments) {
      Map<String, Double> cloMaxTotal = new LinkedHashMap<>();
      Map<String, Integer> cloItemCount = new LinkedHashMap<>();
      for (AssessmentItem item : CalculationServiceImpl.safeList(assessment.getItems())) {
        for (OutcomeMapping mapping : CalculationServiceImpl.safeList(item.getOutcomeMappings())) {
          cloMaxTotal.merge(mapping.getCloId(), mapping.getMaxScore(), Double::sum);
          cloItemCount.merge(mapping.getCloId(), 1, Integer::sum);
        }
      }

      for (Map.Entry<String, Double> entry : cloMaxTotal.entrySet()) {
        String cloId = entry.getKey();
        double maxTotal = entry.getValue();
        Clo clo = cloMap.get(cloId);
        if (clo == null || maxTotal <= 0.0) {
          continue;
        }
        double threshold = extractCloThreshold(clo);
        int requiredItems = cloItemCount.getOrDefault(cloId, 0);

        List<StudentResult> batchResults = new ArrayList<>();
        Map<String, StudentResult> byStudent = new HashMap<>();

        for (String studentId : studentIds) {
          List<Score> matchedScores =
              scoresByKey.getOrDefault(
                  assessment.getId() + ":" + cloId + ":" + studentId, List.of());

          StudentResult sr;
          if (!matchedScores.isEmpty()) {
            double sumScore = matchedScores.stream().mapToDouble(Score::getRawScore).sum();
            double value = clamp01(sumScore / maxTotal);
            List<StudentResult.ResultInput> inputs =
                matchedScores.stream()
                    .map(
                        sc ->
                            StudentResult.ResultInput.builder()
                                .sourceType(ResultInputSourceType.SCORE)
                                .refId(sc.getId())
                                .normalizedValue(
                                    sc.getMaxScore() != null && sc.getMaxScore() > 0
                                        ? clamp01(sc.getRawScore() / sc.getMaxScore())
                                        : 0.0)
                                .weight(sc.getMaxScore())
                                .build())
                    .toList();
            sr =
                StudentResult.builder()
                    .id(new ObjectId().toHexString())
                    .runId(run.getId())
                    .level(ResultLevel.ASSESSMENT_CLO)
                    .subjectId(cloId)
                    .sectionId(section.getId())
                    .assessmentId(assessment.getId())
                    .studentId(studentId)
                    .termId(section.getTermId())
                    .status(ResultStatus.COMPUTED)
                    .value(value)
                    .passThreshold(threshold)
                    .passed(value >= threshold)
                    .completeness(
                        StudentResult.Completeness.builder()
                            .requiredCount(requiredItems)
                            .availableCount(matchedScores.size())
                            .ratio(
                                requiredItems > 0
                                    ? Math.min(1.0, (double) matchedScores.size() / requiredItems)
                                    : 1.0)
                            .build())
                    .inputs(inputs)
                    .programVersionId(programVersionId)
                    .syllabusId(syllabus.getId())
                    .build();
          } else {
            sr =
                insufficientResult(
                    run.getId(),
                    ResultLevel.ASSESSMENT_CLO,
                    cloId,
                    section.getId(),
                    assessment.getId(),
                    studentId,
                    section.getTermId(),
                    threshold,
                    requiredItems,
                    programVersionId,
                    syllabus.getId());
          }
          batchResults.add(sr);
        }

        acc.studentResults.addAll(batchResults);
        for (StudentResult sr : batchResults) {
          byStudent.put(sr.getStudentId(), sr);
        }
        level1Map.put(assessment.getId() + ":" + cloId, byStudent);

        AggregateResult agg =
            buildAggregate(
                run.getId(),
                ResultLevel.ASSESSMENT_CLO,
                cloId,
                section.getId(),
                assessment.getId(),
                AggregateResult.Scope.builder()
                    .type(AggregateScopeType.ASSESSMENT)
                    .refId(assessment.getId())
                    .termId(section.getTermId())
                    .build(),
                studentIds.size(),
                batchResults,
                threshold,
                programVersionId);
        acc.aggregateResults.add(agg);
      }
    }
    return level1Map;
  }

  List<StudentResult> computeLevel2CourseClo(
      CalculationRun run,
      CourseSection section,
      Syllabus syllabus,
      String programVersionId,
      List<Clo> clos,
      List<Assessment> assessments,
      List<String> studentIds,
      Map<String, Map<String, StudentResult>> level1ByAssessmentClo,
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
          Map<String, StudentResult> byStudent =
              level1ByAssessmentClo.getOrDefault(pair.assessmentId() + ":" + clo.getId(), Map.of());
          StudentResult l1 = byStudent.get(studentId);
          if (l1 != null && l1.getStatus() == ResultStatus.COMPUTED && l1.getValue() != null) {
            weightedValue += pair.weight() * l1.getValue();
            availableCount++;
            inputs.add(
                StudentResult.ResultInput.builder()
                    .sourceType(ResultInputSourceType.STUDENT_RESULT)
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
                  .passed(value >= threshold)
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

  private record AssessmentWeightPair(String assessmentId, double weight) {}

  static final class CalculationAccumulator {
    final List<StudentResult> studentResults = new ArrayList<>();
    final List<AggregateResult> aggregateResults = new ArrayList<>();
  }
}
