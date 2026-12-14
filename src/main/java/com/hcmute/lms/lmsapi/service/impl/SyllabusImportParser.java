package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ErrorCode;
import com.hcmute.lms.lmsapi.util.ImportFiles;
import com.hcmute.lms.lmsapi.util.XlsxCsvConverter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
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
 * Parser thuần (in-memory) đọc/sinh mẫu tệp CSV &amp; XLSX đề cương ({@code CLOs} và {@code
 * Chapters}) cho {@link SyllabusImportServiceImpl}.
 */
@Component
class SyllabusImportParser {

  static final String SHEET_CLOS = "CLOs";
  static final String SHEET_CHAPTERS = "Chapters";

  private static final Pattern CHAPTER_CODE_PATTERN = Pattern.compile("^[A-Za-z0-9._-]{1,40}$");
  private static final int MAX_TITLE_LENGTH = 255;
  private static final int MAX_DESCRIPTION_LENGTH = 1000;

  private static final String SAMPLE_CLOS_BODY =
      "cloCode,cloDescription,bloomLevel,defaultPassThreshold\r\n"
          + "CLO1,Hiểu và vận dụng lập trình hướng đối tượng,2,0.6\r\n"
          + "CLO2,Áp dụng thiết kế lớp và kế thừa,3,0.6\r\n"
          + "CLO3,Phân tích bài toán thực tế,4,0.6\r\n";

  private static final String SAMPLE_CHAPTERS_BODY =
      "code,title,description,cloCodes\r\n"
          + "CH1,Chương 1: Tổng quan,Giới thiệu các khái niệm nền tảng,CLO1\r\n"
          + "CH2,Chương 2: Thiết kế và kế thừa,Nội dung áp dụng thiết kế lớp,CLO1;CLO2\r\n"
          + "CH3,Chương 3: Phân tích bài toán,Bài tập tổng hợp thực tế,CLO3\r\n";

  AssessmentScoreTemplate generateTemplateCsv(String part) {
    String normalizedPart =
        part == null || part.isBlank() ? "clos" : part.trim().toLowerCase(Locale.ROOT);
    return switch (normalizedPart) {
      case "clos" ->
          new AssessmentScoreTemplate(
              "syllabus-clo-template.csv",
              ("\uFEFF" + SAMPLE_CLOS_BODY).getBytes(StandardCharsets.UTF_8));
      case "chapters" ->
          new AssessmentScoreTemplate(
              "syllabus-chapters-template.csv",
              ("\uFEFF" + SAMPLE_CHAPTERS_BODY).getBytes(StandardCharsets.UTF_8));
      default ->
          throw new AppException(
              ErrorCode.VALIDATION_ERROR,
              HttpStatus.BAD_REQUEST,
              "Tham số part không hợp lệ: " + part + " (chỉ nhận clos hoặc chapters)");
    };
  }

  AssessmentScoreTemplate generateTemplateXlsx() {
    Map<String, byte[]> sheets = new LinkedHashMap<>();
    sheets.put(SHEET_CLOS, SAMPLE_CLOS_BODY.replace("\r\n", "\n").getBytes(StandardCharsets.UTF_8));
    sheets.put(
        SHEET_CHAPTERS,
        SAMPLE_CHAPTERS_BODY.replace("\r\n", "\n").getBytes(StandardCharsets.UTF_8));
    return new AssessmentScoreTemplate(
        "syllabus-template.xlsx", XlsxCsvConverter.fromMultiSheetCsv(sheets));
  }

  ParsedSyllabusData parse(MultipartFile file, MultipartFile chaptersFile) {
    ParsedPair pair = readImportInputs(file, chaptersFile);
    return parseSyllabusData(pair);
  }

