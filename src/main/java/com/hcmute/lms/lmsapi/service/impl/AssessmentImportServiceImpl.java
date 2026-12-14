package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.CoverageSummary;
import com.hcmute.lms.lmsapi.document.SyllabusChapter;
import com.hcmute.lms.lmsapi.dto.AssessmentCloWeightDto;
import com.hcmute.lms.lmsapi.dto.AssessmentImportMetadata;
import com.hcmute.lms.lmsapi.dto.AssessmentImportPreviewResponse;
import com.hcmute.lms.lmsapi.dto.AssessmentItemDto;
import com.hcmute.lms.lmsapi.dto.AssessmentResponse;
import com.hcmute.lms.lmsapi.dto.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.ChapterCoverageResponse;
import com.hcmute.lms.lmsapi.dto.CoverageResponse;
import com.hcmute.lms.lmsapi.dto.OutcomeMappingDto;
import com.hcmute.lms.lmsapi.enums.AssessmentScope;
import com.hcmute.lms.lmsapi.enums.AssessmentStatus;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ErrorCode;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.mapper.AssessmentMapper;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusChapterRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.service.AssessmentImportService;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import com.hcmute.lms.lmsapi.util.XlsxCsvConverter;
import java.io.IOException;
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
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
public class AssessmentImportServiceImpl implements AssessmentImportService {

  static final String SHEET_ITEMS = "Items";
  static final String SHEET_CLO_WEIGHTS = "CloWeights";

  private static final Pattern ASSESSMENT_CODE_PATTERN = Pattern.compile("^[A-Za-z0-9._-]{1,40}$");
  private static final Pattern ITEM_CODE_PATTERN = Pattern.compile("^[A-Za-z0-9._ -]{1,40}$");

  private final AssessmentRepository assessmentRepository;
  private final SyllabusRepository syllabusRepository;
  private final CourseSectionRepository sectionRepository;
  private final CloRepository cloRepository;
  private final SyllabusChapterRepository chapterRepository;
  private final AssessmentItemValidator itemValidator;
  private final AssessmentCoverageCalculator coverageCalculator;
  private final AssessmentChapterCoverageEvaluator chapterCoverageEvaluator;
  private final AssessmentMapper assessmentMapper;
  private final AuditService auditService;

  @Override
  public AssessmentScoreTemplate generateImportTemplateCsv(
      String syllabusId, List<String> chapterIds, String part) {
    List<Clo> templateClos = resolveTemplateClos(syllabusId, chapterIds);
    String normalizedPart =
        part == null || part.isBlank() ? "items" : part.trim().toLowerCase(Locale.ROOT);
    return switch (normalizedPart) {
      case "items" ->
          new AssessmentScoreTemplate(
              "assessment-items-template.csv",
              ("\uFEFF" + buildItemsTemplateBody(templateClos)).getBytes(StandardCharsets.UTF_8));
      case "cloweights" ->
          new AssessmentScoreTemplate(
              "assessment-clo-weights-template.csv",
              ("\uFEFF" + buildCloWeightsTemplateBody(templateClos))
                  .getBytes(StandardCharsets.UTF_8));
      default ->
          throw new AppException(
              ErrorCode.VALIDATION_ERROR,
              HttpStatus.BAD_REQUEST,
              "Tham số part không hợp lệ: " + part + " (chỉ nhận items hoặc cloWeights)");
    };
  }

  @Override
  public AssessmentScoreTemplate generateImportTemplateXlsx(
      String syllabusId, List<String> chapterIds) {
    List<Clo> templateClos = resolveTemplateClos(syllabusId, chapterIds);
    Map<String, byte[]> sheets = new LinkedHashMap<>();
    sheets.put(
        SHEET_ITEMS,
        buildItemsTemplateBody(templateClos)
            .replace("\r\n", "\n")
            .getBytes(StandardCharsets.UTF_8));
    sheets.put(
        SHEET_CLO_WEIGHTS,
        buildCloWeightsTemplateBody(templateClos)
            .replace("\r\n", "\n")
            .getBytes(StandardCharsets.UTF_8));
    return new AssessmentScoreTemplate(
        "assessment-matrix-template.xlsx", XlsxCsvConverter.fromMultiSheetCsv(sheets));
  }

