package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.document.SyllabusChapter;
import com.hcmute.lms.lmsapi.dto.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.SyllabusChapterImportResponse;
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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
public class SyllabusChapterServiceImpl implements SyllabusChapterService {

  private static final Pattern CHAPTER_CODE_PATTERN = Pattern.compile("^[A-Za-z0-9._-]{1,40}$");
  private static final int MAX_TITLE_LENGTH = 255;
  private static final int MAX_DESCRIPTION_LENGTH = 1000;

  private final SyllabusChapterRepository chapterRepository;
  private final SyllabusRepository syllabusRepository;
  private final CloRepository cloRepository;
  private final AssessmentRepository assessmentRepository;

  @Autowired(required = false)
  private AuditService auditService;

  @Override
  public List<SyllabusChapterResponse> getChapters(String syllabusId) {
    requireSyllabus(syllabusId);
    List<SyllabusChapter> chapters = chapterRepository.findBySyllabusIdOrderByCodeAsc(syllabusId);
    return toResponses(chapters);
  }

  @Override
  public AssessmentScoreTemplate generateImportTemplateCsv(String syllabusId) {
    requireSyllabus(syllabusId);
    List<Clo> clos =
        cloRepository.findBySyllabusIdOrderByCodeAsc(syllabusId).stream()
            .sorted(Comparator.comparing(Clo::getCode, SyllabusChapterServiceImpl::compareCloCode))
            .toList();

    String firstClo = clos.isEmpty() ? "CLO1" : clos.get(0).getCode();
    String secondClo = clos.size() > 1 ? clos.get(1).getCode() : firstClo;
    String secondCloPair = secondClo.equals(firstClo) ? firstClo : firstClo + ";" + secondClo;

    StringBuilder sb = new StringBuilder();
    sb.append('\uFEFF');
    sb.append("code,title,description,cloCodes\r\n");
    sb.append("CH1,Chương 1: Tổng quan,Giới thiệu các khái niệm nền tảng,")
        .append(firstClo)
        .append("\r\n");
    sb.append("CH2,Chương 2: Ứng dụng và phân tích,Nội dung thực hành và bài tập,")
        .append(secondCloPair)
        .append("\r\n");

    return new AssessmentScoreTemplate(
        "syllabus-chapters-template.csv", sb.toString().getBytes(StandardCharsets.UTF_8));
  }

