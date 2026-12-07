package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AggregateResult;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.CloPiLink;
import com.hcmute.lms.lmsapi.document.Pi;
import com.hcmute.lms.lmsapi.document.Plo;
import com.hcmute.lms.lmsapi.document.StudentResult;
import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.dto.CalculationRunRequest;
import com.hcmute.lms.lmsapi.enums.AggregateScopeType;
import com.hcmute.lms.lmsapi.enums.CalculationScope;
import com.hcmute.lms.lmsapi.enums.ResultInputSourceType;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.enums.ResultStatus;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.repository.CloPiLinkRepository;
import com.hcmute.lms.lmsapi.repository.PiRepository;
import com.hcmute.lms.lmsapi.repository.PloRepository;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.BulkOperations;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

/** Động cơ tính toán Cấp độ 3 (PI) và Cấp độ 4 (PLO) cùng ghi lô kết quả đo lường. */
@Component
@RequiredArgsConstructor
class ProgramOutcomeCalculationEngine {

  private static final int BULK_INSERT_BATCH_SIZE = 2000;

  private final CloPiLinkRepository cloPiLinkRepository;
  private final PiRepository piRepository;
  private final PloRepository ploRepository;
  private final MongoTemplate mongoTemplate;

  void computeProgramLevels(
      CalculationRun run,
      CalculationRunRequest request,
      String programVersionId,
      Set<String> cohortStudentIds,
      List<StudentResult> allSectionCloResults,
      Map<String, Term> termMap,
      CourseCloCalculationEngine.CalculationAccumulator acc) {
    List<Pi> pis = piRepository.findByProgramVersionIdOrderByCodeAsc(programVersionId);
    List<StudentResult> piResults =
        computeLevel3Pi(
            run,
            request,
            programVersionId,
            pis,
            cohortStudentIds,
            allSectionCloResults,
            termMap,
            acc);
    computeLevel4Plo(run, request, programVersionId, pis, cohortStudentIds, piResults, acc);
  }

  <T> void bulkInsertInBatches(List<T> documents, Class<T> entityClass) {
    if (documents == null || documents.isEmpty()) {
      return;
    }
    for (int i = 0; i < documents.size(); i += BULK_INSERT_BATCH_SIZE) {
      int end = Math.min(i + BULK_INSERT_BATCH_SIZE, documents.size());
      mongoTemplate
          .bulkOps(BulkOperations.BulkMode.UNORDERED, entityClass)
          .insert(documents.subList(i, end))
          .execute();
    }
  }