  private List<Clo> resolveTemplateClos(String syllabusId, List<String> chapterIds) {
    requireSyllabus(syllabusId);
    List<Clo> allClos =
        cloRepository.findBySyllabusIdOrderByCodeAsc(syllabusId).stream()
            .sorted(Comparator.comparing(Clo::getCode, SyllabusChapterServiceImpl::compareCloCode))
            .toList();
    if (chapterIds == null || chapterIds.isEmpty()) {
      return allClos;
    }
    List<String> validChapterIds =
        chapterCoverageEvaluator.validateChapterIds(syllabusId, chapterIds);
    Set<String> selectedCloIds = new LinkedHashSet<>();
    for (SyllabusChapter chapter : chapterRepository.findAllById(validChapterIds)) {
      if (chapter.getCloIds() != null) {
        selectedCloIds.addAll(chapter.getCloIds());
      }
    }
    if (selectedCloIds.isEmpty()) {
      return allClos;
    }
    List<Clo> filtered = allClos.stream().filter(c -> selectedCloIds.contains(c.getId())).toList();
    return filtered.isEmpty() ? allClos : filtered;
  }

  private static String buildItemsTemplateBody(List<Clo> clos) {
    String firstClo = clos.isEmpty() ? "CLO1" : clos.get(0).getCode();
    String secondClo = clos.size() > 1 ? clos.get(1).getCode() : firstClo;
    StringBuilder sb = new StringBuilder();
    sb.append("itemCode,bloomLevel,cloCode,maxScore\r\n");
    sb.append("C1,2,").append(firstClo).append(",2\r\n");
    if (!secondClo.equals(firstClo)) {
      sb.append("C2,3,").append(firstClo).append(",3\r\n");
      sb.append("C2,3,").append(secondClo).append(",2\r\n");
      sb.append("C3,4,").append(secondClo).append(",3\r\n");
    } else {
      sb.append("C2,3,").append(firstClo).append(",3\r\n");
    }
    return sb.toString();
  }

  private static String buildCloWeightsTemplateBody(List<Clo> clos) {
    StringBuilder sb = new StringBuilder("cloCode,cloWeight\r\n");
    if (clos.isEmpty()) {
      sb.append("CLO1,\r\n");
    } else {
      for (Clo clo : clos) {
        sb.append(clo.getCode()).append(",\r\n");
      }
    }
    return sb.toString();
  }

  @Override
  public AssessmentImportPreviewResponse previewSectionImport(
      String sectionId,
      AssessmentImportMetadata metadata,
      MultipartFile file,
      MultipartFile cloWeightsFile) {
    CourseSection section = requireSection(sectionId);
    validateNewAssessmentMetadata(
        metadata, AssessmentScope.SECTION, section.getSyllabusId(), sectionId);
    ParsedImport parsed =
        parseAndValidate(
            section.getSyllabusId(),
            sectionId,
            null,
            metadata.getChapterIds(),
            null,
            file,
            cloWeightsFile);
    return toPreviewResponse(
        section.getSyllabusId(), sectionId, AssessmentScope.SECTION, metadata, parsed);
  }

  @Override
  public AssessmentResponse importSectionAssessment(
      String sectionId,
      AssessmentImportMetadata metadata,
      MultipartFile file,
      MultipartFile cloWeightsFile) {
    CourseSection section = requireSection(sectionId);
    validateNewAssessmentMetadata(
        metadata, AssessmentScope.SECTION, section.getSyllabusId(), sectionId);
    ParsedImport parsed =
        parseAndValidate(
            section.getSyllabusId(),
            sectionId,
            null,
            metadata.getChapterIds(),
            null,
            file,
            cloWeightsFile);
    return persistNewAssessment(
        section.getSyllabusId(), sectionId, AssessmentScope.SECTION, metadata, parsed);
  }