  @Override
  public SyllabusChapterImportResponse importChapters(String syllabusId, MultipartFile file) {
    Syllabus syllabus = requireSyllabus(syllabusId);
    requireSyllabusEditable(syllabus);

    CsvTextParser.ParsedCsv parsed = CsvTextParser.read(file);
    Map<String, Integer> headerIndex = parsed.headerIndex();
    CsvTextParser.requireColumns(headerIndex, "code", "title");

    boolean hasDescriptionCol = headerIndex.containsKey("description");
    boolean hasCloCodesCol = headerIndex.containsKey("clocodes");

    List<SyllabusChapter> existingChapters =
        chapterRepository.findBySyllabusIdOrderByCodeAsc(syllabusId);
    Map<String, SyllabusChapter> existingByUpperCode = new LinkedHashMap<>();
    for (SyllabusChapter existing : existingChapters) {
      if (existing.getCode() != null) {
        existingByUpperCode.put(existing.getCode().trim().toUpperCase(Locale.ROOT), existing);
      }
    }

    Map<String, Clo> cloByUpperCode = new LinkedHashMap<>();
    for (Clo clo : cloRepository.findBySyllabusIdOrderByCodeAsc(syllabusId)) {
      if (clo.getCode() != null && !clo.getCode().isBlank()) {
        cloByUpperCode.put(clo.getCode().trim().toUpperCase(Locale.ROOT), clo);
      }
    }

    Set<String> seenCodesInFile = new LinkedHashSet<>();
    List<SyllabusChapter> toSave = new ArrayList<>();
    List<String> warnings = new ArrayList<>();
    int importedCount = 0;
    int updatedCount = 0;

    for (int i = 0; i < parsed.rows().size(); i++) {
      int rowNum = i + 2;
      List<String> row = parsed.rows().get(i);

      String code = CsvTextParser.cell(headerIndex, row, "code");
      if (code.isEmpty() || !CHAPTER_CODE_PATTERN.matcher(code).matches()) {
        throw new BusinessRuleViolationException(
            "Dòng "
                + rowNum
                + ": mã chương không hợp lệ (chỉ gồm chữ cái, số, dấu chấm, gạch ngang, gạch dưới, 1-40 ký tự): '"
                + code
                + "'");
      }
      String upperCode = code.toUpperCase(Locale.ROOT);
      if (!seenCodesInFile.add(upperCode)) {
        throw new BusinessRuleViolationException(
            "Dòng " + rowNum + ": mã chương [" + code + "] bị trùng trong tệp");
      }

      String title = CsvTextParser.cell(headerIndex, row, "title");
      if (title.isEmpty()) {
        throw new BusinessRuleViolationException(
            "Dòng " + rowNum + ": tên chương không được để trống");
      }
      if (title.length() > MAX_TITLE_LENGTH) {
        throw new BusinessRuleViolationException(
            "Dòng " + rowNum + ": tên chương tối đa " + MAX_TITLE_LENGTH + " ký tự");
      }

      String description = null;
      if (hasDescriptionCol) {
        description = normalizeOptional(CsvTextParser.cell(headerIndex, row, "description"));
        if (description != null && description.length() > MAX_DESCRIPTION_LENGTH) {
          throw new BusinessRuleViolationException(
              "Dòng " + rowNum + ": mô tả chương tối đa " + MAX_DESCRIPTION_LENGTH + " ký tự");
        }
      }

      List<String> cloIds =
          hasCloCodesCol
              ? resolveCloIdsFromCodes(
                  CsvTextParser.cell(headerIndex, row, "cloCodes"), cloByUpperCode, rowNum)
              : new ArrayList<>();

      SyllabusChapter existing = existingByUpperCode.get(upperCode);
      if (existing != null) {
        existing.setCode(code);
        existing.setTitle(title);
        if (hasDescriptionCol) {
          existing.setDescription(description);
        }
        if (hasCloCodesCol) {
          existing.setCloIds(cloIds);
        }
        if (existing.getCloIds() == null || existing.getCloIds().isEmpty()) {
          warnings.add("Dòng " + rowNum + ": Chương [" + code + "] chưa được gán CLO nào.");
        }
        toSave.add(existing);
        updatedCount++;
      } else {
        SyllabusChapter chapter =
            SyllabusChapter.builder()
                .syllabusId(syllabusId)
                .code(code)
                .title(title)
                .description(description)
                .cloIds(cloIds)
                .build();
        if (cloIds.isEmpty()) {
          warnings.add("Dòng " + rowNum + ": Chương [" + code + "] chưa được gán CLO nào.");
        }
        toSave.add(chapter);
        importedCount++;
      }
    }

    try {
      chapterRepository.saveAll(toSave);
    } catch (DuplicateKeyException ex) {
      throw new AppException(
          ErrorCode.CONFLICT,
          HttpStatus.CONFLICT,
          "Xung đột mã chương khi import vào đề cương id=[" + syllabusId + "]");
    }

    log.info(
        "Import chương cho đề cương id=[{}]: tổng {} dòng, thêm mới {}, cập nhật {}",
        syllabusId,
        parsed.rows().size(),
        importedCount,
        updatedCount);
    AuditLogHelper.record(
        auditService,
        AuditAction.IMPORT,
        "syllabus_chapters",
        syllabusId,
        null,
        Map.of("importedCount", importedCount, "updatedCount", updatedCount),
        "Import chương đề cương từ tệp CSV/XLSX");

    List<SyllabusChapter> refreshed = chapterRepository.findBySyllabusIdOrderByCodeAsc(syllabusId);
    return SyllabusChapterImportResponse.builder()
        .syllabusId(syllabusId)
        .totalRows(parsed.rows().size())
        .importedCount(importedCount)
        .updatedCount(updatedCount)
        .warnings(warnings)
        .chapters(toResponses(refreshed))
        .build();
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

  private List<String> resolveCloIdsFromCodes(
      String rawCloCodes, Map<String, Clo> cloByUpperCode, int rowNum) {
    if (rawCloCodes == null || rawCloCodes.isEmpty()) {
      return new ArrayList<>();
    }
    Set<String> cloIds = new LinkedHashSet<>();
    for (String token : rawCloCodes.split("[;|,]")) {
      String trimmed = token.trim();
      if (trimmed.isEmpty()) {
        continue;
      }
      Clo clo = cloByUpperCode.get(trimmed.toUpperCase(Locale.ROOT));
      if (clo == null) {
        throw new BusinessRuleViolationException(
            "Dòng " + rowNum + ": không tìm thấy CLO '" + trimmed + "' trong đề cương");
      }
      cloIds.add(clo.getId());
    }
    return new ArrayList<>(cloIds);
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
