package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.OutcomeMapping;
import com.hcmute.lms.lmsapi.document.SyllabusChapter;
import com.hcmute.lms.lmsapi.dto.AssessmentItemDto;
import com.hcmute.lms.lmsapi.dto.ChapterCoverageResponse;
import com.hcmute.lms.lmsapi.dto.OutcomeMappingDto;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusChapterRepository;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Xác thực danh sách chương của bài đánh giá và đối chiếu độ bao phủ CLO theo quy tắc Superset (tập
 * CLO trong bài phải bao hàm tập CLO của các chương đã gắn; nếu thiếu trả cảnh báo, không chặn
 * lưu).
 */
@Component
@RequiredArgsConstructor
public class AssessmentChapterCoverageEvaluator {

  private final SyllabusChapterRepository chapterRepository;
  private final CloRepository cloRepository;

  public List<String> validateChapterIds(String syllabusId, List<String> rawChapterIds) {
    if (rawChapterIds == null || rawChapterIds.isEmpty()) {
      return new ArrayList<>();
    }
    Set<String> unique = new LinkedHashSet<>();
    for (String id : rawChapterIds) {
      if (id == null || id.isBlank()) {
        continue;
      }
      String trimmed = id.trim();
      ObjectIdUtils.requireValid(trimmed, "chapterId");
      if (!unique.add(trimmed)) {
        throw new BusinessRuleViolationException(
            "Chương [" + trimmed + "] bị khai báo trùng trong bài đánh giá");
      }
    }
    if (unique.isEmpty()) {
      return new ArrayList<>();
    }
    Map<String, SyllabusChapter> found =
        chapterRepository.findAllById(unique).stream()
            .collect(Collectors.toMap(SyllabusChapter::getId, Function.identity()));
    for (String chapterId : unique) {
      SyllabusChapter chapter = found.get(chapterId);
      if (chapter == null) {
        throw new BusinessRuleViolationException("Chương không tồn tại: " + chapterId);
      }
      if (!syllabusId.equals(chapter.getSyllabusId())) {
        throw new BusinessRuleViolationException(
            "Chương [" + chapter.getCode() + "] không thuộc đề cương của bài đánh giá");
      }
    }
    return new ArrayList<>(unique);
  }

  public ChapterCoverageResponse evaluateForItems(
      String syllabusId, List<String> chapterIds, List<AssessmentItem> items) {
    Set<String> actualCloIds = new LinkedHashSet<>();
    if (items != null) {
      for (AssessmentItem item : items) {
        if (item.getOutcomeMappings() != null) {
          for (OutcomeMapping mapping : item.getOutcomeMappings()) {
            if (mapping.getCloId() != null) {
              actualCloIds.add(mapping.getCloId());
            }
          }
        }
      }
    }
    return evaluate(syllabusId, chapterIds, actualCloIds);
  }

  public ChapterCoverageResponse evaluateForItemDtos(
      String syllabusId, List<String> chapterIds, List<AssessmentItemDto> items) {
    Set<String> actualCloIds = new LinkedHashSet<>();
    if (items != null) {
      for (AssessmentItemDto item : items) {
        if (item.getOutcomeMappings() != null) {
          for (OutcomeMappingDto mapping : item.getOutcomeMappings()) {
            if (mapping.getCloId() != null) {
              actualCloIds.add(mapping.getCloId());
            }
          }
        }
      }
    }
    return evaluate(syllabusId, chapterIds, actualCloIds);
  }