  @Override
  public AssessmentImportPreviewResponse previewTemplateImport(
      String syllabusId,
      AssessmentImportMetadata metadata,
      MultipartFile file,
      MultipartFile cloWeightsFile) {
    requireSyllabus(syllabusId);
    validateNewAssessmentMetadata(metadata, AssessmentScope.SYLLABUS_TEMPLATE, syllabusId, null);
    ParsedImport parsed =
        parseAndValidate(
            syllabusId, null, null, metadata.getChapterIds(), null, file, cloWeightsFile);
    return toPreviewResponse(syllabusId, null, AssessmentScope.SYLLABUS_TEMPLATE, metadata, parsed);
  }

  @Override
  public AssessmentResponse importTemplateAssessment(
      String syllabusId,
      AssessmentImportMetadata metadata,
      MultipartFile file,
      MultipartFile cloWeightsFile) {
    requireSyllabus(syllabusId);
    validateNewAssessmentMetadata(metadata, AssessmentScope.SYLLABUS_TEMPLATE, syllabusId, null);
    ParsedImport parsed =
        parseAndValidate(
            syllabusId, null, null, metadata.getChapterIds(), null, file, cloWeightsFile);
    return persistNewAssessment(
        syllabusId, null, AssessmentScope.SYLLABUS_TEMPLATE, metadata, parsed);
  }

  @Override
  public AssessmentImportPreviewResponse previewItemsImport(
      String assessmentId,
      List<String> chapterIds,
      MultipartFile file,
      MultipartFile cloWeightsFile) {
    Assessment assessment = requireEditableAssessment(assessmentId);
    ParsedImport parsed =
        parseAndValidate(
            assessment.getSyllabusId(),
            assessment.getSectionId(),
            assessment.getId(),
            chapterIds,
            assessment.getChapterIds(),
            file,
            cloWeightsFile);
    AssessmentImportMetadata meta =
        AssessmentImportMetadata.builder()
            .code(assessment.getCode())
            .name(assessment.getName())
            .type(assessment.getType())
            .phase(assessment.getPhase())
            .scheduledAt(assessment.getScheduledAt())
            .chapterIds(parsed.chapterIds())
            .build();
    return toPreviewResponse(
        assessment.getSyllabusId(), assessment.getSectionId(), assessment.getScope(), meta, parsed);
  }

  @Override
  public AssessmentResponse importItemsIntoAssessment(
      String assessmentId,
      List<String> chapterIds,
      MultipartFile file,
      MultipartFile cloWeightsFile) {
    Assessment assessment = requireEditableAssessment(assessmentId);
    ParsedImport parsed =
        parseAndValidate(
            assessment.getSyllabusId(),
            assessment.getSectionId(),
            assessment.getId(),
            chapterIds,
            assessment.getChapterIds(),
            file,
            cloWeightsFile);

    List<AssessmentItem> items = assessmentMapper.toItems(parsed.items());
    assessment.setChapterIds(parsed.chapterIds());
    assessment.setItems(items);
    if (!parsed.cloWeights().isEmpty()) {
      assessment.setCloWeights(assessmentMapper.toCloWeights(parsed.cloWeights()));
    } else if (!existingWeightsMatchItems(assessment, parsed.items())) {
      assessment.setCloWeights(new ArrayList<>());
    }
    assessment.setCoverageSummary(coverageCalculator.compute(items));

    Assessment saved = assessmentRepository.save(assessment);
    log.info(
        "Import ma trận câu hỏi vào bài đánh giá id=[{}] mã [{}]: {} câu hỏi",
        saved.getId(),
        saved.getCode(),
        items.size());
    AuditLogHelper.record(
        auditService,
        AuditAction.IMPORT,
        "assessments",
        saved.getId(),
        null,
        saved,
        "Import ma trận câu hỏi từ tệp CSV/XLSX");

    AssessmentResponse response = assessmentMapper.toResponse(saved);
    response.setChapterCoverage(parsed.chapterCoverage());
    return response;
  }

