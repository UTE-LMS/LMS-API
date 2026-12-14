package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AggregateResult;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.Pi;
import com.hcmute.lms.lmsapi.document.Plo;
import com.hcmute.lms.lmsapi.document.StudentResult;
import com.hcmute.lms.lmsapi.enums.AggregateScopeType;
import com.hcmute.lms.lmsapi.enums.CalculationScope;
import com.hcmute.lms.lmsapi.enums.ResultInputSourceType;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.enums.ResultStatus;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.bson.types.ObjectId;
import org.springframework.stereotype.Component;

/** Động cơ tính toán thuần cho Cấp độ 4 ({@code PLO}) từ kết quả Cấp độ 3 ({@code PI}). */
@Component
class PloCalculationEngine {

  void computeLevel4Plo(
      CalculationRun run,
      CalculationScope scope,
      String termId,
      String cohortLabel,
      String programVersionId,
      List<Pi> pis,
      List<Plo> plos,
      Set<String> cohortStudentIds,
      List<StudentResult> piResults,
      CourseCloCalculationEngine.CalculationAccumulator acc) {
    if (plos.isEmpty() || pis.isEmpty() || cohortStudentIds.isEmpty()) {
      return;
    }

    Map<String, List<Pi>> pisByPlo = pis.stream().collect(Collectors.groupingBy(Pi::getPloId));
    Map<String, StudentResult> piResByStudentAndPi = new HashMap<>();
    for (StudentResult sr : piResults) {
      if (sr.getStatus() == ResultStatus.COMPUTED) {
        piResByStudentAndPi.put(sr.getStudentId() + ":" + sr.getSubjectId(), sr);
      }
    }

    AggregateScopeType scopeType =
        scope == CalculationScope.COHORT ? AggregateScopeType.COHORT : AggregateScopeType.PROGRAM;

    for (Plo plo : plos) {
      List<Pi> childPis = pisByPlo.getOrDefault(plo.getId(), List.of());
      if (childPis.isEmpty()) {
        continue;
      }
      double weightSum =
          childPis.stream().mapToDouble(p -> p.getWeight() != null ? p.getWeight() : 0.0).sum();
      if (Math.abs(weightSum - 1.0) > CourseCloCalculationEngine.WEIGHT_TOLERANCE) {
        throw new BusinessRuleViolationException(
            "Tổng trọng số các PI thuộc PLO "
                + plo.getCode()
                + " phải bằng 1.0 (hiện tại: "
                + weightSum
                + ")");
      }

      double threshold = requireValidThreshold("PLO", plo.getCode(), plo.getPassThreshold());
      List<StudentResult> batchResults = new ArrayList<>();

      for (String studentId : cohortStudentIds) {
        double weightedSum = 0.0;
        double weightDenom = 0.0;
        List<StudentResult.ResultInput> inputs = new ArrayList<>();

        for (Pi pi : childPis) {
          StudentResult piRes = piResByStudentAndPi.get(studentId + ":" + pi.getId());
          double w = pi.getWeight() != null ? pi.getWeight() : 0.0;
          if (piRes != null && piRes.getValue() != null && w > 0) {
            weightedSum += w * piRes.getValue();
            weightDenom += w;
            inputs.add(
                StudentResult.ResultInput.builder()
                    .sourceType(ResultInputSourceType.STUDENT_RESULT)
                    .refId(piRes.getId())
                    .normalizedValue(piRes.getValue())
                    .weight(w)
                    .build());
          }
        }

        StudentResult sr;
        if (weightDenom > 0.0) {
          double value = CourseCloCalculationEngine.clamp01(weightedSum / weightDenom);
          sr =
              StudentResult.builder()
                  .id(new ObjectId().toHexString())
                  .runId(run.getId())
                  .level(ResultLevel.PLO)
                  .subjectId(plo.getId())
                  .sectionId(null)
                  .assessmentId(null)
                  .studentId(studentId)
                  .termId(termId)
                  .status(ResultStatus.COMPUTED)
                  .value(value)
                  .passThreshold(threshold)
                  .passed(value >= threshold)
                  .completeness(
                      StudentResult.Completeness.builder()
                          .requiredCount(childPis.size())
                          .availableCount(inputs.size())
                          .ratio((double) inputs.size() / childPis.size())
                          .build())
                  .inputs(inputs)
                  .programVersionId(programVersionId)
                  .build();
        } else {
          sr =
              CourseCloCalculationEngine.insufficientResult(
                  run.getId(),
                  ResultLevel.PLO,
                  plo.getId(),
                  null,
                  null,
                  studentId,
                  termId,
                  threshold,
                  childPis.size(),
                  programVersionId,
                  null);
        }
        batchResults.add(sr);
      }

      acc.studentResults.addAll(batchResults);

      AggregateResult agg =
          CourseCloCalculationEngine.buildAggregate(
              run.getId(),
              ResultLevel.PLO,
              plo.getId(),
              null,
              null,
              AggregateResult.Scope.builder()
                  .type(scopeType)
                  .refId(programVersionId)
                  .cohort(cohortLabel)
                  .termId(termId)
                  .build(),
              cohortStudentIds.size(),
              batchResults,
              threshold,
              programVersionId);
      acc.aggregateResults.add(agg);
    }
  }

  static double requireValidThreshold(String level, String code, Double threshold) {
    if (threshold == null || threshold <= 0.0 || threshold > 1.0) {
      throw new BusinessRuleViolationException(
          level + " " + code + " chưa có ngưỡng đạt (passThreshold) hợp lệ trong khoảng (0, 1]");
    }
    return threshold;
  }
}
