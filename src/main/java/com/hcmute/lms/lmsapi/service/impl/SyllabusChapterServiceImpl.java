package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.document.SyllabusChapter;
import com.hcmute.lms.lmsapi.dto.SyllabusChapterRequest;
import com.hcmute.lms.lmsapi.dto.SyllabusChapterResponse;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.SyllabusStatus;
import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ErrorCode;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusChapterRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.service.SyllabusChapterService;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class SyllabusChapterServiceImpl implements SyllabusChapterService {

  private final SyllabusChapterRepository chapterRepository;
  private final SyllabusRepository syllabusRepository;
  private final CloRepository cloRepository;
  private final AssessmentRepository assessmentRepository;

  @Autowired(required = false)
  private AuditService auditService;

  @Override
  public List<SyllabusChapterResponse> getChapters(String syllabusId) {
    requireSyllabus(syllabusId);
    List<SyllabusChapter> chapters =
        chapterRepository.findBySyllabusIdOrderByOrderIndexAscCodeAsc(syllabusId);
    return toResponses(chapters);
  }

  @Override
  public SyllabusChapterResponse createChapter(String syllabusId, SyllabusChapterRequest request) {
    Syllabus syllabus = requireSyllabus(syllabusId);
    requireSyllabusEditable(syllabus);

    String code = request.getCode().trim();
    if (chapterRepository.existsBySyllabusIdAndCode(syllabusId, code)) {
      throw duplicateCode(code, syllabusId);
    }

    List<String> cloIds = validateCloIds(syllabusId, request.getCloIds());
    int orderIndex = resolveOrderIndex(syllabusId, request.getOrderIndex());

    SyllabusChapter chapter =
        SyllabusChapter.builder()
            .syllabusId(syllabusId)
            .code(code)
            .title(request.getTitle().trim())
            .description(normalizeOptional(request.getDescription()))
            .orderIndex(orderIndex)
            .cloIds(cloIds)
            .build();
    try {
      SyllabusChapter saved = chapterRepository.save(chapter);
      log.info(
          "Tạo chương id=[{}] mã [{}] cho đề cương id=[{}]",
          saved.getId(),
          saved.getCode(),
          syllabusId);
      AuditLogHelper.record(
          auditService, AuditAction.CREATE, "syllabus_chapters", saved.getId(), null, saved, null);
      return toResponses(List.of(saved)).get(0);
    } catch (DuplicateKeyException ex) {
      throw duplicateCode(code, syllabusId);
    }
  }

  @Override
  public SyllabusChapterResponse updateChapter(
      String syllabusId, String chapterId, SyllabusChapterRequest request) {
    Syllabus syllabus = requireSyllabus(syllabusId);
    requireSyllabusEditable(syllabus);
    SyllabusChapter chapter = requireChapterInSyllabus(syllabusId, chapterId);

    String newCode = request.getCode().trim();
    if (!newCode.equals(chapter.getCode())
        && chapterRepository.existsBySyllabusIdAndCode(syllabusId, newCode)) {
      throw duplicateCode(newCode, syllabusId);
    }

    List<String> cloIds = validateCloIds(syllabusId, request.getCloIds());
    chapter.setCode(newCode);
    chapter.setTitle(request.getTitle().trim());
    chapter.setDescription(normalizeOptional(request.getDescription()));
    if (request.getOrderIndex() != null) {
      chapter.setOrderIndex(request.getOrderIndex());
    }
    chapter.setCloIds(cloIds);

    try {
      SyllabusChapter saved = chapterRepository.save(chapter);
      log.info(
          "Cập nhật chương id=[{}] mã [{}] của đề cương id=[{}]",
          saved.getId(),
          saved.getCode(),
          syllabusId);
      AuditLogHelper.record(
          auditService, AuditAction.UPDATE, "syllabus_chapters", saved.getId(), null, saved, null);
      return toResponses(List.of(saved)).get(0);
    } catch (DuplicateKeyException ex) {
      throw duplicateCode(newCode, syllabusId);
    }
  }

  @Override
  public void deleteChapter(String syllabusId, String chapterId) {
    Syllabus syllabus = requireSyllabus(syllabusId);
    requireSyllabusEditable(syllabus);
    SyllabusChapter chapter = requireChapterInSyllabus(syllabusId, chapterId);

    if (assessmentRepository.existsByChapterIdsContaining(chapterId)) {
      throw new AppException(
          ErrorCode.CONFLICT,
          HttpStatus.CONFLICT,
          String.format(
              "Không thể xóa chương [%s] vì đang được bài đánh giá tham chiếu", chapter.getCode()));
    }

    chapterRepository.delete(chapter);
    log.info(
        "Xóa chương id=[{}] mã [{}] khỏi đề cương id=[{}]",
        chapter.getId(),
        chapter.getCode(),
        syllabusId);
    AuditLogHelper.record(
        auditService,
        AuditAction.DELETE,
        "syllabus_chapters",
        chapter.getId(),
        chapter,
        null,
        null);
  }

  private List<SyllabusChapterResponse> toResponses(List<SyllabusChapter> chapters) {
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
    return chapters.stream().map(ch -> toResponse(ch, cloMap)).toList();
  }

  private SyllabusChapterResponse toResponse(SyllabusChapter chapter, Map<String, Clo> cloMap) {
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
        .orderIndex(chapter.getOrderIndex())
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

  private int resolveOrderIndex(String syllabusId, Integer requested) {
    if (requested != null) {
      return requested;
    }
    List<SyllabusChapter> existing =
        chapterRepository.findBySyllabusIdOrderByOrderIndexAscCodeAsc(syllabusId);
    int max =
        existing.stream()
            .map(SyllabusChapter::getOrderIndex)
            .filter(v -> v != null)
            .max(Integer::compareTo)
            .orElse(0);
    return max + 1;
  }

  private List<String> validateCloIds(String syllabusId, List<String> rawCloIds) {
    if (rawCloIds == null || rawCloIds.isEmpty()) {
      return new ArrayList<>();
    }
    Set<String> unique = new LinkedHashSet<>();
    for (String id : rawCloIds) {
      if (id == null || id.isBlank()) {
        continue;
      }
      String trimmed = id.trim();
      ObjectIdUtils.requireValid(trimmed, "cloId");
      if (!unique.add(trimmed)) {
        throw new BusinessRuleViolationException(
            "CLO [" + trimmed + "] bị khai báo trùng trong chương");
      }
    }
    if (unique.isEmpty()) {
      return new ArrayList<>();
    }
    Map<String, Clo> found =
        cloRepository.findAllById(unique).stream()
            .collect(Collectors.toMap(Clo::getId, Function.identity()));
    for (String cloId : unique) {
      Clo clo = found.get(cloId);
      if (clo == null) {
        throw new BusinessRuleViolationException("CLO không tồn tại: " + cloId);
      }
      if (!syllabusId.equals(clo.getSyllabusId())) {
        throw new BusinessRuleViolationException(
            "CLO [" + clo.getCode() + "] không thuộc đề cương này");
      }
    }
    return new ArrayList<>(unique);
  }

  private Syllabus requireSyllabus(String syllabusId) {
    ObjectIdUtils.requireValid(syllabusId, "syllabusId");
    return syllabusRepository
        .findById(syllabusId)
        .orElseThrow(() -> new ResourceNotFoundException("Đề cương không tồn tại: " + syllabusId));
  }

  private void requireSyllabusEditable(Syllabus syllabus) {
    if (syllabus.getStatus() == SyllabusStatus.ARCHIVED) {
      throw new BusinessRuleViolationException(
          "Không thể chỉnh sửa chương khi đề cương đã ở trạng thái lưu trữ (ARCHIVED)");
    }
  }

  private SyllabusChapter requireChapterInSyllabus(String syllabusId, String chapterId) {
    ObjectIdUtils.requireValid(chapterId, "chapterId");
    SyllabusChapter chapter =
        chapterRepository
            .findById(chapterId)
            .orElseThrow(() -> new ResourceNotFoundException("Chương không tồn tại: " + chapterId));
    if (!syllabusId.equals(chapter.getSyllabusId())) {
      throw new ResourceNotFoundException(
          "Chương [" + chapterId + "] không thuộc đề cương [" + syllabusId + "]");
    }
    return chapter;
  }

  private String normalizeOptional(String value) {
    if (value == null) {
      return null;
    }
    String trimmed = value.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }

  private AppException duplicateCode(String code, String syllabusId) {
    return new AppException(
        ErrorCode.CONFLICT,
        HttpStatus.CONFLICT,
        String.format("Mã chương [%s] đã tồn tại trong đề cương id=[%s]", code, syllabusId));
  }
}