  private AssessmentResponse persistNewAssessment(
      String syllabusId,
      String sectionId,
      AssessmentScope scope,
      AssessmentImportMetadata metadata,
      ParsedImport parsed) {
    List<AssessmentItem> items = assessmentMapper.toItems(parsed.items());
    String code = metadata.getCode().trim();
    Assessment assessment =
        Assessment.builder()
            .syllabusId(syllabusId)
            .sectionId(sectionId)
            .chapterIds(parsed.chapterIds())
            .code(code)
            .name(metadata.getName().trim())
            .scope(scope)
            .type(metadata.getType())
            .phase(metadata.getPhase())
            .scheduledAt(metadata.getScheduledAt())
            .status(AssessmentStatus.DRAFT)
            .cloWeights(assessmentMapper.toCloWeights(parsed.cloWeights()))
            .items(items)
            .coverageSummary(coverageCalculator.compute(items))
            .build();
    try {
      Assessment saved = assessmentRepository.save(assessment);
      log.info(
          "Import bài đánh giá mới id=[{}] mã [{}] phạm vi [{}]: {} câu hỏi",
          saved.getId(),
          saved.getCode(),
          saved.getScope(),
          items.size());
      AuditLogHelper.record(
          auditService,
          AuditAction.IMPORT,
          "assessments",
          saved.getId(),
          null,
          saved,
          "Import bài đánh giá từ tệp CSV/XLSX");
      AssessmentResponse response = assessmentMapper.toResponse(saved);
      response.setChapterCoverage(parsed.chapterCoverage());
      return response;
    } catch (DuplicateKeyException ex) {
      throw duplicateCode(code);
    }
  }

  private ParsedImport parseAndValidate(
      String syllabusId,
      String sectionId,
      String currentAssessmentId,
      List<String> requestedChapterIds,
      List<String> fallbackChapterIds,
      MultipartFile file,
      MultipartFile cloWeightsFile) {
    ParsedSheets sheets = readSheets(file, cloWeightsFile);
    CsvTextParser.ParsedCsv csv = sheets.itemsCsv();
    CsvTextParser.requireColumns(
        csv.headerIndex(), "itemCode", "bloomLevel", "cloCode", "maxScore");

    Map<String, Clo> cloByUpperCode = loadCloMapByCode(syllabusId);
    Map<String, ItemBuilder> itemBuilders = new LinkedHashMap<>();

    for (int i = 0; i < csv.rows().size(); i++) {
      int rowNum = i + 2;
      List<String> row = csv.rows().get(i);
      String itemCode = CsvTextParser.cell(csv.headerIndex(), row, "itemCode");
      if (itemCode.isEmpty() || !ITEM_CODE_PATTERN.matcher(itemCode).matches()) {
        throw new BusinessRuleViolationException(
            "Dòng " + rowNum + ": mã câu hỏi (itemCode) không hợp lệ: '" + itemCode + "'");
      }

      int bloomLevel =
          parseBloomLevel(CsvTextParser.cell(csv.headerIndex(), row, "bloomLevel"), rowNum);
      String cloCode = CsvTextParser.cell(csv.headerIndex(), row, "cloCode");
      Clo clo = cloByUpperCode.get(cloCode.toUpperCase(Locale.ROOT));
      if (clo == null) {
        throw new BusinessRuleViolationException(
            "Dòng " + rowNum + ": không tìm thấy CLO '" + cloCode + "' trong đề cương");
      }

      double maxScore =
          parsePositiveDouble(
              CsvTextParser.cell(csv.headerIndex(), row, "maxScore"), "maxScore", rowNum);

      ItemBuilder builder =
          itemBuilders.computeIfAbsent(itemCode, code -> new ItemBuilder(code, bloomLevel));
      if (builder.bloomLevel != bloomLevel) {
        throw new BusinessRuleViolationException(
            "Dòng "
                + rowNum
                + ": câu hỏi ["
                + itemCode
                + "] có mức Bloom không đồng nhất ("
                + builder.bloomLevel
                + " vs "
                + bloomLevel
                + ")");
      }
      if (!builder.addMapping(clo.getId(), maxScore)) {
        throw new BusinessRuleViolationException(
            "Dòng "
                + rowNum
                + ": câu hỏi ["
                + itemCode
                + "] bị trùng ánh xạ tới CLO ["
                + clo.getCode()
                + "]");
      }
    }

    if (itemBuilders.isEmpty()) {
      throw new BusinessRuleViolationException("Tệp không có câu hỏi hợp lệ nào");
    }

    List<AssessmentItemDto> items = new ArrayList<>();
    Set<String> allItemCloIds = new LinkedHashSet<>();
    for (ItemBuilder builder : itemBuilders.values()) {
      AssessmentItemDto dto = builder.toDto();
      items.add(dto);
      dto.getOutcomeMappings().forEach(m -> allItemCloIds.add(m.getCloId()));
    }

    List<String> warnings = new ArrayList<>();
    List<AssessmentCloWeightDto> cloWeights =
        parseCloWeights(sheets.cloWeightsCsv(), cloByUpperCode, allItemCloIds, warnings);

    List<String> resolvedChapterIds =
        resolveChapterIds(syllabusId, requestedChapterIds, fallbackChapterIds);

    itemValidator.validate(syllabusId, items);
    if (!cloWeights.isEmpty()) {
      itemValidator.validateCloWeights(
          syllabusId, sectionId, currentAssessmentId, cloWeights, items);
    }

    List<AssessmentItem> domainItems = assessmentMapper.toItems(items);
    CoverageSummary summary = coverageCalculator.compute(domainItems);
    Map<String, String> cloCodeById = new HashMap<>();
    cloByUpperCode.values().forEach(c -> cloCodeById.put(c.getId(), c.getCode()));
    CoverageResponse coverageResponse = assessmentMapper.toCoverageResponse(summary, cloCodeById);

    ChapterCoverageResponse chapterCoverage =
        chapterCoverageEvaluator.evaluateForItemDtos(syllabusId, resolvedChapterIds, items);
    coverageResponse.setChapterCoverage(chapterCoverage);
    if (chapterCoverage.getWarnings() != null) {
      warnings.addAll(chapterCoverage.getWarnings());
    }

    return new ParsedImport(
        resolvedChapterIds, items, cloWeights, coverageResponse, chapterCoverage, warnings);
  }