  private List<StudentResult> computeLevel3Pi(
      CalculationRun run,
      CalculationRunRequest request,
      String programVersionId,
      List<Pi> pis,
      Set<String> cohortStudentIds,
      List<StudentResult> allSectionCloResults,
      Map<String, Term> termMap,
      CourseCloCalculationEngine.CalculationAccumulator acc) {
    List<CloPiLink> links = cloPiLinkRepository.findByProgramVersionId(programVersionId);
    if (pis.isEmpty() || links.isEmpty() || cohortStudentIds.isEmpty()) {
      return List.of();
    }

    // Chọn lần học gần nhất (LATEST) cho mỗi cặp (studentId, cloId)
    Map<String, StudentResult> latestCloByStudentAndClo = new HashMap<>();
    for (StudentResult sr : allSectionCloResults) {
      if (sr.getStatus() != ResultStatus.COMPUTED) {
        continue;
      }
      String key = sr.getStudentId() + ":" + sr.getSubjectId();
      StudentResult existing = latestCloByStudentAndClo.get(key);
      if (existing == null || isLaterTerm(sr.getTermId(), existing.getTermId(), termMap)) {
        latestCloByStudentAndClo.put(key, sr);
      }
    }

    Map<String, List<CloPiLink>> linksByPi =
        links.stream().collect(Collectors.groupingBy(CloPiLink::getPiId));
    String cohortLabel = resolveCohortLabel(request);
    AggregateScopeType scopeType =
        request.getScope() == CalculationScope.COHORT
            ? AggregateScopeType.COHORT
            : AggregateScopeType.PROGRAM;

    List<StudentResult> allPiResults = new ArrayList<>();
    for (Pi pi : pis) {
      List<CloPiLink> piLinks = linksByPi.getOrDefault(pi.getId(), List.of());
      if (piLinks.isEmpty()) {
        continue;
      }
      double threshold =
          pi.getPassThreshold() != null
              ? pi.getPassThreshold()
              : CourseCloCalculationEngine.DEFAULT_PASS_THRESHOLD;
      List<StudentResult> batchResults = new ArrayList<>();

      for (String studentId : cohortStudentIds) {
        double weightedSum = 0.0;
        double weightDenom = 0.0;
        List<StudentResult.ResultInput> inputs = new ArrayList<>();

        for (CloPiLink link : piLinks) {
          StudentResult cloRes = latestCloByStudentAndClo.get(studentId + ":" + link.getCloId());
          if (cloRes != null && cloRes.getValue() != null && link.getWeight() > 0) {
            weightedSum += link.getWeight() * cloRes.getValue();
            weightDenom += link.getWeight();
            inputs.add(
                StudentResult.ResultInput.builder()
                    .sourceType(ResultInputSourceType.STUDENT_RESULT)
                    .refId(cloRes.getId())
                    .normalizedValue(cloRes.getValue())
                    .weight(link.getWeight())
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
                  .level(ResultLevel.PI)
                  .subjectId(pi.getId())
                  .sectionId(null)
                  .assessmentId(null)
                  .studentId(studentId)
                  .termId(request.getTermId())
                  .status(ResultStatus.COMPUTED)
                  .value(value)
                  .passThreshold(threshold)
                  .passed(value >= threshold)
                  .completeness(
                      StudentResult.Completeness.builder()
                          .requiredCount(piLinks.size())
                          .availableCount(inputs.size())
                          .ratio((double) inputs.size() / piLinks.size())
                          .build())
                  .inputs(inputs)
                  .programVersionId(programVersionId)
                  .build();
        } else {
          sr =
              CourseCloCalculationEngine.insufficientResult(
                  run.getId(),
                  ResultLevel.PI,
                  pi.getId(),
                  null,
                  null,
                  studentId,
                  request.getTermId(),
                  threshold,
                  piLinks.size(),
                  programVersionId,
                  null);
        }
        batchResults.add(sr);
      }

      acc.studentResults.addAll(batchResults);
      allPiResults.addAll(batchResults);

      AggregateResult agg =
          CourseCloCalculationEngine.buildAggregate(
              run.getId(),
              ResultLevel.PI,
              pi.getId(),
              null,
              null,
              AggregateResult.Scope.builder()
                  .type(scopeType)
                  .refId(programVersionId)
                  .cohort(cohortLabel)
                  .termId(request.getTermId())
                  .build(),
              cohortStudentIds.size(),
              batchResults,
              threshold,
              programVersionId);
      acc.aggregateResults.add(agg);
    }
    return allPiResults;
  }

  private void computeLevel4Plo(
      CalculationRun run,
      CalculationRunRequest request,
      String programVersionId,
      List<Pi> pis,
      Set<String> cohortStudentIds,
      List<StudentResult> piResults,
      CourseCloCalculationEngine.CalculationAccumulator acc) {
    List<Plo> plos = ploRepository.findByProgramVersionIdOrderByCodeAsc(programVersionId);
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

    String cohortLabel = resolveCohortLabel(request);
    AggregateScopeType scopeType =
        request.getScope() == CalculationScope.COHORT
            ? AggregateScopeType.COHORT
            : AggregateScopeType.PROGRAM;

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

      double threshold =
          plo.getPassThreshold() != null
              ? plo.getPassThreshold()
              : CourseCloCalculationEngine.DEFAULT_PASS_THRESHOLD;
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
                  .termId(request.getTermId())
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
                  request.getTermId(),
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
                  .termId(request.getTermId())
                  .build(),
              cohortStudentIds.size(),
              batchResults,
              threshold,
              programVersionId);
      acc.aggregateResults.add(agg);
    }
  }

  private boolean isLaterTerm(
      String candidateTermId, String currentTermId, Map<String, Term> termMap) {
    if (candidateTermId == null) {
      return false;
    }
    if (currentTermId == null) {
      return true;
    }
    Term cand = termMap.get(candidateTermId);
    Term curr = termMap.get(currentTermId);
    if (cand != null
        && curr != null
        && cand.getStartDate() != null
        && curr.getStartDate() != null) {
      return cand.getStartDate().isAfter(curr.getStartDate());
    }
    return candidateTermId.compareTo(currentTermId) > 0;
  }

  private String resolveCohortLabel(CalculationRunRequest request) {
    List<String> cohorts = CalculationServiceImpl.safeList(request.getCohorts());
    return cohorts.isEmpty() ? null : String.join(",", cohorts);
  }
}