  private ParsedPair readImportInputs(MultipartFile file, MultipartFile chaptersFile) {
    if (file == null || file.isEmpty()) {
      throw new BusinessRuleViolationException("Tệp đề cương (CLO) không được để trống");
    }
    String fileName = file.getOriginalFilename();
    if (isLegacyXls(fileName)) {
      ImportFiles.toCsvBytes(file);
    }
    if (chaptersFile != null
        && !chaptersFile.isEmpty()
        && isLegacyXls(chaptersFile.getOriginalFilename())) {
      ImportFiles.toCsvBytes(chaptersFile);
    }

    if (ImportFiles.isXlsx(fileName)) {
      if (chaptersFile != null && !chaptersFile.isEmpty()) {
        throw new BusinessRuleViolationException(
            "Khi import bằng tệp Excel (.xlsx), dữ liệu CLO và Chương đã gộp chung 2 sheet nên không gửi kèm tệp chaptersFile");
      }
      byte[] bytes;
      try {
        bytes = file.getBytes();
      } catch (IOException ex) {
        throw new AppException(
            ErrorCode.VALIDATION_ERROR,
            HttpStatus.BAD_REQUEST,
            "Không đọc được nội dung tệp Excel");
      }
      if (bytes.length < 2 || bytes[0] != 'P' || bytes[1] != 'K') {
        throw new AppException(
            ErrorCode.VALIDATION_ERROR,
            HttpStatus.BAD_REQUEST,
            "Tệp có đuôi .xlsx nhưng nội dung không phải tệp Excel .xlsx hợp lệ");
      }
      List<String> sheetNames = XlsxCsvConverter.getSheetNames(bytes);
      boolean hasClos = sheetNames.stream().anyMatch(SHEET_CLOS::equalsIgnoreCase);
      boolean hasChapters = sheetNames.stream().anyMatch(SHEET_CHAPTERS::equalsIgnoreCase);
      if (!hasClos || !hasChapters) {
        throw new BusinessRuleViolationException(
            "Tệp Excel nhập đề cương phải có đủ 2 sheet 'CLOs' và 'Chapters'");
      }
      CsvTextParser.ParsedCsv closCsv =
          CsvTextParser.readBytes(XlsxCsvConverter.toCsvBySheetName(bytes, SHEET_CLOS));
      CsvTextParser.ParsedCsv chaptersCsv =
          CsvTextParser.readBytes(XlsxCsvConverter.toCsvBySheetName(bytes, SHEET_CHAPTERS));
      return new ParsedPair(closCsv, chaptersCsv, "Sheet 'CLOs', ", "Sheet 'Chapters', ");
    }

    if (chaptersFile == null || chaptersFile.isEmpty()) {
      throw new BusinessRuleViolationException(
          "Khi import bằng CSV, phải tải lên đồng thời tệp CLO (file) và tệp Chương học (chaptersFile)");
    }
    if (ImportFiles.isXlsx(chaptersFile.getOriginalFilename())) {
      throw new BusinessRuleViolationException(
          "Tệp Chương (chaptersFile) phải là định dạng CSV khi tệp CLO là CSV");
    }
    CsvTextParser.ParsedCsv closCsv = CsvTextParser.read(file);
    CsvTextParser.ParsedCsv chaptersCsv = CsvTextParser.read(chaptersFile);
    return new ParsedPair(closCsv, chaptersCsv, "Tệp CLO, ", "Tệp Chương, ");
  }

  private boolean isLegacyXls(String fileName) {
    return fileName != null && fileName.toLowerCase(Locale.ROOT).endsWith(".xls");
  }

  private ParsedSyllabusData parseSyllabusData(ParsedPair pair) {
    CsvTextParser.ParsedCsv closCsv = pair.closCsv();
    CsvTextParser.requireColumns(
        closCsv.headerIndex(), "cloCode", "bloomLevel", "defaultPassThreshold");

    Map<String, CloDraft> closByUpper = new LinkedHashMap<>();
    for (int i = 0; i < closCsv.rows().size(); i++) {
      int rowNum = i + 2;
      List<String> row = closCsv.rows().get(i);
      String cloCode = CsvTextParser.cell(closCsv.headerIndex(), row, "cloCode");
      if (cloCode.isEmpty()) {
        throw new BusinessRuleViolationException(
            pair.cloPrefix() + "dòng " + rowNum + ": thiếu cloCode");
      }
      String upperCloCode = cloCode.toUpperCase(Locale.ROOT);
      if (closByUpper.containsKey(upperCloCode)) {
        throw new BusinessRuleViolationException(
            pair.cloPrefix() + "dòng " + rowNum + ": mã CLO bị trùng trong tệp: " + cloCode);
      }
      int bloomLevel =
          CsvTextParser.parseIntOrDefault(
              CsvTextParser.cell(closCsv.headerIndex(), row, "bloomLevel"), 0);
      if (bloomLevel < 1 || bloomLevel > 6) {
        throw new BusinessRuleViolationException(
            pair.cloPrefix() + "dòng " + rowNum + ": bloomLevel phải nằm trong [1, 6]");
      }
      double threshold =
          parseUnitDoubleInContext(
              pair.cloPrefix(),
              CsvTextParser.cell(closCsv.headerIndex(), row, "defaultPassThreshold"),
              "defaultPassThreshold",
              rowNum);
      String desc = CsvTextParser.cell(closCsv.headerIndex(), row, "cloDescription");
      closByUpper.put(upperCloCode, new CloDraft(cloCode, desc, bloomLevel, threshold));
    }

    CsvTextParser.ParsedCsv chaptersCsv = pair.chaptersCsv();
    CsvTextParser.requireColumns(chaptersCsv.headerIndex(), "code", "title", "cloCodes");
    boolean hasDescriptionCol = chaptersCsv.headerIndex().containsKey("description");

    Map<String, ChapterDraft> chaptersByUpper = new LinkedHashMap<>();
    Set<String> assignedCloUpperCodes = new HashSet<>();

    for (int i = 0; i < chaptersCsv.rows().size(); i++) {
      int rowNum = i + 2;
      List<String> row = chaptersCsv.rows().get(i);

      String code = CsvTextParser.cell(chaptersCsv.headerIndex(), row, "code");
      if (code.isEmpty() || !CHAPTER_CODE_PATTERN.matcher(code).matches()) {
        throw new BusinessRuleViolationException(
            pair.chapterPrefix()
                + "dòng "
                + rowNum
                + ": mã chương không hợp lệ (chỉ gồm chữ cái, số, dấu chấm, gạch ngang, gạch dưới, 1-40 ký tự): '"
                + code
                + "'");
      }
      String upperCode = code.toUpperCase(Locale.ROOT);
      if (chaptersByUpper.containsKey(upperCode)) {
        throw new BusinessRuleViolationException(
            pair.chapterPrefix() + "dòng " + rowNum + ": mã chương [" + code + "] bị trùng");
      }

      String title = CsvTextParser.cell(chaptersCsv.headerIndex(), row, "title");
      if (title.isEmpty()) {
        throw new BusinessRuleViolationException(
            pair.chapterPrefix() + "dòng " + rowNum + ": tên chương không được để trống");
      }
      if (title.length() > MAX_TITLE_LENGTH) {
        throw new BusinessRuleViolationException(
            pair.chapterPrefix()
                + "dòng "
                + rowNum
                + ": tên chương tối đa "
                + MAX_TITLE_LENGTH
                + " ký tự");
      }

      String description = null;
      if (hasDescriptionCol) {
        description =
            normalizeOptional(CsvTextParser.cell(chaptersCsv.headerIndex(), row, "description"));
        if (description != null && description.length() > MAX_DESCRIPTION_LENGTH) {
          throw new BusinessRuleViolationException(
              pair.chapterPrefix()
                  + "dòng "
                  + rowNum
                  + ": mô tả chương tối đa "
                  + MAX_DESCRIPTION_LENGTH
                  + " ký tự");
        }
      }

      List<String> cloUpperCodes =
          resolveAndValidateChapterClos(
              pair.chapterPrefix(),
              rowNum,
              code,
              CsvTextParser.cell(chaptersCsv.headerIndex(), row, "cloCodes"),
              closByUpper);
      assignedCloUpperCodes.addAll(cloUpperCodes);

      chaptersByUpper.put(
          upperCode, new ChapterDraft(code, upperCode, title, description, cloUpperCodes));
    }

    List<String> unassignedCloCodes = new ArrayList<>();
    for (Map.Entry<String, CloDraft> entry : closByUpper.entrySet()) {
      if (!assignedCloUpperCodes.contains(entry.getKey())) {
        unassignedCloCodes.add(entry.getValue().code());
      }
    }
    if (!unassignedCloCodes.isEmpty()) {
      throw new BusinessRuleViolationException(
          "Các CLO sau chưa được gán vào chương nào trong đề cương: "
              + String.join(", ", unassignedCloCodes));
    }

    return new ParsedSyllabusData(
        new ArrayList<>(closByUpper.values()),
        closByUpper.keySet(),
        new ArrayList<>(chaptersByUpper.values()),
        chaptersByUpper.keySet(),
        List.of());
  }