  private ParsedSheets readSheets(MultipartFile file, MultipartFile cloWeightsFile) {
    if (file == null || file.isEmpty()) {
      throw new BusinessRuleViolationException("Tệp import bài đánh giá không được để trống");
    }
    String fileName = file.getOriginalFilename();
    String lowerName = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
    if (lowerName.endsWith(".xls")) {
      throw new AppException(
          ErrorCode.VALIDATION_ERROR,
          HttpStatus.BAD_REQUEST,
          "Chưa hỗ trợ tệp .xls (Excel cũ). Hãy mở bằng Excel và lưu thành .xlsx hoặc .csv");
    }
    if (lowerName.endsWith(".xlsx")) {
      if (cloWeightsFile != null && !cloWeightsFile.isEmpty()) {
        throw new BusinessRuleViolationException(
            "Khi tải lên tệp Excel .xlsx không gửi kèm tệp cloWeightsFile riêng; hãy đặt 2 sheet Items và CloWeights trong cùng tệp .xlsx");
      }
      byte[] rawBytes;
      try {
        rawBytes = file.getBytes();
      } catch (IOException ex) {
        throw new AppException(
            ErrorCode.VALIDATION_ERROR,
            HttpStatus.BAD_REQUEST,
            "Không đọc được nội dung tệp tải lên");
      }
      List<String> sheetNames = XlsxCsvConverter.getSheetNames(rawBytes);
      if (sheetNames.size() > 1) {
        boolean hasItems = sheetNames.stream().anyMatch(s -> s.equalsIgnoreCase(SHEET_ITEMS));
        boolean hasWeights =
            sheetNames.stream().anyMatch(s -> s.equalsIgnoreCase(SHEET_CLO_WEIGHTS));
        if (!hasItems || !hasWeights) {
          throw new BusinessRuleViolationException(
              "Tệp Excel nhiều trang tính cần có đủ 2 sheet 'Items' và 'CloWeights'");
        }
        return new ParsedSheets(
            CsvTextParser.readBytes(XlsxCsvConverter.toCsvBySheetName(rawBytes, SHEET_ITEMS)),
            CsvTextParser.readBytes(
                XlsxCsvConverter.toCsvBySheetName(rawBytes, SHEET_CLO_WEIGHTS)));
      }
      return new ParsedSheets(CsvTextParser.read(file), null);
    }

    CsvTextParser.ParsedCsv itemsCsv = CsvTextParser.read(file);
    CsvTextParser.ParsedCsv weightsCsv = null;
    if (cloWeightsFile != null && !cloWeightsFile.isEmpty()) {
      String wName = cloWeightsFile.getOriginalFilename();
      String wLower = wName == null ? "" : wName.toLowerCase(Locale.ROOT);
      if (wLower.endsWith(".xlsx") || wLower.endsWith(".xls")) {
        throw new BusinessRuleViolationException(
            "Tệp trọng số CLO đi kèm CSV phải có định dạng .csv");
      }
      weightsCsv = CsvTextParser.read(cloWeightsFile);
    }
    return new ParsedSheets(itemsCsv, weightsCsv);
  }

