package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.ImportBatch;
import com.hcmute.lms.lmsapi.document.ImportColumnMapping;
import com.hcmute.lms.lmsapi.document.OutcomeMapping;
import com.hcmute.lms.lmsapi.dto.score.ImportBatchCreateRequest;
import com.hcmute.lms.lmsapi.dto.score.ImportColumnMappingDto;
import com.hcmute.lms.lmsapi.dto.score.ImportFilePreviewResponse;
import com.hcmute.lms.lmsapi.enums.ImportSourceSystem;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.repository.ImportBatchRepository;
import com.hcmute.lms.lmsapi.util.ImportFiles;
import com.hcmute.lms.lmsapi.util.ScoreCsvParser;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** Helper xử lý xem trước tệp điểm và tự động/thủ công ánh xạ cột điểm vào câu hỏi - CLO. */
@Slf4j
@Component
@RequiredArgsConstructor
class ImportColumnMappingResolver {

  private final ImportBatchRepository batchRepository;
  private final AssessmentItemValidator assessmentItemValidator;

  ImportFilePreviewResponse previewFile(String fileName, byte[] content) {
    ScoreCsvParser.Table table = ScoreCsvParser.parse(ImportFiles.toCsvBytes(fileName, content));
    return new ImportFilePreviewResponse(
        table.headers().stream().filter(header -> !header.isEmpty()).toList(), table.rows().size());
  }

  /**
   * Nguồn của lô do định dạng tệp quyết định: tệp .xlsx luôn là EXCEL (trừ khi người gọi khai báo
   * MOODLE_EXPORT), còn EXCEL chỉ hợp lệ với tệp .xlsx.
   */
  ImportSourceSystem resolveSource(ImportBatchCreateRequest request, boolean xlsx) {
    ImportSourceSystem requested = request == null ? null : request.getSourceSystem();
    if (requested == ImportSourceSystem.EXCEL && !xlsx) {
      throw new BusinessRuleViolationException(
          "Nguồn Excel (EXCEL) chỉ dùng cho tệp có đuôi .xlsx");
    }
    if (xlsx) {
      return requested == ImportSourceSystem.MOODLE_EXPORT ? requested : ImportSourceSystem.EXCEL;
    }
    return requested != null ? requested : ImportSourceSystem.CSV;
  }

  String cleanFileName(String fileName) {
    if (fileName == null || fileName.isBlank()) {
      return "scores.csv";
    }
    String name = fileName.replace('\\', '/');
    int lastSlash = name.lastIndexOf('/');
    if (lastSlash >= 0) {
      name = name.substring(lastSlash + 1);
    }
    return name.isBlank() ? "scores.csv" : name;
  }

  ImportColumnMapping resolveMapping(
      ImportColumnMappingDto requested,
      String sectionId,
      Assessment assessment,
      ScoreCsvParser.Table table) {
    ImportColumnMapping mapping;
    if (requested != null && requested.getItems() != null && !requested.getItems().isEmpty()) {
      mapping = resolveRequested(requested, assessment);
    } else {
      mapping =
          autoDetectMapping(assessment, table)
              .or(() -> previousMapping(sectionId, assessment.getId()))
              .orElseThrow(
                  () ->
                      ImportBatchServiceImpl.invalid(
                          "Chưa có ánh xạ cột: gửi columnMapping hoặc sử dụng tệp CSV mẫu đúng định dạng"));
    }
    if (table.indexOf(mapping.getStudentColumn()) < 0) {
      throw ImportBatchServiceImpl.invalid(
          "Tệp thiếu cột mã sinh viên [" + mapping.getStudentColumn() + "]");
    }
    for (ImportColumnMapping.Entry entry : mapping.getItems()) {
      if (table.indexOf(entry.getColumn()) < 0) {
        throw ImportBatchServiceImpl.invalid("Tệp thiếu cột [" + entry.getColumn() + "] đã ánh xạ");
      }
    }
    return mapping;
  }