  public ChapterCoverageResponse evaluate(
      String syllabusId, List<String> chapterIds, Set<String> actualCloIds) {
    if (chapterIds == null || chapterIds.isEmpty()) {
      return ChapterCoverageResponse.builder()
          .chapters(List.of())
          .requiredCloIds(List.of())
          .requiredCloCodes(List.of())
          .coveredCloIds(List.of())
          .coveredCloCodes(List.of())
          .missingCloIds(List.of())
          .missingCloCodes(List.of())
          .covered(true)
          .warnings(List.of())
          .build();
    }

    Map<String, SyllabusChapter> chapterById = new HashMap<>();
    chapterRepository
        .findAllById(chapterIds)
        .forEach(
            ch -> {
              if (syllabusId.equals(ch.getSyllabusId())) {
                chapterById.put(ch.getId(), ch);
              }
            });

    List<SyllabusChapter> orderedChapters =
        chapterIds.stream()
            .map(chapterById::get)
            .filter(ch -> ch != null)
            .sorted(
                Comparator.comparing(
                        SyllabusChapter::getOrderIndex, Comparator.nullsLast(Integer::compareTo))
                    .thenComparing(
                        SyllabusChapter::getCode, Comparator.nullsLast(String::compareTo)))
            .toList();

    Map<String, Clo> cloMap = loadCloMap(syllabusId, orderedChapters);
    List<String> warnings = new ArrayList<>();
    Set<String> requiredCloIdSet = new LinkedHashSet<>();
    List<ChapterCoverageResponse.ChapterBrief> chapterBriefs = new ArrayList<>();

    for (SyllabusChapter chapter : orderedChapters) {
      List<Clo> chapterClos =
          (chapter.getCloIds() == null ? List.<String>of() : chapter.getCloIds())
              .stream()
                  .map(cloMap::get)
                  .filter(c -> c != null)
                  .sorted(
                      Comparator.comparing(
                          Clo::getCode, SyllabusChapterServiceImpl::compareCloCode))
                  .toList();
      if (chapterClos.isEmpty()) {
        warnings.add(
            String.format(
                "Chương [%s - %s] chưa được gán CLO nào trong đề cương.",
                chapter.getCode(), chapter.getTitle()));
      }
      chapterClos.forEach(c -> requiredCloIdSet.add(c.getId()));
      chapterBriefs.add(
          ChapterCoverageResponse.ChapterBrief.builder()
              .id(chapter.getId())
              .code(chapter.getCode())
              .title(chapter.getTitle())
              .cloIds(chapterClos.stream().map(Clo::getId).toList())
              .cloCodes(chapterClos.stream().map(Clo::getCode).toList())
              .build());
    }

    List<Clo> sortedRequiredClos =
        requiredCloIdSet.stream()
            .map(cloMap::get)
            .filter(c -> c != null)
            .sorted(Comparator.comparing(Clo::getCode, SyllabusChapterServiceImpl::compareCloCode))
            .toList();

    List<String> requiredIds = new ArrayList<>();
    List<String> requiredCodes = new ArrayList<>();
    List<String> coveredIds = new ArrayList<>();
    List<String> coveredCodes = new ArrayList<>();
    List<String> missingIds = new ArrayList<>();
    List<String> missingCodes = new ArrayList<>();

    for (Clo clo : sortedRequiredClos) {
      requiredIds.add(clo.getId());
      requiredCodes.add(clo.getCode());
      if (actualCloIds.contains(clo.getId())) {
        coveredIds.add(clo.getId());
        coveredCodes.add(clo.getCode());
      } else {
        missingIds.add(clo.getId());
        missingCodes.add(clo.getCode());
      }
    }

    if (!missingCodes.isEmpty()) {
      String chapterLabel =
          orderedChapters.stream().map(SyllabusChapter::getCode).collect(Collectors.joining(", "));
      warnings.add(
          String.format(
              "Bài đánh giá gắn với chương [%s] nhưng chưa bao phủ các CLO: %s.",
              chapterLabel, String.join(", ", missingCodes)));
    }

    return ChapterCoverageResponse.builder()
        .chapters(chapterBriefs)
        .requiredCloIds(requiredIds)
        .requiredCloCodes(requiredCodes)
        .coveredCloIds(coveredIds)
        .coveredCloCodes(coveredCodes)
        .missingCloIds(missingIds)
        .missingCloCodes(missingCodes)
        .covered(missingIds.isEmpty())
        .warnings(warnings)
        .build();
  }

  private Map<String, Clo> loadCloMap(String syllabusId, Collection<SyllabusChapter> chapters) {
    Set<String> cloIds = new LinkedHashSet<>();
    for (SyllabusChapter chapter : chapters) {
      if (chapter.getCloIds() != null) {
        cloIds.addAll(chapter.getCloIds());
      }
    }
    if (cloIds.isEmpty()) {
      return Map.of();
    }
    Map<String, Clo> map = new HashMap<>();
    cloRepository
        .findAllById(cloIds)
        .forEach(
            clo -> {
              if (syllabusId.equals(clo.getSyllabusId())) {
                map.put(clo.getId(), clo);
              }
            });
    return map;
  }
}