  private List<AssessmentCloWeightDto> parseCloWeights(
      CsvTextParser.ParsedCsv weightsCsv,
      Map<String, Clo> cloByUpperCode,
      Set<String> allItemCloIds,
      List<String> warnings) {
    if (weightsCsv == null) {
      warnings.add(
          "Tệp chưa khai báo sheet CloWeights — cần bổ sung trọng số CLO trước khi khóa ma trận.");
      return List.of();
    }
    CsvTextParser.requireColumns(weightsCsv.headerIndex(), "cloCode", "cloWeight");
    Map<String, Double> weightByCloId = new LinkedHashMap<>();
    Set<String> seenCloCodes = new LinkedHashSet<>();

    for (int i = 0; i < weightsCsv.rows().size(); i++) {
      int rowNum = i + 2;
      List<String> row = weightsCsv.rows().get(i);
      String cloCode = CsvTextParser.cell(weightsCsv.headerIndex(), row, "cloCode");
      if (cloCode.isEmpty()) {
        throw new BusinessRuleViolationException(
            "Sheet CloWeights dòng " + rowNum + ": thiếu cloCode");
      }
      String upper = cloCode.toUpperCase(Locale.ROOT);
      Clo clo = cloByUpperCode.get(upper);
      if (clo == null) {
        throw new BusinessRuleViolationException(
            "Sheet CloWeights dòng "
                + rowNum
                + ": không tìm thấy CLO '"
                + cloCode
                + "' trong đề cương");
      }
      if (!seenCloCodes.add(upper)) {
        throw new BusinessRuleViolationException(
            "Sheet CloWeights dòng " + rowNum + ": mã CLO [" + clo.getCode() + "] bị trùng");
      }
      String rawWeight = CsvTextParser.cell(weightsCsv.headerIndex(), row, "cloWeight");
      if (rawWeight.isEmpty()) {
        continue;
      }
      double weight = CsvTextParser.parseUnitDouble(rawWeight, "cloWeight", rowNum);
      weightByCloId.put(clo.getId(), weight);
    }

    if (weightByCloId.isEmpty()) {
      warnings.add(
          "Tệp chưa khai báo trọng số CLO — cần bổ sung trọng số CLO trước khi khóa ma trận.");
      return List.of();
    }

    if (!weightByCloId.keySet().containsAll(allItemCloIds)) {
      throw new BusinessRuleViolationException(
          "Khi khai báo trọng số trong sheet CloWeights, phải khai báo đầy đủ cho mọi CLO xuất hiện trong câu hỏi");
    }
    for (String cloId : weightByCloId.keySet()) {
      if (!allItemCloIds.contains(cloId)) {
        String code =
            cloByUpperCode.values().stream()
                .filter(c -> c.getId().equals(cloId))
                .map(Clo::getCode)
                .findFirst()
                .orElse(cloId);
        throw new BusinessRuleViolationException(
            "Sheet CloWeights khai báo trọng số cho CLO ["
                + code
                + "] nhưng CLO này không xuất hiện trong câu hỏi nào");
      }
    }

    List<AssessmentCloWeightDto> cloWeights = new ArrayList<>();
    for (String cloId : allItemCloIds) {
      cloWeights.add(
          AssessmentCloWeightDto.builder().cloId(cloId).weight(weightByCloId.get(cloId)).build());
    }
    return cloWeights;
  }

