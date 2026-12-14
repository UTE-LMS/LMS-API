package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.SyllabusChapter;
import com.hcmute.lms.lmsapi.dto.syllabus.SyllabusChapterResponse;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusChapterRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.service.SyllabusChapterService;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class SyllabusChapterServiceImpl implements SyllabusChapterService {

  private final SyllabusChapterRepository chapterRepository;
  private final SyllabusRepository syllabusRepository;
  private final CloRepository cloRepository;

  @Override
  public List<SyllabusChapterResponse> getChapters(String syllabusId) {
    ObjectIdUtils.requireValid(syllabusId, "syllabusId");
    if (!syllabusRepository.existsById(syllabusId)) {
      throw new ResourceNotFoundException("Đề cương không tồn tại: " + syllabusId);
    }
    List<SyllabusChapter> chapters = chapterRepository.findBySyllabusIdOrderByCodeAsc(syllabusId);
    return toResponses(chapters, cloRepository);
  }

  static List<SyllabusChapterResponse> toResponses(
      List<SyllabusChapter> chapters, CloRepository cloRepository) {
    if (chapters == null || chapters.isEmpty()) {
      return List.of();
    }
    Set<String> allCloIds = new LinkedHashSet<>();
    for (SyllabusChapter chapter : chapters) {
      if (chapter.getCloIds() != null) {
        allCloIds.addAll(chapter.getCloIds());
      }
    }
    Map<String, Clo> cloMap = new HashMap<>();
    if (!allCloIds.isEmpty()) {
      cloRepository.findAllById(allCloIds).forEach(clo -> cloMap.put(clo.getId(), clo));
    }
    return toResponses(chapters, cloMap);
  }

  static List<SyllabusChapterResponse> toResponses(
      List<SyllabusChapter> chapters, Map<String, Clo> cloMap) {
    if (chapters == null || chapters.isEmpty()) {
      return List.of();
    }
    Map<String, Clo> safeCloMap = cloMap != null ? cloMap : Map.of();
    return chapters.stream().map(ch -> toResponse(ch, safeCloMap)).toList();
  }

  private static SyllabusChapterResponse toResponse(
      SyllabusChapter chapter, Map<String, Clo> cloMap) {
    List<String> ids = chapter.getCloIds() != null ? chapter.getCloIds() : List.of();
    List<SyllabusChapterResponse.CloBrief> cloBriefs =
        ids.stream()
            .map(cloMap::get)
            .filter(clo -> clo != null)
            .sorted(Comparator.comparing(Clo::getCode, SyllabusChapterServiceImpl::compareCloCode))
            .map(
                clo ->
                    SyllabusChapterResponse.CloBrief.builder()
                        .id(clo.getId())
                        .code(clo.getCode())
                        .contentOriginal(clo.getContentOriginal())
                        .bloomLevel(clo.getBloomLevel())
                        .build())
            .toList();
    return SyllabusChapterResponse.builder()
        .id(chapter.getId())
        .syllabusId(chapter.getSyllabusId())
        .code(chapter.getCode())
        .title(chapter.getTitle())
        .description(chapter.getDescription())
        .cloIds(cloBriefs.stream().map(SyllabusChapterResponse.CloBrief::getId).toList())
        .clos(cloBriefs)
        .createdAt(chapter.getCreatedAt())
        .updatedAt(chapter.getUpdatedAt())
        .build();
  }

  static int compareCloCode(String a, String b) {
    if (a == null && b == null) {
      return 0;
    }
    if (a == null) {
      return 1;
    }
    if (b == null) {
      return -1;
    }
    int numA = extractNumber(a);
    int numB = extractNumber(b);
    if (numA != numB) {
      return Integer.compare(numA, numB);
    }
    return a.compareTo(b);
  }

  private static int extractNumber(String code) {
    String digits = code.replaceAll("\\D+", "");
    if (digits.isEmpty()) {
      return Integer.MAX_VALUE;
    }
    try {
      return Integer.parseInt(digits);
    } catch (NumberFormatException ex) {
      return Integer.MAX_VALUE;
    }
  }
}
