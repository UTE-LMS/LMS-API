package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AggregateResult;
import com.hcmute.lms.lmsapi.document.ProgramVersion;
import com.hcmute.lms.lmsapi.document.StudentResult;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsQueryRequest;
import com.hcmute.lms.lmsapi.dto.analytics.MatrixMetricCell;
import com.hcmute.lms.lmsapi.enums.ResultStatus;
import com.hcmute.lms.lmsapi.repository.ProgramVersionRepository;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Helper dùng chung cho các chiều phân tích theo khóa tuyển sinh (COHORT, PLO_CATEGORY). */
@Component
@RequiredArgsConstructor
public class CohortAnalyticsSupport {

  private final ProgramVersionRepository programVersionRepository;
  private final AnalyticsMatrixSupport matrixSupport;

  Map<String, String> buildStudentToCohortMap(List<StudentResult> studentResults) {
    if (studentResults == null || studentResults.isEmpty()) {
      return Collections.emptyMap();
    }
    Set<String> studentIds =
        studentResults.stream()
            .map(StudentResult::getStudentId)
            .filter(id -> id != null && !id.isBlank())
            .collect(Collectors.toSet());
    return matrixSupport.buildStudentToCohortMapByIds(studentIds);
  }

  List<String> resolveCohortColumns(
      AnalyticsQueryRequest request,
      String programVersionId,
      List<AggregateResult> aggregates,
      Map<String, String> studentToCohortMap,
      List<String> defaultFallback) {
    List<String> requested = normalizeCohorts(request.getCohorts());
    if (!requested.isEmpty()) {
      return requested;
    }

    List<String> discovered = discoverCohortsFromRun(aggregates, studentToCohortMap);
    if (!discovered.isEmpty()) {
      return discovered;
    }

    if (programVersionId != null && !programVersionId.isBlank()) {
      ProgramVersion pv = programVersionRepository.findById(programVersionId).orElse(null);
      if (pv != null && pv.getApplicableCohort() != null && !pv.getApplicableCohort().isBlank()) {
        return List.of(pv.getApplicableCohort().trim());
      }
    }

    return defaultFallback;
  }

  private List<String> normalizeCohorts(List<String> cohorts) {
    if (cohorts == null || cohorts.isEmpty()) {
      return List.of();
    }
    return cohorts.stream()
        .filter(Objects::nonNull)
        .map(String::trim)
        .filter(s -> !s.isEmpty())
        .distinct()
        .toList();
  }

  private List<String> discoverCohortsFromRun(
      List<AggregateResult> aggregates, Map<String, String> studentToCohortMap) {
    Set<String> discovered = new TreeSet<>();
    if (studentToCohortMap != null) {
      studentToCohortMap.values().stream()
          .filter(c -> c != null && !c.isBlank())
          .map(String::trim)
          .forEach(discovered::add);
    }
    if (aggregates != null) {
      for (AggregateResult agg : aggregates) {
        if (agg.getScope() != null
            && agg.getScope().getCohort() != null
            && !agg.getScope().getCohort().isBlank()) {
          for (String part : agg.getScope().getCohort().split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
              discovered.add(trimmed);
            }
          }
        }
      }
    }
    return new ArrayList<>(discovered);
  }

  MatrixMetricCell summarizeStudentResults(
      List<StudentResult> studentMatches, boolean isOfficial, boolean isStale) {
    if (studentMatches == null || studentMatches.isEmpty()) {
      return MatrixMetricCell.empty(isOfficial, isStale);
    }
    int enrolled = studentMatches.size();
    List<StudentResult> computed =
        studentMatches.stream()
            .filter(sr -> sr.getStatus() == ResultStatus.COMPUTED && sr.getValue() != null)
            .toList();
    int evaluated = computed.size();
    int passed = (int) computed.stream().filter(sr -> Boolean.TRUE.equals(sr.getPassed())).count();
    int failed = Math.max(0, evaluated - passed);
    Double mean =
        evaluated > 0
            ? computed.stream().mapToDouble(StudentResult::getValue).average().orElse(0.0)
            : null;
    return MatrixMetricCell.calculate(enrolled, passed, failed, mean, null, isOfficial, isStale);
  }
}
