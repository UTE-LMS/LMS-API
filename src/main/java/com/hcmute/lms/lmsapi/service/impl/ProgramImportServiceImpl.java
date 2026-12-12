package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Course;
import com.hcmute.lms.lmsapi.document.Pi;
import com.hcmute.lms.lmsapi.document.Plo;
import com.hcmute.lms.lmsapi.document.ProgramCourse;
import com.hcmute.lms.lmsapi.document.ProgramVersion;
import com.hcmute.lms.lmsapi.dto.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.PiResponse;
import com.hcmute.lms.lmsapi.dto.PloResponse;
import com.hcmute.lms.lmsapi.dto.ProgramCsvImportResponse;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.PloCategory;
import com.hcmute.lms.lmsapi.enums.ProgramVersionStatus;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.mapper.PiMapper;
import com.hcmute.lms.lmsapi.mapper.PloMapper;
import com.hcmute.lms.lmsapi.repository.CourseRepository;
import com.hcmute.lms.lmsapi.repository.PiRepository;
import com.hcmute.lms.lmsapi.repository.PloRepository;
import com.hcmute.lms.lmsapi.repository.ProgramCourseRepository;
import com.hcmute.lms.lmsapi.repository.ProgramRepository;
import com.hcmute.lms.lmsapi.repository.ProgramVersionRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.service.ProgramImportService;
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
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class ProgramImportServiceImpl implements ProgramImportService {

  private static final double WEIGHT_TOLERANCE = 1e-6;

  private final ProgramRepository programRepository;
  private final ProgramVersionRepository programVersionRepository;
  private final PloRepository ploRepository;
  private final PiRepository piRepository;
  private final ProgramCourseRepository programCourseRepository;
  private final CourseRepository courseRepository;
  private final PloMapper ploMapper;
  private final PiMapper piMapper;
  private final AuditService auditService;

  @Override
  public AssessmentScoreTemplate generateTemplateCsv() {
    String csv =
        "\uFEFF"
            + "ploCode,ploName,ploPassThreshold,ploCapabilityLevel,ploCategory,piCode,piName,piWeight,piPassThreshold,piCapabilityLevel,courseCodes\r\n"
            + "PLO1,Kiến thức nền tảng,0.6,3,GENERAL,PI1.1,Vận dụng toán học,0.5,0.6,3,OOPR230279;PRPR130179\r\n"
            + "PLO1,,,,,PI1.2,Vận dụng cơ sở ngành,0.5,0.6,3,OOPR230279\r\n";
    return new AssessmentScoreTemplate(
        "program-version-template.csv", csv.getBytes(StandardCharsets.UTF_8));
  }

  @Override
  public AssessmentScoreTemplate generateTemplateXlsx() {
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

  @Override
  public ProgramCsvImportResponse previewProgramCsv(
      String programId,
      String version,
      Integer totalCredits,
      Double durationYears,
      String applicableCohort,
      MultipartFile file) {
    if (!programRepository.existsById(programId)) {
      throw new ResourceNotFoundException("Không tìm thấy CTĐT với id: " + programId);
    }
    String trimmedVersion = version == null ? "" : version.trim();
    if (trimmedVersion.isEmpty()) {
      throw new BusinessRuleViolationException("Mã phiên bản CTĐT không được để trống");
    }

    ParsedProgramData data = readAndParseProgramFile(file);
    Optional<ProgramVersion> existing =
        programVersionRepository.findByProgramIdAndVersion(programId, trimmedVersion);
    if (existing.isPresent() && existing.get().getStatus() == ProgramVersionStatus.ARCHIVED) {
      throw new BusinessRuleViolationException(
          "Phiên bản "
              + trimmedVersion
              + " đã được lưu trữ (ARCHIVED), hãy nhập với mã phiên bản mới");
    }

    String cleanCohort =
        applicableCohort != null && !applicableCohort.trim().isEmpty()
            ? applicableCohort.trim()
            : null;
    List<String> warnings = new ArrayList<>(data.warnings());
    int courseCount = 0;
    for (String code : data.courseCodes()) {
      if (courseRepository.findByCode(code).isEmpty()) {
        warnings.add("Không tìm thấy học phần mã " + code + " trong danh mục; đã bỏ qua.");
      } else {
        courseCount++;
      }
    }

    List<PloResponse> ploResponses = new ArrayList<>(data.plos().size());
    for (PloDraft d : data.plos()) {
      ploResponses.add(
          PloResponse.builder()
              .code(d.code())
              .category(d.category())
              .contentOriginal(d.name().isEmpty() ? null : d.name())
              .contentSummary(d.name().isEmpty() ? d.code() : d.name())
              .capabilityLevelRaw(d.capabilityLevelRaw())
              .passThreshold(d.passThreshold())
              .build());
    }
    List<PiResponse> piResponses = new ArrayList<>(data.pis().size());
    for (PiDraft d : data.pis()) {
      piResponses.add(
          PiResponse.builder()
              .ploCode(d.ploCode())
              .code(d.code())
              .contentOriginal(d.name().isEmpty() ? null : d.name())
              .contentShort(d.name().isEmpty() ? d.code() : d.name())
              .capabilityLevelRaw(d.capabilityLevelRaw())
              .weight(d.weight())
              .passThreshold(d.passThreshold())
              .build());
    }

    return ProgramCsvImportResponse.builder()
        .programVersionId(existing.map(ProgramVersion::getId).orElse(null))
        .programId(programId)
        .version(trimmedVersion)
        .totalCredits(totalCredits)
        .durationYears(durationYears)
        .applicableCohort(cleanCohort)
        .status(ProgramVersionStatus.ACTIVE)
        .ploCount(ploResponses.size())
        .piCount(piResponses.size())
        .courseCount(courseCount)
        .warnings(warnings)
        .plos(ploResponses)
        .pis(piResponses)
        .build();
  }

  @Override
  @Transactional
  public ProgramCsvImportResponse importProgramCsv(
      String programId,
      String version,
      Integer totalCredits,
      Double durationYears,
      String applicableCohort,
      MultipartFile file,
      String actorId) {
    if (!programRepository.existsById(programId)) {
      throw new ResourceNotFoundException("Không tìm thấy CTĐT với id: " + programId);
    }
    String trimmedVersion = version == null ? "" : version.trim();
    if (trimmedVersion.isEmpty()) {
      throw new BusinessRuleViolationException("Mã phiên bản CTĐT không được để trống");
    }

    ParsedProgramData data = readAndParseProgramFile(file);
    String cleanCohort =
        applicableCohort != null && !applicableCohort.trim().isEmpty()
            ? applicableCohort.trim()
            : null;
    ProgramVersion pv =
        resolveOrResetDraftVersion(
            programId, trimmedVersion, totalCredits, durationYears, cleanCohort);
    archiveOtherActiveVersions(programId, pv.getId());

    List<Plo> savedPlos = savePlos(pv.getId(), data);
    Map<String, Plo> ploByCode = new LinkedHashMap<>();
    for (Plo plo : savedPlos) {
      ploByCode.put(plo.getCode(), plo);
    }

    List<Pi> savedPis = savePis(pv.getId(), data, ploByCode);
    int courseCount = saveProgramCourses(pv.getId(), data.courseCodes(), data.warnings());

    AuditLogHelper.record(
        auditService,
        AuditAction.IMPORT,
        "program_versions",
        pv.getId(),
        null,
        Map.of(
            "ploCount", savedPlos.size(), "piCount", savedPis.size(), "courseCount", courseCount),
        "Import CSV CTĐT");

    return ProgramCsvImportResponse.builder()
        .programVersionId(pv.getId())
        .programId(programId)
        .version(pv.getVersion())
        .totalCredits(pv.getTotalCredits())
        .durationYears(pv.getDurationYears())
        .applicableCohort(pv.getApplicableCohort())
        .status(pv.getStatus())
        .ploCount(savedPlos.size())
        .piCount(savedPis.size())
        .courseCount(courseCount)
        .warnings(data.warnings())
        .plos(ploMapper.toResponseList(savedPlos))
        .pis(piMapper.toResponseList(savedPis))
        .build();
  }

  private void archiveOtherActiveVersions(String programId, String currentVersionId) {
    List<ProgramVersion> activeVersions =
        programVersionRepository.findByProgramIdAndStatus(programId, ProgramVersionStatus.ACTIVE);
    for (ProgramVersion other : activeVersions) {
      if (!other.getId().equals(currentVersionId)) {
        other.setStatus(ProgramVersionStatus.ARCHIVED);
        programVersionRepository.save(other);
      }
    }
  }

  private ProgramVersion resolveOrResetDraftVersion(
      String programId,
      String version,
      Integer totalCredits,
      Double durationYears,
      String applicableCohort) {
    Optional<ProgramVersion> existing =
        programVersionRepository.findByProgramIdAndVersion(programId, version);
    if (existing.isPresent()) {
      ProgramVersion pv = existing.get();
      if (pv.getStatus() == ProgramVersionStatus.ARCHIVED) {
        throw new BusinessRuleViolationException(
            "Phiên bản " + version + " đã được lưu trữ (ARCHIVED), hãy nhập với mã phiên bản mới");
      }
      piRepository.deleteByProgramVersionId(pv.getId());
      ploRepository.deleteByProgramVersionId(pv.getId());
      programCourseRepository.deleteByProgramVersionId(pv.getId());
      if (totalCredits != null) {
        pv.setTotalCredits(totalCredits);
      }
      if (durationYears != null) {
        pv.setDurationYears(durationYears);
      }
      if (applicableCohort != null) {
        pv.setApplicableCohort(applicableCohort);
      }
      return programVersionRepository.save(pv);
    }
    return programVersionRepository.save(
        ProgramVersion.builder()
            .programId(programId)
            .version(version)
            .totalCredits(totalCredits)
            .durationYears(durationYears)
            .applicableCohort(applicableCohort)
            .status(ProgramVersionStatus.ACTIVE)
            .build());
  }

  private ParsedProgramData readAndParseProgramFile(MultipartFile file) {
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
      pis.add(new PiDraft(ploCode, piCode, piName, piWeight, piThreshold, piCapabilityLevel));
      collectCourseCodes(CsvTextParser.cell(piCsv.headerIndex(), row, "courseCodes"), courseCodes);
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
      pis.add(new PiDraft(ploCode, piCode, piName, piWeight, piThreshold, piCapabilityLevel));
      collectCourseCodes(CsvTextParser.cell(parsed.headerIndex(), row, "courseCodes"), courseCodes);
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

  private List<Plo> savePlos(String pvId, ParsedProgramData data) {
    List<Plo> entities = new ArrayList<>();
    for (PloDraft d : data.plos()) {
      entities.add(
          Plo.builder()
              .programVersionId(pvId)
              .code(d.code())
              .category(d.category())
              .contentOriginal(d.name().isEmpty() ? null : d.name())
              .contentSummary(d.name().isEmpty() ? d.code() : d.name())
              .capabilityLevelRaw(d.capabilityLevelRaw())
              .passThreshold(d.passThreshold())
              .build());
    }
    return ploRepository.saveAll(entities);
  }

  private List<Pi> savePis(String pvId, ParsedProgramData data, Map<String, Plo> ploByCode) {
    List<Pi> entities = new ArrayList<>();
    for (PiDraft d : data.pis()) {
      Plo parentPlo = ploByCode.get(d.ploCode());
      entities.add(
          Pi.builder()
              .programVersionId(pvId)
              .ploId(parentPlo.getId())
              .code(d.code())
              .contentOriginal(d.name().isEmpty() ? null : d.name())
              .contentShort(d.name().isEmpty() ? d.code() : d.name())
              .capabilityLevelRaw(d.capabilityLevelRaw())
              .weight(d.weight())
              .passThreshold(d.passThreshold())
              .build());
    }
    return piRepository.saveAll(entities);
  }

  private int saveProgramCourses(String pvId, Set<String> courseCodes, List<String> warnings) {
    List<ProgramCourse> list = new ArrayList<>();
    for (String code : courseCodes) {
      Optional<Course> found = courseRepository.findByCode(code);
      if (found.isEmpty()) {
        warnings.add("Không tìm thấy học phần mã " + code + " trong danh mục; đã bỏ qua.");
        continue;
      }
      list.add(
          ProgramCourse.builder().programVersionId(pvId).courseId(found.get().getId()).build());
    }
    return programCourseRepository.saveAll(list).size();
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

  private record PloDraft(
      String code,
      String name,
      double passThreshold,
      Integer capabilityLevelRaw,
      PloCategory category) {}

  private record PiDraft(
      String ploCode,
      String code,
      String name,
      double weight,
      double passThreshold,
      Integer capabilityLevelRaw) {}

  private record ParsedProgramData(
      List<PloDraft> plos, List<PiDraft> pis, Set<String> courseCodes, List<String> warnings) {}
}
