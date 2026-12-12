package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CloMeasurement;
import com.hcmute.lms.lmsapi.document.CloPiLink;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.document.SyllabusChapter;
import com.hcmute.lms.lmsapi.dto.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.CloMeasurementDto;
import com.hcmute.lms.lmsapi.dto.CloResponse;
import com.hcmute.lms.lmsapi.dto.SyllabusChapterResponse;
import com.hcmute.lms.lmsapi.dto.SyllabusCsvImportResponse;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.SyllabusStatus;
import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ErrorCode;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.mapper.CloMapper;
import com.hcmute.lms.lmsapi.mapper.CloPiLinkMapper;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CloPiLinkRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.CourseRepository;
import com.hcmute.lms.lmsapi.repository.PiRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusChapterRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.service.SyllabusImportService;
import com.hcmute.lms.lmsapi.util.ImportFiles;
import com.hcmute.lms.lmsapi.util.XlsxCsvConverter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class SyllabusImportServiceImpl implements SyllabusImportService {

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

  private final CourseRepository courseRepository;
  private final SyllabusRepository syllabusRepository;
  private final CloRepository cloRepository;
  private final CloPiLinkRepository cloPiLinkRepository;
  private final PiRepository piRepository;
  private final SyllabusChapterRepository syllabusChapterRepository;
  private final AssessmentRepository assessmentRepository;
  private final CloMapper cloMapper;
  private final CloPiLinkMapper cloPiLinkMapper;
  private final AuditService auditService;

  @Override
  public AssessmentScoreTemplate generateTemplateCsv(String part) {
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

  @Override
  public AssessmentScoreTemplate generateTemplateXlsx() {
    Map<String, byte[]> sheets = new LinkedHashMap<>();
    sheets.put(SHEET_CLOS, SAMPLE_CLOS_BODY.replace("\r\n", "\n").getBytes(StandardCharsets.UTF_8));
    sheets.put(
        SHEET_CHAPTERS,
        SAMPLE_CHAPTERS_BODY.replace("\r\n", "\n").getBytes(StandardCharsets.UTF_8));
    return new AssessmentScoreTemplate(
        "syllabus-template.xlsx", XlsxCsvConverter.fromMultiSheetCsv(sheets));
  }

  @Override
  public SyllabusCsvImportResponse previewSyllabusCsv(
      String courseId,
      String version,
      String effectiveFromTermId,
      MultipartFile file,
      MultipartFile chaptersFile) {
    if (!courseRepository.existsById(courseId)) {
      throw new ResourceNotFoundException("Không tìm thấy học phần với id: " + courseId);
    }
    String trimmedVersion = version == null ? "" : version.trim();
    if (trimmedVersion.isEmpty()) {
      throw new BusinessRuleViolationException("Mã phiên bản đề cương không được để trống");
    }

    ParsedPair pair = readImportInputs(file, chaptersFile);
    ParsedSyllabusData data = parseSyllabusData(pair);

    Optional<Syllabus> existingSyllabusOpt =
        syllabusRepository.findByCourseIdAndVersion(courseId, trimmedVersion);
    if (existingSyllabusOpt.isPresent()
        && existingSyllabusOpt.get().getStatus() == SyllabusStatus.ARCHIVED) {
      throw new BusinessRuleViolationException(
          "Đề cương "
              + trimmedVersion
              + " đã được lưu trữ (ARCHIVED), hãy nhập với mã phiên bản mới");
    }

    Map<String, String> previousCloCodeById = captureExistingCloCodeMap(existingSyllabusOpt);
    List<CloPiLink> existingLinks =
        existingSyllabusOpt.isPresent()
            ? cloPiLinkRepository.findBySyllabusId(existingSyllabusOpt.get().getId())
            : List.of();
    ensureNoLinkedCloRemoved(existingLinks, previousCloCodeById, data.cloUpperCodes());

    List<SyllabusChapter> existingChapters =
        existingSyllabusOpt.isPresent()
            ? syllabusChapterRepository.findBySyllabusIdOrderByCodeAsc(
                existingSyllabusOpt.get().getId())
            : List.of();
    findRemovedChaptersAndGuardAssessments(
        existingSyllabusOpt, existingChapters, data.chapterUpperCodes());

    String existingSyllabusId = existingSyllabusOpt.map(Syllabus::getId).orElse(null);
    List<CloResponse> cloResponses = new ArrayList<>(data.clos().size());
    Map<String, CloResponse> cloByUpperCode = new LinkedHashMap<>();
    for (CloDraft d : data.clos()) {
      CloResponse cloRes =
          CloResponse.builder()
              .syllabusId(existingSyllabusId)
              .courseId(courseId)
              .code(d.code())
              .contentOriginal(d.description().isEmpty() ? null : d.description())
              .bloomLevel(d.bloomLevel())
              .measurement(CloMeasurementDto.builder().defaultPassThreshold(d.threshold()).build())
              .build();
      cloResponses.add(cloRes);
      cloByUpperCode.put(d.code().trim().toUpperCase(Locale.ROOT), cloRes);
    }

    List<SyllabusChapterResponse> chapterResponses = new ArrayList<>(data.chapters().size());
    for (ChapterDraft ch : data.chapters()) {
      List<SyllabusChapterResponse.CloBrief> briefs = new ArrayList<>();
      for (String upperCode : ch.cloUpperCodes()) {
        CloResponse cloRes = cloByUpperCode.get(upperCode);
        if (cloRes != null) {
          briefs.add(
              SyllabusChapterResponse.CloBrief.builder()
                  .code(cloRes.getCode())
                  .contentOriginal(cloRes.getContentOriginal())
                  .bloomLevel(cloRes.getBloomLevel())
                  .build());
        }
      }
      chapterResponses.add(
          SyllabusChapterResponse.builder()
              .syllabusId(existingSyllabusId)
              .code(ch.code())
              .title(ch.title())
              .description(ch.description())
              .cloIds(List.of())
              .clos(briefs)
              .build());
    }

    return SyllabusCsvImportResponse.builder()
        .syllabusId(existingSyllabusId)
        .courseId(courseId)
        .version(trimmedVersion)
        .status(SyllabusStatus.CONFIRMED)
        .cloCount(cloResponses.size())
        .chapterCount(chapterResponses.size())
        .linkCount(existingLinks.size())
        .warnings(data.warnings())
        .clos(cloResponses)
        .chapters(chapterResponses)
        .links(
            CloPiLinkServiceImpl.toEnrichedResponses(existingLinks, piRepository, cloPiLinkMapper))
        .build();
  }

  @Override
  @Transactional
  public SyllabusCsvImportResponse importSyllabusCsv(
      String courseId,
      String version,
      String effectiveFromTermId,
      MultipartFile file,
      MultipartFile chaptersFile,
      String actorId) {
    if (!courseRepository.existsById(courseId)) {
      throw new ResourceNotFoundException("Không tìm thấy học phần với id: " + courseId);
    }
    String trimmedVersion = version == null ? "" : version.trim();
    if (trimmedVersion.isEmpty()) {
      throw new BusinessRuleViolationException("Mã phiên bản đề cương không được để trống");
    }

    ParsedPair pair = readImportInputs(file, chaptersFile);
    ParsedSyllabusData data = parseSyllabusData(pair);

    Optional<Syllabus> existingSyllabusOpt =
        syllabusRepository.findByCourseIdAndVersion(courseId, trimmedVersion);
    if (existingSyllabusOpt.isPresent()
        && existingSyllabusOpt.get().getStatus() == SyllabusStatus.ARCHIVED) {
      throw new BusinessRuleViolationException(
          "Đề cương "
              + trimmedVersion
              + " đã được lưu trữ (ARCHIVED), hãy nhập với mã phiên bản mới");
    }

    Map<String, String> previousCloCodeById = captureExistingCloCodeMap(existingSyllabusOpt);
    List<CloPiLink> existingLinks =
        existingSyllabusOpt.isPresent()
            ? cloPiLinkRepository.findBySyllabusId(existingSyllabusOpt.get().getId())
            : List.of();
    ensureNoLinkedCloRemoved(existingLinks, previousCloCodeById, data.cloUpperCodes());

    List<SyllabusChapter> existingChapters =
        existingSyllabusOpt.isPresent()
            ? syllabusChapterRepository.findBySyllabusIdOrderByCodeAsc(
                existingSyllabusOpt.get().getId())
            : List.of();
    List<SyllabusChapter> removedChapters =
        findRemovedChaptersAndGuardAssessments(
            existingSyllabusOpt, existingChapters, data.chapterUpperCodes());

    Syllabus syllabus =
        resolveOrResetDraftSyllabus(
            existingSyllabusOpt, courseId, trimmedVersion, effectiveFromTermId);
    archiveOtherConfirmedSyllabi(courseId, syllabus.getId());

    List<Clo> savedClos = saveClos(syllabus.getId(), courseId, data.clos());
    Map<String, Clo> cloById = new LinkedHashMap<>();
    Map<String, Clo> cloByUpperCode = new LinkedHashMap<>();
    for (Clo clo : savedClos) {
      cloById.put(clo.getId(), clo);
      cloByUpperCode.put(clo.getCode().trim().toUpperCase(Locale.ROOT), clo);
    }

    List<SyllabusChapter> savedChapters =
        saveAndSyncChapters(
            syllabus.getId(), data.chapters(), existingChapters, removedChapters, cloByUpperCode);

    List<CloPiLink> remappedLinks =
        remapCloPiLinksAfterReimport(existingLinks, previousCloCodeById, cloByUpperCode);

    AuditLogHelper.record(
        auditService,
        AuditAction.IMPORT,
        "syllabi",
        syllabus.getId(),
        null,
        Map.of(
            "cloCount",
            savedClos.size(),
            "chapterCount",
            savedChapters.size(),
            "linkCount",
            remappedLinks.size()),
        "Import đề cương (CLO và Chương học)");

    return SyllabusCsvImportResponse.builder()
        .syllabusId(syllabus.getId())
        .courseId(courseId)
        .version(syllabus.getVersion())
        .status(syllabus.getStatus())
        .cloCount(savedClos.size())
        .chapterCount(savedChapters.size())
        .linkCount(remappedLinks.size())
        .warnings(data.warnings())
        .clos(cloMapper.toResponseList(savedClos))
        .chapters(SyllabusChapterServiceImpl.toResponses(savedChapters, cloById))
        .links(
            CloPiLinkServiceImpl.toEnrichedResponses(remappedLinks, piRepository, cloPiLinkMapper))
        .build();
  }

  private void archiveOtherConfirmedSyllabi(String courseId, String currentSyllabusId) {
    List<Syllabus> confirmedList =
        syllabusRepository.findByCourseIdAndStatus(courseId, SyllabusStatus.CONFIRMED);
    for (Syllabus other : confirmedList) {
      if (!other.getId().equals(currentSyllabusId)) {
        other.setStatus(SyllabusStatus.ARCHIVED);
        syllabusRepository.save(other);
      }
    }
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

  private Map<String, String> captureExistingCloCodeMap(Optional<Syllabus> existing) {
    if (existing.isEmpty()) {
      return Map.of();
    }
    Map<String, String> codeById = new LinkedHashMap<>();
    for (Clo clo : cloRepository.findBySyllabusIdOrderByCodeAsc(existing.get().getId())) {
      codeById.put(clo.getId(), clo.getCode());
    }
    return codeById;
  }

  private void ensureNoLinkedCloRemoved(
      List<CloPiLink> existingLinks,
      Map<String, String> previousCloCodeById,
      Set<String> newUpperCodes) {
    if (existingLinks.isEmpty()) {
      return;
    }
    for (CloPiLink link : existingLinks) {
      String oldCode = previousCloCodeById.get(link.getCloId());
      if (oldCode != null && !newUpperCodes.contains(oldCode.trim().toUpperCase(Locale.ROOT))) {
        throw new BusinessRuleViolationException(
            "Không thể gỡ bỏ CLO '"
                + oldCode
                + "' khi import lại đề cương vì đang có liên kết PI thuộc phiên bản CTĐT khác");
      }
    }
  }

  private List<SyllabusChapter> findRemovedChaptersAndGuardAssessments(
      Optional<Syllabus> existingSyllabusOpt,
      List<SyllabusChapter> existingChapters,
      Set<String> newChapterUpperCodes) {
    if (existingSyllabusOpt.isEmpty() || existingChapters.isEmpty()) {
      return List.of();
    }
    List<SyllabusChapter> removed = new ArrayList<>();
    for (SyllabusChapter existing : existingChapters) {
      String upper =
          existing.getCode() != null ? existing.getCode().trim().toUpperCase(Locale.ROOT) : "";
      if (!newChapterUpperCodes.contains(upper)) {
        removed.add(existing);
      }
    }
    if (removed.isEmpty()) {
      return List.of();
    }
    List<Assessment> assessments =
        assessmentRepository.findBySyllabusId(existingSyllabusOpt.get().getId());
    Set<String> referencedChapterIds = new HashSet<>();
    for (Assessment assessment : assessments) {
      if (assessment.getChapterIds() != null) {
        referencedChapterIds.addAll(assessment.getChapterIds());
      }
    }
    for (SyllabusChapter chapter : removed) {
      if (referencedChapterIds.contains(chapter.getId())) {
        throw new BusinessRuleViolationException(
            "Không thể xóa chương ["
                + chapter.getCode()
                + "] khi import lại đề cương vì đang được gắn vào bài đánh giá");
      }
    }
    return removed;
  }

  private List<SyllabusChapter> saveAndSyncChapters(
      String syllabusId,
      List<ChapterDraft> drafts,
      List<SyllabusChapter> existingChapters,
      List<SyllabusChapter> removedChapters,
      Map<String, Clo> cloByUpperCode) {
    Map<String, SyllabusChapter> existingByUpperCode = new LinkedHashMap<>();
    for (SyllabusChapter existing : existingChapters) {
      if (existing.getCode() != null) {
        existingByUpperCode.put(existing.getCode().trim().toUpperCase(Locale.ROOT), existing);
      }
    }

    if (!removedChapters.isEmpty()) {
      syllabusChapterRepository.deleteAll(removedChapters);
    }

    List<SyllabusChapter> toSave = new ArrayList<>();
    for (ChapterDraft draft : drafts) {
      List<String> cloIds =
          draft.cloUpperCodes().stream()
              .map(cloByUpperCode::get)
              .filter(c -> c != null)
              .map(Clo::getId)
              .toList();
      SyllabusChapter existing = existingByUpperCode.get(draft.upperCode());
      if (existing != null) {
        existing.setCode(draft.code());
        existing.setTitle(draft.title());
        existing.setDescription(draft.description());
        existing.setCloIds(cloIds);
        toSave.add(existing);
      } else {
        toSave.add(
            SyllabusChapter.builder()
                .syllabusId(syllabusId)
                .code(draft.code())
                .title(draft.title())
                .description(draft.description())
                .cloIds(cloIds)
                .build());
      }
    }
    List<SyllabusChapter> saved = syllabusChapterRepository.saveAll(toSave);
    return saved.stream()
        .sorted(
            Comparator.comparing(SyllabusChapter::getCode, Comparator.nullsLast(String::compareTo)))
        .toList();
  }

  private List<CloPiLink> remapCloPiLinksAfterReimport(
      List<CloPiLink> existingLinks,
      Map<String, String> previousCloCodeById,
      Map<String, Clo> cloByUpperCode) {
    if (existingLinks.isEmpty()) {
      return List.of();
    }
    for (CloPiLink link : existingLinks) {
      String code = previousCloCodeById.get(link.getCloId());
      Clo newClo = code != null ? cloByUpperCode.get(code.trim().toUpperCase(Locale.ROOT)) : null;
      if (newClo != null) {
        link.setCloId(newClo.getId());
      }
    }
    return cloPiLinkRepository.saveAll(existingLinks);
  }

  private Syllabus resolveOrResetDraftSyllabus(
      Optional<Syllabus> existing, String courseId, String version, String effectiveFromTermId) {
    if (existing.isPresent()) {
      Syllabus syl = existing.get();
      // Giữ nguyên clo_pi_links của các CTĐT đang liên kết; chỉ làm mới danh sách CLO rồi remap ID
      cloRepository.deleteBySyllabusId(syl.getId());
      if (effectiveFromTermId != null && !effectiveFromTermId.isBlank()) {
        syl.setEffectiveFromTermId(effectiveFromTermId.trim());
      }
      return syllabusRepository.save(syl);
    }
    return syllabusRepository.save(
        Syllabus.builder()
            .courseId(courseId)
            .version(version)
            .effectiveFromTermId(
                effectiveFromTermId != null && !effectiveFromTermId.isBlank()
                    ? effectiveFromTermId.trim()
                    : null)
            .status(SyllabusStatus.CONFIRMED)
            .build());
  }

  private List<Clo> saveClos(String syllabusId, String courseId, List<CloDraft> drafts) {
    List<Clo> entities = new ArrayList<>();
    for (CloDraft d : drafts) {
      entities.add(
          Clo.builder()
              .syllabusId(syllabusId)
              .courseId(courseId)
              .code(d.code())
              .contentOriginal(d.description().isEmpty() ? null : d.description())
              .bloomLevel(d.bloomLevel())
              .measurement(CloMeasurement.builder().defaultPassThreshold(d.threshold()).build())
              .build());
    }
    return cloRepository.saveAll(entities);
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

  private record CloDraft(String code, String description, int bloomLevel, double threshold) {}

  private record ChapterDraft(
      String code,
      String upperCode,
      String title,
      String description,
      List<String> cloUpperCodes) {}

  private record ParsedSyllabusData(
      List<CloDraft> clos,
      Set<String> cloUpperCodes,
      List<ChapterDraft> chapters,
      Set<String> chapterUpperCodes,
      List<String> warnings) {}
}