  private List<String> resolveChapterIds(
      String syllabusId, List<String> requestedChapterIds, List<String> fallbackChapterIds) {
    Set<String> merged = new LinkedHashSet<>();
    if (requestedChapterIds != null) {
      merged.addAll(chapterCoverageEvaluator.validateChapterIds(syllabusId, requestedChapterIds));
    }
    if (merged.isEmpty() && requestedChapterIds == null && fallbackChapterIds != null) {
      merged.addAll(fallbackChapterIds);
    }
    return new ArrayList<>(merged);
  }

  private AssessmentImportPreviewResponse toPreviewResponse(
      String syllabusId,
      String sectionId,
      AssessmentScope scope,
      AssessmentImportMetadata metadata,
      ParsedImport parsed) {
    return AssessmentImportPreviewResponse.builder()
        .syllabusId(syllabusId)
        .sectionId(sectionId)
        .scope(scope)
        .code(metadata.getCode().trim())
        .name(metadata.getName().trim())
        .type(metadata.getType())
        .phase(metadata.getPhase())
        .scheduledAt(metadata.getScheduledAt())
        .chapterIds(parsed.chapterIds())
        .items(parsed.items())
        .cloWeights(parsed.cloWeights())
        .coverageSummary(parsed.coverageSummary())
        .chapterCoverage(parsed.chapterCoverage())
        .warnings(parsed.warnings())
        .build();
  }

  private void validateNewAssessmentMetadata(
      AssessmentImportMetadata metadata,
      AssessmentScope scope,
      String syllabusId,
      String sectionId) {
    if (metadata == null
        || metadata.getCode() == null
        || !ASSESSMENT_CODE_PATTERN.matcher(metadata.getCode().trim()).matches()) {
      throw new BusinessRuleViolationException(
          "Mã bài đánh giá chỉ gồm chữ cái, số, dấu chấm, gạch ngang, gạch dưới (1-40 ký tự)");
    }
    if (metadata.getName() == null
        || metadata.getName().trim().isEmpty()
        || metadata.getName().trim().length() > 200) {
      throw new BusinessRuleViolationException(
          "Tên bài đánh giá không được để trống và dài tối đa 200 ký tự");
    }
    String code = metadata.getCode().trim();
    boolean exists =
        scope == AssessmentScope.SECTION
            ? assessmentRepository.existsBySyllabusIdAndSectionIdAndCode(
                syllabusId, sectionId, code)
            : assessmentRepository.existsBySyllabusIdAndScopeAndCode(
                syllabusId, AssessmentScope.SYLLABUS_TEMPLATE, code);
    if (exists) {
      throw duplicateCode(code);
    }
  }

  private boolean existingWeightsMatchItems(Assessment assessment, List<AssessmentItemDto> items) {
    if (assessment.getCloWeights() == null || assessment.getCloWeights().isEmpty()) {
      return true;
    }
    Set<String> declared = new LinkedHashSet<>();
    assessment.getCloWeights().forEach(w -> declared.add(w.getCloId()));
    Set<String> itemClos = new LinkedHashSet<>();
    items.forEach(it -> it.getOutcomeMappings().forEach(m -> itemClos.add(m.getCloId())));
    return declared.equals(itemClos);
  }

  private int parseBloomLevel(String raw, int rowNum) {
    if (raw.isEmpty()) {
      throw new BusinessRuleViolationException(
          "Dòng " + rowNum + ": thiếu giá trị bắt buộc cho bloomLevel");
    }
    try {
      int level = Integer.parseInt(raw);
      if (level < 1 || level > 6) {
        throw new BusinessRuleViolationException(
            "Dòng " + rowNum + ": bloomLevel phải nằm trong [1, 6], nhận được " + raw);
      }
      return level;
    } catch (NumberFormatException ex) {
      throw new BusinessRuleViolationException(
          "Dòng " + rowNum + ": giá trị bloomLevel không hợp lệ: " + raw);
    }
  }

