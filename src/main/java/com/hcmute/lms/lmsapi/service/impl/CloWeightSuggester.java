package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentCloWeight;
import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.OutcomeMapping;
import com.hcmute.lms.lmsapi.dto.assessment.CloWeightSuggestionResponse;
import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Gợi ý trọng số CLO của một bài (ADR 0028). Chỉ suy ra từ quy tắc đã chốt "tổng trọng số các bài
 * trong lớp cho mỗi CLO bằng 1": gợi ý = 1 - tổng của các bài khác. Không suy từ số câu hay số điểm
 * vì đặc tả giao việc phân bổ cho giảng viên.
 */
final class CloWeightSuggester {

  private static final BigDecimal TOLERANCE =
      BigDecimal.valueOf(AssessmentQueryAssembler.FULL_WEIGHT_TOLERANCE);

  private CloWeightSuggester() {}

  static List<CloWeightSuggestionResponse> suggest(
      Assessment current, List<Assessment> sectionAssessments, Map<String, String> cloCodesById) {
    return cloIdsOf(current).stream()
        .map(cloId -> suggestOne(cloId, current, sectionAssessments, cloCodesById.get(cloId)))
        .toList();
  }

  private static CloWeightSuggestionResponse suggestOne(
      String cloId, Assessment current, List<Assessment> sectionAssessments, String cloCode) {
    // BigDecimal để 1 - 0,3 - 0,3 ra đúng 0,4 thay vì 0,39999999999999997
    BigDecimal others = BigDecimal.ZERO;
    for (Assessment other : sectionAssessments) {
      if (current.getId().equals(other.getId())) {
        continue;
      }
      for (AssessmentCloWeight w : CalculationServiceImpl.safeList(other.getCloWeights())) {
        if (cloId.equals(w.getCloId()) && w.getWeight() != null) {
          others = others.add(BigDecimal.valueOf(w.getWeight()));
        }
      }
    }
    BigDecimal remaining = BigDecimal.ONE.subtract(others);
    return CloWeightSuggestionResponse.builder()
        .cloId(cloId)
        .cloCode(cloCode)
        .otherWeight(others.doubleValue())
        .suggestedWeight(remaining.compareTo(TOLERANCE) > 0 ? remaining.doubleValue() : null)
        .build();
  }

  private static Set<String> cloIdsOf(Assessment current) {
    Set<String> cloIds = new LinkedHashSet<>();
    for (AssessmentCloWeight w : CalculationServiceImpl.safeList(current.getCloWeights())) {
      cloIds.add(w.getCloId());
    }
    for (AssessmentItem item : CalculationServiceImpl.safeList(current.getItems())) {
      for (OutcomeMapping mapping : CalculationServiceImpl.safeList(item.getOutcomeMappings())) {
        cloIds.add(mapping.getCloId());
      }
    }
    cloIds.remove(null);
    return cloIds;
  }
}
