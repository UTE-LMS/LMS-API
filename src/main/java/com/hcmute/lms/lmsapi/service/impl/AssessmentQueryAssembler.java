package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentCloWeight;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentResponse;
import com.hcmute.lms.lmsapi.dto.assessment.CoverageResponse;
import com.hcmute.lms.lmsapi.dto.section.SectionCloWeightTotalResponse;
import com.hcmute.lms.lmsapi.enums.AssessmentScope;
import com.hcmute.lms.lmsapi.enums.AssessmentStatus;
import com.hcmute.lms.lmsapi.mapper.AssessmentMapper;
import com.hcmute.lms.lmsapi.mapper.impl.AssessmentMapperImpl;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Helper lắp ghép DTO phản hồi cho {@link AssessmentServiceImpl}: độ phủ CLO/chương, tổng trọng số
 * CLO theo lớp và giải mã {@code cloCode} hàng loạt tránh N+1.
 */
@Component
@RequiredArgsConstructor
class AssessmentQueryAssembler {

  /** Sai số khi coi tổng trọng số một CLO trong lớp là đủ 100%. */
  static final double FULL_WEIGHT_TOLERANCE = 1e-9;

  private final AssessmentRepository assessmentRepository;
  private final CloRepository cloRepository;
  private final AssessmentCoverageCalculator coverageCalculator;
  private final AssessmentChapterCoverageEvaluator chapterCoverageEvaluator;
  private final AssessmentMapper assessmentMapper;

  CoverageResponse buildCoverage(Assessment assessment) {
    var summary = coverageCalculator.compute(assessment.getItems());

    Map<String, String> cloCodes = new HashMap<>();
    cloRepository
        .findAllById(summary.getByClo().stream().map(c -> c.getCloId()).toList())
        .forEach(clo -> cloCodes.put(clo.getId(), clo.getCode()));
    CoverageResponse response = assessmentMapper.toCoverageResponse(summary, cloCodes);
    response.setChapterCoverage(
        chapterCoverageEvaluator.evaluateForItems(
            assessment.getSyllabusId(), assessment.getChapterIds(), assessment.getItems()));
    if (assessment.getScope() == AssessmentScope.SECTION
        && assessment.getSectionId() != null
        && !assessment.getSectionId().isBlank()) {
      List<Assessment> sectionAssessments =
          assessmentRepository.findBySectionId(assessment.getSectionId());
      response.setSectionCloWeightTotals(
          computeSectionCloWeightTotals(assessment, sectionAssessments));
      if (assessment.getStatus() == AssessmentStatus.DRAFT) {
        response.setCloWeightSuggestions(
            CloWeightSuggester.suggest(
                assessment, sectionAssessments, cloCodesById(List.of(assessment))));
      }
    }
    return response;
  }

  List<SectionCloWeightTotalResponse> computeSectionCloWeightTotals(Assessment current) {
    return computeSectionCloWeightTotals(
        current, assessmentRepository.findBySectionId(current.getSectionId()));
  }