  static AssessmentItem findItem(Assessment assessment, String ref) {
    for (AssessmentItem item : assessment.getItems()) {
      if (ref.equals(item.getId()) || ref.equalsIgnoreCase(item.getCode())) {
        return item;
      }
    }
    throw new BusinessRuleViolationException(
        "Không tìm thấy câu hỏi nào khớp với ID hoặc mã [" + ref + "]");
  }

  private Optional<ImportColumnMapping> autoDetectMapping(
      Assessment assessment, ScoreCsvParser.Table table) {
    if (table.headers().isEmpty()
        || assessment.getItems() == null
        || assessment.getItems().isEmpty()) {
      return Optional.empty();
    }

    String studentColumn = detectStudentColumn(table.headers());
    if (studentColumn == null) {
      return Optional.empty();
    }

    Map<String, String> cloCodeMap =
        assessmentItemValidator.resolveCloCodeMap(assessment.getItems());

    List<AutoDetectTarget> targets = new ArrayList<>();
    for (AssessmentItem item : assessment.getItems()) {
      if (item.getOutcomeMappings() == null) {
        continue;
      }
      for (OutcomeMapping mapping : item.getOutcomeMappings()) {
        String cloCode = cloCodeMap.getOrDefault(mapping.getCloId(), mapping.getCloId());
        targets.add(new AutoDetectTarget(item, mapping, cloCode));
      }
    }
    if (targets.isEmpty()) {
      return Optional.empty();
    }

    Set<String> matchedTargets = new HashSet<>();
    List<ImportColumnMapping.Entry> entries = new ArrayList<>();

    for (String header : table.headers()) {
      if (header.equalsIgnoreCase(studentColumn) || isNonScoreColumn(header)) {
        continue;
      }
      AutoDetectTarget matched = findMatchingTarget(header, targets, matchedTargets);
      if (matched != null) {
        String targetKey = matched.item().getId() + ":" + matched.mapping().getCloId();
        matchedTargets.add(targetKey);
        entries.add(
            ImportColumnMapping.Entry.builder()
                .column(header)
                .itemId(matched.item().getId())
                .cloId(matched.mapping().getCloId())
                .build());
      }
    }

    if (entries.isEmpty()) {
      return Optional.empty();
    }

    log.info(
        "Tự động nhận diện ánh xạ cột từ header tệp mẫu cho bài [{}]: {} cột điểm, cột sinh viên=[{}]",
        assessment.getCode(),
        entries.size(),
        studentColumn);

    return Optional.of(
        ImportColumnMapping.builder().studentColumn(studentColumn).items(entries).build());
  }

  private String detectStudentColumn(List<String> headers) {
    Set<String> knownStudentHeaders =
        Set.of(
            "masv",
            "mã sv",
            "mã sinh viên",
            "mssv",
            "studentref",
            "student_ref",
            "student id",
            "student_id",
            "studentcode",
            "student_code",
            "ma_sv",
            "mã_sv");
    for (String header : headers) {
      String norm = header.trim().toLowerCase(Locale.ROOT);
      if (knownStudentHeaders.contains(norm)) {
        return header;
      }
    }
    for (String header : headers) {
      String norm = header.trim().toLowerCase(Locale.ROOT);
      if (norm.startsWith("masv") || norm.startsWith("mssv") || norm.startsWith("studentref")) {
        return header;
      }
    }
    for (String header : headers) {
      if (header.equalsIgnoreCase(ImportBatchServiceImpl.DEFAULT_STUDENT_COLUMN)) {
        return header;
      }
    }
    return null;
  }

  private boolean isNonScoreColumn(String header) {
    String norm = header.trim().toLowerCase(Locale.ROOT);
    return norm.equals("hoten")
        || norm.equals("họ tên")
        || norm.equals("họ và tên")
        || norm.equals("ho va ten")
        || norm.equals("fullname")
        || norm.equals("full name")
        || norm.equals("name")
        || norm.equals("tên")
        || norm.equals("stt")
        || norm.equals("email");
  }

