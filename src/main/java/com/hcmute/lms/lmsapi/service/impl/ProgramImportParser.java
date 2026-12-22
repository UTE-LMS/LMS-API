package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.enums.PloCategory;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.util.ImportFiles;
import com.hcmute.lms.lmsapi.util.XlsxCsvConverter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * Parser thuần (in-memory) đọc/sinh mẫu tệp CSV &amp; XLSX CTĐT ({@code PLOs} và {@code PIs}) cho
 * {@link ProgramImportServiceImpl}.
 */
@Component
class ProgramImportParser {

  private static final double WEIGHT_TOLERANCE = 1e-6;

  AssessmentScoreTemplate generateTemplateCsv() {
    String csv =
        "\uFEFF"
            + "ploCode,ploName,ploPassThreshold,ploCapabilityLevel,ploCategory,piCode,piName,piWeight,piPassThreshold,piCapabilityLevel,courseCodes\r\n"
            + "PLO1,Kiến thức nền tảng,0.6,3,GENERAL,PI1.1,Vận dụng toán học,0.5,0.6,3,OOPR230279;PRPR130179\r\n"
            + "PLO1,,,,,PI1.2,Vận dụng cơ sở ngành,0.5,0.6,3,OOPR230279\r\n";
    return new AssessmentScoreTemplate(
        "program-version-template.csv", csv.getBytes(StandardCharsets.UTF_8));
  }

  AssessmentScoreTemplate generateTemplateXlsx() {
    String plosCsv =
        "ploCode,ploName,ploPassThreshold,ploCapabilityLevel,ploCategory\n"
            + "PLO1,Kiến thức nền tảng,0.6,3,GENERAL\n"
            + "PLO2,Năng lực chuyên môn,0.6,4,SPECIALIZED\n";
    String pisCsv =
        "ploCode,piCode,piName,piWeight,piPassThreshold,piCapabilityLevel,courseCodes\n"
            + "PLO1,PI1.1,Vận dụng toán học,0.5,0.6,3,OOPR230279;PRPR130179\n"
            + "PLO1,PI1.2,Vận dụng cơ sở ngành,0.5,0.6,3,OOPR230279\n"
            + "PLO2,PI2.1,Thiết kế hệ thống phần mềm,1.0,0.6,4,SEPR330179\n";
    Map<String, byte[]> sheets = new LinkedHashMap<>();
    sheets.put("PLOs", plosCsv.getBytes(StandardCharsets.UTF_8));
    sheets.put("PIs", pisCsv.getBytes(StandardCharsets.UTF_8));
    return new AssessmentScoreTemplate(
        "program-version-template.xlsx", XlsxCsvConverter.fromMultiSheetCsv(sheets));
  }