  private List<String> resolveAndValidateChapterClos(
      String prefix,
      int rowNum,
      String chapterCode,
      String rawCloCodes,
      Map<String, CloDraft> closByUpper) {
    Set<String> cloUpperCodes = new LinkedHashSet<>();
    if (rawCloCodes != null && !rawCloCodes.isBlank()) {
      for (String token : rawCloCodes.split("[;|,]")) {
        String trimmed = token.trim();
        if (trimmed.isEmpty()) {
          continue;
        }
        String upper = trimmed.toUpperCase(Locale.ROOT);
        if (!closByUpper.containsKey(upper)) {
          throw new BusinessRuleViolationException(
              prefix
                  + "dòng "
                  + rowNum
                  + ": không tìm thấy CLO '"
                  + trimmed
                  + "' trong danh sách CLO của đề cương");
        }
        cloUpperCodes.add(upper);
      }
    }
    if (cloUpperCodes.isEmpty()) {
      throw new BusinessRuleViolationException(
          prefix
              + "dòng "
              + rowNum
              + ": chương ["
              + chapterCode
              + "] bắt buộc phải gán ít nhất 1 CLO");
    }
    return new ArrayList<>(cloUpperCodes);
  }

  private double parseUnitDoubleInContext(
      String prefix, String raw, String fieldLabel, int rowNum) {
    try {
      return CsvTextParser.parseUnitDouble(raw, fieldLabel, rowNum);
    } catch (BusinessRuleViolationException ex) {
      throw new BusinessRuleViolationException(prefix + ex.getMessage());
    }
  }

  private static String normalizeOptional(String value) {
    if (value == null) {
      return null;
    }
    String trimmed = value.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }

  private record ParsedPair(
      CsvTextParser.ParsedCsv closCsv,
      CsvTextParser.ParsedCsv chaptersCsv,
      String cloPrefix,
      String chapterPrefix) {}

  record CloDraft(String code, String description, int bloomLevel, double threshold) {}

  record ChapterDraft(
      String code,
      String upperCode,
      String title,
      String description,
      List<String> cloUpperCodes) {}

  record ParsedSyllabusData(
      List<CloDraft> clos,
      Set<String> cloUpperCodes,
      List<ChapterDraft> chapters,
      Set<String> chapterUpperCodes,
      List<String> warnings) {}
}