  private double parsePositiveDouble(String raw, String fieldLabel, int rowNum) {
    if (raw.isEmpty()) {
      throw new BusinessRuleViolationException(
          "Dòng " + rowNum + ": thiếu giá trị bắt buộc cho " + fieldLabel);
    }
    try {
      double value = Double.parseDouble(raw);
      if (value <= 0.0) {
        throw new BusinessRuleViolationException(
            "Dòng " + rowNum + ": " + fieldLabel + " phải lớn hơn 0, nhận được " + raw);
      }
      return value;
    } catch (NumberFormatException ex) {
      throw new BusinessRuleViolationException(
          "Dòng " + rowNum + ": giá trị số không hợp lệ cho " + fieldLabel + ": " + raw);
    }
  }

  private Map<String, Clo> loadCloMapByCode(String syllabusId) {
    Map<String, Clo> map = new HashMap<>();
    for (Clo clo : cloRepository.findBySyllabusIdOrderByCodeAsc(syllabusId)) {
      if (clo.getCode() != null) {
        map.put(clo.getCode().trim().toUpperCase(Locale.ROOT), clo);
      }
    }
    return map;
  }

  private void requireSyllabus(String syllabusId) {
    ObjectIdUtils.requireValid(syllabusId, "syllabusId");
    if (!syllabusRepository.existsById(syllabusId)) {
      throw new ResourceNotFoundException("Đề cương không tồn tại: " + syllabusId);
    }
  }

  private CourseSection requireSection(String sectionId) {
    ObjectIdUtils.requireValid(sectionId, "sectionId");
    return sectionRepository
        .findById(sectionId)
        .orElseThrow(
            () -> new ResourceNotFoundException("Lớp học phần không tồn tại: " + sectionId));
  }

  private Assessment requireEditableAssessment(String assessmentId) {
    ObjectIdUtils.requireValid(assessmentId, "assessmentId");
    Assessment assessment =
        assessmentRepository
            .findById(assessmentId)
            .orElseThrow(
                () -> new ResourceNotFoundException("Bài đánh giá không tồn tại: " + assessmentId));
    if (assessment.getScope() != AssessmentScope.SYLLABUS_TEMPLATE
        && assessment.getStatus() != AssessmentStatus.DRAFT) {
      throw new BusinessRuleViolationException(
          "Chỉ import ma trận câu hỏi khi bài đánh giá đang ở trạng thái DRAFT");
    }
    return assessment;
  }

  private AppException duplicateCode(String code) {
    return new AppException(
        ErrorCode.CONFLICT,
        HttpStatus.CONFLICT,
        String.format("Mã bài đánh giá [%s] đã tồn tại trong phạm vi này", code));
  }

  private static final class ItemBuilder {
    private final String code;
    private final int bloomLevel;
    private final Map<String, Double> maxScoreByCloId = new LinkedHashMap<>();

    private ItemBuilder(String code, int bloomLevel) {
      this.code = code;
      this.bloomLevel = bloomLevel;
    }

    private boolean addMapping(String cloId, double maxScore) {
      if (maxScoreByCloId.containsKey(cloId)) {
        return false;
      }
      maxScoreByCloId.put(cloId, maxScore);
      return true;
    }

    private AssessmentItemDto toDto() {
      List<OutcomeMappingDto> mappings = new ArrayList<>();
      maxScoreByCloId.forEach(
          (cloId, maxScore) ->
              mappings.add(OutcomeMappingDto.builder().cloId(cloId).maxScore(maxScore).build()));
      return AssessmentItemDto.builder()
          .code(code)
          .bloomLevel(bloomLevel)
          .outcomeMappings(mappings)
          .build();
    }
  }

  private record ParsedSheets(
      CsvTextParser.ParsedCsv itemsCsv, CsvTextParser.ParsedCsv cloWeightsCsv) {}

  private record ParsedImport(
      List<String> chapterIds,
      List<AssessmentItemDto> items,
      List<AssessmentCloWeightDto> cloWeights,
      CoverageResponse coverageSummary,
      ChapterCoverageResponse chapterCoverage,
      List<String> warnings) {}
}