  ParsedProgramData readAndParseProgramFile(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new BusinessRuleViolationException("Tệp CSV không được để trống");
    }
    if (ImportFiles.isXlsx(file.getOriginalFilename())) {
      byte[] bytes;
      try {
        bytes = file.getBytes();
      } catch (IOException ex) {
        throw new BusinessRuleViolationException("Không đọc được nội dung tệp Excel");
      }
      List<String> sheetNames = XlsxCsvConverter.getSheetNames(bytes);
      boolean hasPlos = sheetNames.stream().anyMatch(s -> "PLOs".equalsIgnoreCase(s));
      boolean hasPis = sheetNames.stream().anyMatch(s -> "PIs".equalsIgnoreCase(s));
      if (hasPlos && hasPis) {
        return parseTwoSheetWorkbook(bytes);
      }
      if (sheetNames.size() == 1) {
        CsvTextParser.ParsedCsv fallback = CsvTextParser.readBytes(XlsxCsvConverter.toCsv(bytes));
        return parseFlatProgramRows(fallback);
      }
      throw new BusinessRuleViolationException(
          "Tệp Excel nhiều trang tính cần có đủ 2 sheet 'PLOs' và 'PIs' (hoặc dùng 1 sheet theo mẫu CSV)");
    }
    return parseFlatProgramRows(CsvTextParser.read(file));
  }

  private ParsedProgramData parseTwoSheetWorkbook(byte[] xlsx) {
    CsvTextParser.ParsedCsv ploCsv =
        CsvTextParser.readBytes(XlsxCsvConverter.toCsvBySheetName(xlsx, "PLOs"));
    CsvTextParser.requireColumns(ploCsv.headerIndex(), "ploCode", "ploPassThreshold");

    Map<String, PloDraft> plos = new LinkedHashMap<>();
    for (int i = 0; i < ploCsv.rows().size(); i++) {
      int rowNum = i + 2;
      List<String> row = ploCsv.rows().get(i);
      String ploCode = CsvTextParser.cell(ploCsv.headerIndex(), row, "ploCode");
      if (ploCode.isEmpty()) {
        throw new BusinessRuleViolationException(
            "Sheet 'PLOs', dòng " + rowNum + ": thiếu ploCode");
      }
      if (plos.containsKey(ploCode)) {
        throw new BusinessRuleViolationException(
            "Sheet 'PLOs', dòng " + rowNum + ": mã PLO bị trùng: " + ploCode);
      }
      double ploThreshold =
          parseUnitDoubleInContext(
              "Sheet 'PLOs', ",
              CsvTextParser.cell(ploCsv.headerIndex(), row, "ploPassThreshold"),
              "ploPassThreshold",
              rowNum);
      String ploName = CsvTextParser.cell(ploCsv.headerIndex(), row, "ploName");
      Integer ploCapabilityLevel =
          parseCapabilityLevel(
              CsvTextParser.cell(ploCsv.headerIndex(), row, "ploCapabilityLevel"),
              "Sheet 'PLOs', dòng " + rowNum + ": ploCapabilityLevel");
      PloCategory ploCategory =
          parsePloCategory(
              CsvTextParser.cell(ploCsv.headerIndex(), row, "ploCategory"),
              "Sheet 'PLOs', dòng " + rowNum);
      plos.put(
          ploCode, new PloDraft(ploCode, ploName, ploThreshold, ploCapabilityLevel, ploCategory));
    }

    CsvTextParser.ParsedCsv piCsv =
        CsvTextParser.readBytes(XlsxCsvConverter.toCsvBySheetName(xlsx, "PIs"));
    CsvTextParser.requireColumns(
        piCsv.headerIndex(), "ploCode", "piCode", "piWeight", "piPassThreshold");

    List<PiDraft> pis = new ArrayList<>();
    Set<String> seenPiCodes = new LinkedHashSet<>();
    Set<String> courseCodes = new LinkedHashSet<>();
    List<String> warnings = new ArrayList<>();

    for (int i = 0; i < piCsv.rows().size(); i++) {
      int rowNum = i + 2;
      List<String> row = piCsv.rows().get(i);
      String ploCode = CsvTextParser.cell(piCsv.headerIndex(), row, "ploCode");
      String piCode = CsvTextParser.cell(piCsv.headerIndex(), row, "piCode");
      if (ploCode.isEmpty() || piCode.isEmpty()) {
        throw new BusinessRuleViolationException(
            "Sheet 'PIs', dòng " + rowNum + ": ploCode và piCode không được để trống");
      }
      if (!plos.containsKey(ploCode)) {
        throw new BusinessRuleViolationException(
            "Sheet 'PIs', dòng "
                + rowNum
                + ": không tìm thấy ploCode '"
                + ploCode
                + "' trong sheet 'PLOs'");
      }
      if (!seenPiCodes.add(piCode)) {
        throw new BusinessRuleViolationException(
            "Sheet 'PIs', dòng " + rowNum + ": mã PI bị trùng trong tệp: " + piCode);
      }
      double piWeight =
          parseUnitDoubleInContext(
              "Sheet 'PIs', ",
              CsvTextParser.cell(piCsv.headerIndex(), row, "piWeight"),
              "piWeight",
              rowNum);
      double piThreshold =
          parseUnitDoubleInContext(
              "Sheet 'PIs', ",
              CsvTextParser.cell(piCsv.headerIndex(), row, "piPassThreshold"),
              "piPassThreshold",
              rowNum);
      String piName = CsvTextParser.cell(piCsv.headerIndex(), row, "piName");
      Integer piCapabilityLevel =
          parseCapabilityLevel(
              CsvTextParser.cell(piCsv.headerIndex(), row, "piCapabilityLevel"),
              "Sheet 'PIs', dòng " + rowNum + ": piCapabilityLevel");
      Set<String> piCourses = new LinkedHashSet<>();
      collectCourseCodes(CsvTextParser.cell(piCsv.headerIndex(), row, "courseCodes"), piCourses);
      courseCodes.addAll(piCourses);
      pis.add(
          new PiDraft(
              ploCode, piCode, piName, piWeight, piThreshold, piCapabilityLevel, piCourses));
    }

    validatePloWeightSums(plos.keySet(), pis);
    return new ParsedProgramData(new ArrayList<>(plos.values()), pis, courseCodes, warnings);
  }

  private ParsedProgramData parseFlatProgramRows(CsvTextParser.ParsedCsv parsed) {
    CsvTextParser.requireColumns(
        parsed.headerIndex(),
        "ploCode",
        "ploPassThreshold",
        "piCode",
        "piWeight",
        "piPassThreshold");

    Map<String, PloDraft> plos = new LinkedHashMap<>();
    List<PiDraft> pis = new ArrayList<>();
    Set<String> seenPiCodes = new LinkedHashSet<>();
    Set<String> courseCodes = new LinkedHashSet<>();
    List<String> warnings = new ArrayList<>();

    for (int i = 0; i < parsed.rows().size(); i++) {
      int rowNum = i + 2;
      List<String> row = parsed.rows().get(i);
      String ploCode = CsvTextParser.cell(parsed.headerIndex(), row, "ploCode");
      String piCode = CsvTextParser.cell(parsed.headerIndex(), row, "piCode");
      if (ploCode.isEmpty() || piCode.isEmpty()) {
        throw new BusinessRuleViolationException(
            "Dòng " + rowNum + ": ploCode và piCode không được để trống");
      }

      String rawPloName = CsvTextParser.cell(parsed.headerIndex(), row, "ploName");
      String rawPloThreshold = CsvTextParser.cell(parsed.headerIndex(), row, "ploPassThreshold");
      String rawPloCapability = CsvTextParser.cell(parsed.headerIndex(), row, "ploCapabilityLevel");
      String rawPloCategory = CsvTextParser.cell(parsed.headerIndex(), row, "ploCategory");

      PloDraft existingPlo = plos.get(ploCode);
      if (existingPlo == null) {
        double ploThreshold =
            CsvTextParser.parseUnitDouble(rawPloThreshold, "ploPassThreshold", rowNum);
        Integer ploCapabilityLevel =
            parseCapabilityLevel(rawPloCapability, "Dòng " + rowNum + ": ploCapabilityLevel");
        PloCategory ploCategory = parsePloCategory(rawPloCategory, "Dòng " + rowNum);
        plos.put(
            ploCode,
            new PloDraft(ploCode, rawPloName, ploThreshold, ploCapabilityLevel, ploCategory));
      } else {
        validateInheritedPloRow(
            existingPlo,
            ploCode,
            rowNum,
            rawPloName,
            rawPloThreshold,
            rawPloCapability,
            rawPloCategory);
      }

      double piWeight =
          CsvTextParser.parseUnitDouble(
              CsvTextParser.cell(parsed.headerIndex(), row, "piWeight"), "piWeight", rowNum);
      double piThreshold =
          CsvTextParser.parseUnitDouble(
              CsvTextParser.cell(parsed.headerIndex(), row, "piPassThreshold"),
              "piPassThreshold",
              rowNum);

      if (!seenPiCodes.add(piCode)) {
        throw new BusinessRuleViolationException(
            "Dòng " + rowNum + ": mã PI bị trùng trong tệp: " + piCode);
      }
      String piName = CsvTextParser.cell(parsed.headerIndex(), row, "piName");
      Integer piCapabilityLevel =
          parseCapabilityLevel(
              CsvTextParser.cell(parsed.headerIndex(), row, "piCapabilityLevel"),
              "Dòng " + rowNum + ": piCapabilityLevel");
      Set<String> piCourses = new LinkedHashSet<>();
      collectCourseCodes(CsvTextParser.cell(parsed.headerIndex(), row, "courseCodes"), piCourses);
      courseCodes.addAll(piCourses);
      pis.add(
          new PiDraft(
              ploCode, piCode, piName, piWeight, piThreshold, piCapabilityLevel, piCourses));
    }

    validatePloWeightSums(plos.keySet(), pis);
    return new ParsedProgramData(new ArrayList<>(plos.values()), pis, courseCodes, warnings);
  }

  private void validateInheritedPloRow(
      PloDraft first,
      String ploCode,
      int rowNum,
      String rawPloName,
      String rawPloThreshold,
      String rawPloCapability,
      String rawPloCategory) {
    if (!rawPloName.isEmpty() && !rawPloName.equals(first.name())) {
      throw new BusinessRuleViolationException(
          "Dòng " + rowNum + ": cột 'ploName' của " + ploCode + " không khớp với dòng đầu tiên");
    }
    if (!rawPloThreshold.isEmpty()) {
      double parsedThreshold =
          CsvTextParser.parseUnitDouble(rawPloThreshold, "ploPassThreshold", rowNum);
      if (Math.abs(parsedThreshold - first.passThreshold()) > WEIGHT_TOLERANCE) {
        throw new BusinessRuleViolationException(
            "Dòng "
                + rowNum
                + ": cột 'ploPassThreshold' của "
                + ploCode
                + " không khớp với dòng đầu tiên");
      }
    }
    if (!rawPloCapability.isEmpty()) {
      Integer parsedLevel =
          parseCapabilityLevel(rawPloCapability, "Dòng " + rowNum + ": ploCapabilityLevel");
      if (!Objects.equals(parsedLevel, first.capabilityLevelRaw())) {
        throw new BusinessRuleViolationException(
            "Dòng "
                + rowNum
                + ": cột 'ploCapabilityLevel' của "
                + ploCode
                + " không khớp với dòng đầu tiên");
      }
    }
    if (!rawPloCategory.isEmpty()) {
      PloCategory parsedCat = parsePloCategory(rawPloCategory, "Dòng " + rowNum);
      if (parsedCat != first.category()) {
        throw new BusinessRuleViolationException(
            "Dòng "
                + rowNum
                + ": cột 'ploCategory' của "
                + ploCode
                + " không khớp với dòng đầu tiên");
      }
    }
  }

  private static void collectCourseCodes(String rawCourses, Set<String> courseCodes) {
    if (rawCourses == null || rawCourses.isEmpty()) {
      return;
    }
    for (String token : rawCourses.split("[;|]")) {
      String code = token.trim();
      if (!code.isEmpty()) {
        courseCodes.add(code);
      }
    }
  }

  private static double parseUnitDoubleInContext(
      String prefix, String raw, String fieldLabel, int rowNum) {
    try {
      return CsvTextParser.parseUnitDouble(raw, fieldLabel, rowNum);
    } catch (BusinessRuleViolationException ex) {
      throw new BusinessRuleViolationException(prefix + ex.getMessage());
    }
  }

  private void validatePloWeightSums(Set<String> ploCodes, List<PiDraft> pis) {
    Map<String, Double> sums = new LinkedHashMap<>();
    for (String code : ploCodes) {
      sums.put(code, 0.0);
    }
    for (PiDraft pi : pis) {
      sums.computeIfPresent(pi.ploCode(), (k, v) -> v + pi.weight());
    }
    for (Map.Entry<String, Double> entry : sums.entrySet()) {
      if (Math.abs(entry.getValue() - 1.0) > WEIGHT_TOLERANCE) {
        throw new BusinessRuleViolationException(
            "Tổng trọng số PI của "
                + entry.getKey()
                + " phải bằng 1.0, hiện là "
                + entry.getValue());
      }
    }
  }

  private Integer parseCapabilityLevel(String raw, String contextLabel) {
    if (raw == null || raw.isEmpty()) {
      return null;
    }
    try {
      int level = Integer.parseInt(raw);
      if (level < 1 || level > 6) {
        throw new BusinessRuleViolationException(
            contextLabel + " phải nằm trong [1, 6], nhận được " + raw);
      }
      return level;
    } catch (NumberFormatException ex) {
      throw new BusinessRuleViolationException(
          contextLabel + ": giá trị số nguyên không hợp lệ: " + raw);
    }
  }

  private PloCategory parsePloCategory(String raw, String rowPrefix) {
    if (raw == null || raw.isEmpty()) {
      return null;
    }
    try {
      return PloCategory.valueOf(raw.trim().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException ex) {
      throw new BusinessRuleViolationException(
          rowPrefix
              + ": ploCategory không hợp lệ ("
              + raw
              + "), chỉ chấp nhận GENERAL, SPECIALIZED hoặc UNSPECIFIED");
    }
  }

  record PloDraft(
      String code,
      String name,
      double passThreshold,
      Integer capabilityLevelRaw,
      PloCategory category) {}

  record PiDraft(
      String ploCode,
      String code,
      String name,
      double weight,
      double passThreshold,
      Integer capabilityLevelRaw,
      Set<String> courseCodes) {}

  record ParsedProgramData(
      List<PloDraft> plos, List<PiDraft> pis, Set<String> courseCodes, List<String> warnings) {}
}