  private AutoDetectTarget findMatchingTarget(
      String header, List<AutoDetectTarget> targets, Set<String> matchedTargets) {
    String hTrim = header.trim();
    String separator = null;
    if (hTrim.contains(" - ")) {
      separator = " - ";
    } else if (hTrim.contains("_")) {
      separator = "_";
    }

    if (separator == null) {
      return null;
    }

    int sepIndex = hTrim.indexOf(separator);
    String itemCodeCandidate = hTrim.substring(0, sepIndex).trim();
    String rest = hTrim.substring(sepIndex + separator.length()).trim().toLowerCase(Locale.ROOT);

    List<AutoDetectTarget> candidateTargets =
        targets.stream()
            .filter(t -> t.item().getCode().equalsIgnoreCase(itemCodeCandidate))
            .filter(t -> !matchedTargets.contains(t.item().getId() + ":" + t.mapping().getCloId()))
            .toList();

    if (candidateTargets.isEmpty()) {
      return null;
    }

    if (candidateTargets.size() == 1) {
      return candidateTargets.get(0);
    }

    for (AutoDetectTarget t : candidateTargets) {
      if (t.cloCode() != null && !t.cloCode().isBlank()) {
        String cloCodeLower = t.cloCode().toLowerCase(Locale.ROOT);
        if (rest.contains(cloCodeLower)) {
          return t;
        }
      }
    }

    for (AutoDetectTarget t : candidateTargets) {
      String maxScoreStr =
          BigDecimal.valueOf(t.mapping().getMaxScore()).stripTrailingZeros().toPlainString();
      if (rest.contains(maxScoreStr)) {
        return t;
      }
    }

    return candidateTargets.get(0);
  }

  private record AutoDetectTarget(AssessmentItem item, OutcomeMapping mapping, String cloCode) {}

  private Optional<ImportColumnMapping> previousMapping(String sectionId, String assessmentId) {
    return batchRepository
        .findFirstBySectionIdAndAssessmentIdAndColumnMappingNotNullOrderByCreatedAtDesc(
            sectionId, assessmentId)
        .map(ImportBatch::getColumnMapping);
  }

  private ImportColumnMapping resolveRequested(
      ImportColumnMappingDto requested, Assessment assessment) {
    String studentColumn =
        requested.getStudentColumn() == null || requested.getStudentColumn().isBlank()
            ? ImportBatchServiceImpl.DEFAULT_STUDENT_COLUMN
            : requested.getStudentColumn().trim();
    Set<String> columns = new HashSet<>();
    columns.add(studentColumn.toLowerCase(Locale.ROOT));
    Set<String> itemKeys = new HashSet<>();
    List<ImportColumnMapping.Entry> entries = new ArrayList<>();
    for (ImportColumnMappingDto.Entry dto : requested.getItems()) {
      if (dto == null
          || dto.getColumn() == null
          || dto.getColumn().isBlank()
          || dto.getItemId() == null
          || dto.getItemId().isBlank()) {
        throw ImportBatchServiceImpl.invalid("Mỗi mục ánh xạ phải có column và item");
      }
      String column = dto.getColumn().trim();
      if (!columns.add(column.toLowerCase(Locale.ROOT))) {
        throw ImportBatchServiceImpl.invalid(
            "Cột [" + column + "] bị ánh xạ nhiều lần hoặc trùng cột mã sinh viên");
      }
      AssessmentItem item = findItem(assessment, dto.getItemId().trim());
      String cloId = dto.getCloId();
      if (cloId == null || cloId.isBlank()) {
        if (!item.getOutcomeMappings().isEmpty()) {
          cloId = item.getOutcomeMappings().get(0).getCloId();
        }
      }
      String key = item.getId() + ":" + (cloId == null ? "" : cloId);
      if (!itemKeys.add(key)) {
        throw new BusinessRuleViolationException(
            "Câu hỏi [" + item.getCode() + "] bị ánh xạ từ nhiều cột");
      }
      entries.add(
          ImportColumnMapping.Entry.builder()
              .column(column)
              .itemId(item.getId())
              .cloId(cloId)
              .build());
    }
    return ImportColumnMapping.builder().studentColumn(studentColumn).items(entries).build();
  }
}
