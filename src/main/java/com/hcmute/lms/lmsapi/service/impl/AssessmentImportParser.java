package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentCloWeightDto;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentImportMetadata;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentImportPreviewResponse;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentItemDto;
import com.hcmute.lms.lmsapi.dto.assessment.ChapterCoverageResponse;
import com.hcmute.lms.lmsapi.dto.assessment.CoverageResponse;
import com.hcmute.lms.lmsapi.dto.assessment.OutcomeMappingDto;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.enums.AssessmentScope;
import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ErrorCode;
import com.hcmute.lms.lmsapi.util.XlsxCsvConverter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * Parser thuần (in-memory) đọc/sinh mẫu tệp CSV &amp; XLSX ma trận bài đánh giá ({@code Items} và
 * {@code CloWeights}) cho {@link AssessmentImportServiceImpl}.
 */
@Component
class AssessmentImportParser {

  static final String SHEET_ITEMS = "Items";
  static final String SHEET_CLO_WEIGHTS = "CloWeights";

  private static final Pattern ITEM_CODE_PATTERN = Pattern.compile("^[A-Za-z0-9._ -]{1,40}$");

  AssessmentScoreTemplate buildCsvTemplate(List<Clo> templateClos, String part) {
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

  AssessmentScoreTemplate buildXlsxTemplate(List<Clo> templateClos) {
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

  ParsedItemsAndWeights parseItemsAndWeights(
      Map<String, Clo> cloByUpperCode, MultipartFile file, MultipartFile cloWeightsFile) {
    ParsedSheets sheets = readSheets(file, cloWeightsFile);
    CsvTextParser.ParsedCsv csv = sheets.itemsCsv();
    CsvTextParser.requireColumns(
        csv.headerIndex(), "itemCode", "bloomLevel", "cloCode", "maxScore");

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
    return new ParsedItemsAndWeights(items, cloWeights, warnings);
  }

  AssessmentImportPreviewResponse toPreviewResponse(
      String syllabusId,
      String sectionId,
      AssessmentScope scope,
      AssessmentImportMetadata metadata,
      List<String> chapterIds,
      List<AssessmentItemDto> items,
      List<AssessmentCloWeightDto> cloWeights,
      CoverageResponse coverageSummary,
      ChapterCoverageResponse chapterCoverage,
      List<String> warnings) {
    return AssessmentImportPreviewResponse.builder()
        .syllabusId(syllabusId)
        .sectionId(sectionId)
        .scope(scope)
        .code(metadata.getCode().trim())
        .name(metadata.getName().trim())
        .type(metadata.getType())
        .phase(metadata.getPhase())
        .scheduledAt(metadata.getScheduledAt())
        .chapterIds(chapterIds)
        .items(items)
        .cloWeights(cloWeights)
        .coverageSummary(coverageSummary)
        .chapterCoverage(chapterCoverage)
        .warnings(warnings)
        .build();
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

  record ParsedItemsAndWeights(
      List<AssessmentItemDto> items,
      List<AssessmentCloWeightDto> cloWeights,
      List<String> warnings) {}
}