  private List<SectionCloWeightTotalResponse> computeSectionCloWeightTotals(
      Assessment current, List<Assessment> sectionAssessments) {
    Map<String, Double> ownByClo = new HashMap<>();
    Map<String, Double> totalByClo = new HashMap<>();
    for (Assessment a : sectionAssessments) {
      if (a.getCloWeights() == null) {
        continue;
      }
      boolean isCurrent = current.getId().equals(a.getId());
      for (AssessmentCloWeight w : a.getCloWeights()) {
        if (w.getCloId() == null || w.getWeight() == null) {
          continue;
        }
        totalByClo.merge(w.getCloId(), w.getWeight(), Double::sum);
        if (isCurrent) {
          ownByClo.merge(w.getCloId(), w.getWeight(), Double::sum);
        }
      }
    }
    boolean currentPresent =
        sectionAssessments.stream().anyMatch(a -> current.getId().equals(a.getId()));
    if (!currentPresent && current.getCloWeights() != null) {
      for (AssessmentCloWeight w : current.getCloWeights()) {
        if (w.getCloId() == null || w.getWeight() == null) {
          continue;
        }
        totalByClo.merge(w.getCloId(), w.getWeight(), Double::sum);
        ownByClo.merge(w.getCloId(), w.getWeight(), Double::sum);
      }
    }

    Map<String, String> cloCodes = new HashMap<>();
    if (!totalByClo.isEmpty()) {
      cloRepository
          .findAllById(new ArrayList<>(totalByClo.keySet()))
          .forEach(clo -> cloCodes.put(clo.getId(), clo.getCode()));
    }

    return totalByClo.entrySet().stream()
        .sorted(Map.Entry.comparingByKey())
        .map(
            e ->
                SectionCloWeightTotalResponse.builder()
                    .cloId(e.getKey())
                    .cloCode(cloCodes.get(e.getKey()))
                    .ownWeight(ownByClo.getOrDefault(e.getKey(), 0.0))
                    .totalWeight(e.getValue())
                    .status(weightStatus(e.getValue()))
                    .build())
        .toList();
  }

  AssessmentResponse toEnrichedResponse(Assessment assessment) {
    return toEnrichedResponse(assessment, cloCodesById(List.of(assessment)));
  }

  List<AssessmentResponse> toEnrichedResponses(List<Assessment> assessments) {
    if (assessments == null || assessments.isEmpty()) {
      return List.of();
    }
    Map<String, String> cloCodesById = cloCodesById(assessments);
    return assessments.stream().map(a -> toEnrichedResponse(a, cloCodesById)).toList();
  }

  private AssessmentResponse toEnrichedResponse(
      Assessment assessment, Map<String, String> cloCodesById) {
    AssessmentResponse response =
        ((AssessmentMapperImpl) assessmentMapper).toResponse(assessment, cloCodesById);
    response.setChapterCoverage(
        chapterCoverageEvaluator.evaluateForItems(
            assessment.getSyllabusId(), assessment.getChapterIds(), assessment.getItems()));
    return response;
  }

  private Map<String, String> cloCodesById(List<Assessment> assessments) {
    Set<String> cloIds = new LinkedHashSet<>();
    for (Assessment assessment : assessments) {
      collectCloIds(assessment, cloIds);
    }
    return cloCodesById(cloIds);
  }

  private void collectCloIds(Assessment assessment, Set<String> cloIds) {
    if (assessment.getCloWeights() != null) {
      assessment
          .getCloWeights()
          .forEach(
              w -> {
                if (w.getCloId() != null) {
                  cloIds.add(w.getCloId());
                }
              });
    }
    if (assessment.getAttainmentSummary() != null
        && assessment.getAttainmentSummary().getByClo() != null) {
      assessment
          .getAttainmentSummary()
          .getByClo()
          .forEach(
              c -> {
                if (c.getCloId() != null) {
                  cloIds.add(c.getCloId());
                }
              });
    }
    if (assessment.getItems() != null) {
      assessment
          .getItems()
          .forEach(
              item -> {
                if (item.getOutcomeMappings() != null) {
                  item.getOutcomeMappings()
                      .forEach(
                          m -> {
                            if (m.getCloId() != null) {
                              cloIds.add(m.getCloId());
                            }
                          });
                }
              });
    }
  }

  private Map<String, String> cloCodesById(Collection<String> cloIds) {
    if (cloIds == null || cloIds.isEmpty()) {
      return Map.of();
    }
    Map<String, String> cloCodesById = new HashMap<>();
    cloRepository.findAllById(cloIds).forEach(clo -> cloCodesById.put(clo.getId(), clo.getCode()));
    return cloCodesById;
  }

  private String weightStatus(double totalWeight) {
    if (Math.abs(totalWeight - 1.0) < FULL_WEIGHT_TOLERANCE) {
      return "EXACT";
    }
    return totalWeight < 1.0 ? "UNDER" : "OVER";
  }
}
