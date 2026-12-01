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

  private static final Pattern ASSESSMENT_CODE_PATTERN = Pattern.compile("^[A-Za-z0-9._-]{1,40}$");
  private static final Pattern ITEM_CODE_PATTERN = Pattern.compile("^[A-Za-z0-9._ -]{1,40}$");
  private static final double WEIGHT_EPSILON = 1e-6;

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
  public AssessmentScoreTemplate generateImportTemplateCsv(String syllabusId) {
    requireSyllabus(syllabusId);
    List<Clo> clos =
        cloRepository.findBySyllabusIdOrderByCodeAsc(syllabusId).stream()
            .sorted(Comparator.comparing(Clo::getCode, SyllabusChapterServiceImpl::compareCloCode))
            .toList();
    List<SyllabusChapter> chapters =
        chapterRepository.findBySyllabusIdOrderByOrderIndexAscCodeAsc(syllabusId);

    String firstClo = clos.isEmpty() ? "CLO1" : clos.get(0).getCode();
    String secondClo = clos.size() > 1 ? clos.get(1).getCode() : firstClo;
    String chapterSample =
        chapters.isEmpty()
            ? ""
            : chapters.stream()
                .limit(2)
                .map(SyllabusChapter::getCode)
                .reduce((a, b) -> a + ";" + b)
                .orElse("");

    StringBuilder sb = new StringBuilder();
    sb.append('\uFEFF');
    sb.append("itemCode,bloomLevel,cloCode,maxScore,cloWeight,chapterCodes\r\n");
    sb.append("C1,2,").append(firstClo).append(",2,0.5,").append(chapterSample).append("\r\n");
    if (!secondClo.equals(firstClo)) {
      sb.append("C2,3,").append(firstClo).append(",3,0.5,").append(chapterSample).append("\r\n");
      sb.append("C2,3,").append(secondClo).append(",2,0.5,").append(chapterSample).append("\r\n");
      sb.append("C3,4,").append(secondClo).append(",3,0.5,").append(chapterSample).append("\r\n");
    } else {
      sb.append("C2,3,").append(firstClo).append(",3,0.5,").append(chapterSample).append("\r\n");
    }

    return new AssessmentScoreTemplate(
        "assessment-matrix-template.csv", sb.toString().getBytes(StandardCharsets.UTF_8));
  }

  @Override
  public AssessmentImportPreviewResponse previewSectionImport(
      String sectionId, AssessmentImportMetadata metadata, MultipartFile file) {
    CourseSection section = requireSection(sectionId);
    validateNewAssessmentMetadata(
        metadata, AssessmentScope.SECTION, section.getSyllabusId(), sectionId);
    ParsedImport parsed =
        parseAndValidate(
            section.getSyllabusId(), sectionId, null, metadata.getChapterIds(), null, file);
    return toPreviewResponse(
        section.getSyllabusId(), sectionId, AssessmentScope.SECTION, metadata, parsed);
  }

  @Override
  public AssessmentResponse importSectionAssessment(
      String sectionId, AssessmentImportMetadata metadata, MultipartFile file) {
    CourseSection section = requireSection(sectionId);
    validateNewAssessmentMetadata(
        metadata, AssessmentScope.SECTION, section.getSyllabusId(), sectionId);
    ParsedImport parsed =
        parseAndValidate(
            section.getSyllabusId(), sectionId, null, metadata.getChapterIds(), null, file);
    return persistNewAssessment(
        section.getSyllabusId(), sectionId, AssessmentScope.SECTION, metadata, parsed);
  }

  @Override
  public AssessmentImportPreviewResponse previewTemplateImport(
      String syllabusId, AssessmentImportMetadata metadata, MultipartFile file) {
    requireSyllabus(syllabusId);
    validateNewAssessmentMetadata(metadata, AssessmentScope.SYLLABUS_TEMPLATE, syllabusId, null);
    ParsedImport parsed =
        parseAndValidate(syllabusId, null, null, metadata.getChapterIds(), null, file);
    return toPreviewResponse(syllabusId, null, AssessmentScope.SYLLABUS_TEMPLATE, metadata, parsed);
  }

  @Override
  public AssessmentResponse importTemplateAssessment(
      String syllabusId, AssessmentImportMetadata metadata, MultipartFile file) {
    requireSyllabus(syllabusId);
    validateNewAssessmentMetadata(metadata, AssessmentScope.SYLLABUS_TEMPLATE, syllabusId, null);
    ParsedImport parsed =
        parseAndValidate(syllabusId, null, null, metadata.getChapterIds(), null, file);
    return persistNewAssessment(
        syllabusId, null, AssessmentScope.SYLLABUS_TEMPLATE, metadata, parsed);
  }

  @Override
  public AssessmentImportPreviewResponse previewItemsImport(
      String assessmentId, List<String> chapterIds, MultipartFile file) {
    Assessment assessment = requireEditableAssessment(assessmentId);
    ParsedImport parsed =
        parseAndValidate(
            assessment.getSyllabusId(),
            assessment.getSectionId(),
            assessment.getId(),
            chapterIds,
            assessment.getChapterIds(),
            file);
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
      String assessmentId, List<String> chapterIds, MultipartFile file) {
    Assessment assessment = requireEditableAssessment(assessmentId);
    ParsedImport parsed =
        parseAndValidate(
            assessment.getSyllabusId(),
            assessment.getSectionId(),
            assessment.getId(),
            chapterIds,
            assessment.getChapterIds(),
            file);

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
      MultipartFile file) {
    CsvTextParser.ParsedCsv csv = CsvTextParser.read(file);
    CsvTextParser.requireColumns(
        csv.headerIndex(), "itemCode", "bloomLevel", "cloCode", "maxScore");

    Map<String, Clo> cloByUpperCode = loadCloMapByCode(syllabusId);
    Map<String, SyllabusChapter> chapterByUpperCode = loadChapterMapByCode(syllabusId);

    Map<String, ItemBuilder> itemBuilders = new LinkedHashMap<>();
    Map<String, Double> weightByCloId = new LinkedHashMap<>();
    Set<String> cloIdsWithWeight = new LinkedHashSet<>();
    Set<String> fileChapterIds = new LinkedHashSet<>();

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

      String rawWeight = CsvTextParser.cell(csv.headerIndex(), row, "cloWeight");
      if (!rawWeight.isEmpty()) {
        double weight = CsvTextParser.parseUnitDouble(rawWeight, "cloWeight", rowNum);
        Double prev = weightByCloId.putIfAbsent(clo.getId(), weight);
        if (prev != null && Math.abs(prev - weight) > WEIGHT_EPSILON) {
          throw new BusinessRuleViolationException(
              "Dòng "
                  + rowNum
                  + ": trọng số cloWeight của CLO ["
                  + clo.getCode()
                  + "] không nhất quán giữa các dòng");
        }
        cloIdsWithWeight.add(clo.getId());
      }

      String rawChapterCodes = CsvTextParser.cell(csv.headerIndex(), row, "chapterCodes");
      if (!rawChapterCodes.isEmpty()) {
        for (String token : rawChapterCodes.split("[;|]")) {
          String chCode = token.trim();
          if (chCode.isEmpty()) {
            continue;
          }
          SyllabusChapter chapter = chapterByUpperCode.get(chCode.toUpperCase(Locale.ROOT));
          if (chapter == null) {
            throw new BusinessRuleViolationException(
                "Dòng " + rowNum + ": không tìm thấy chương '" + chCode + "' trong đề cương");
          }
          fileChapterIds.add(chapter.getId());
        }
      }
    }

    if (itemBuilders.isEmpty()) {
      throw new BusinessRuleViolationException("Tệp không có câu hỏi hợp lệ nào");
    }

    List<AssessmentItemDto> items = new ArrayList<>();
    Set<String> allItemCloIds = new LinkedHashSet<>();
    int order = 1;
    for (ItemBuilder builder : itemBuilders.values()) {
      AssessmentItemDto dto = builder.toDto(order++);
      items.add(dto);
      dto.getOutcomeMappings().forEach(m -> allItemCloIds.add(m.getCloId()));
    }

    List<String> warnings = new ArrayList<>();
    List<AssessmentCloWeightDto> cloWeights = new ArrayList<>();
    if (!cloIdsWithWeight.isEmpty()) {
      if (!cloIdsWithWeight.equals(allItemCloIds)) {
        throw new BusinessRuleViolationException(
            "Khi khai báo cột cloWeight trong tệp, phải khai báo trọng số cho đầy đủ mọi CLO xuất hiện trong câu hỏi");
      }
      for (String cloId : allItemCloIds) {
        cloWeights.add(
            AssessmentCloWeightDto.builder().cloId(cloId).weight(weightByCloId.get(cloId)).build());
      }
    } else {
      warnings.add(
          "Tệp chưa khai báo cột cloWeight — cần bổ sung trọng số CLO trước khi khóa ma trận.");
    }

    List<String> resolvedChapterIds =
        resolveChapterIds(syllabusId, requestedChapterIds, fileChapterIds, fallbackChapterIds);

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

  private List<String> resolveChapterIds(
      String syllabusId,
      List<String> requestedChapterIds,
      Set<String> fileChapterIds,
      List<String> fallbackChapterIds) {
    Set<String> merged = new LinkedHashSet<>();
    if (requestedChapterIds != null) {
      merged.addAll(chapterCoverageEvaluator.validateChapterIds(syllabusId, requestedChapterIds));
    }
    merged.addAll(fileChapterIds);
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

  private Map<String, SyllabusChapter> loadChapterMapByCode(String syllabusId) {
    Map<String, SyllabusChapter> map = new HashMap<>();
    for (SyllabusChapter chapter :
        chapterRepository.findBySyllabusIdOrderByOrderIndexAscCodeAsc(syllabusId)) {
      if (chapter.getCode() != null) {
        map.put(chapter.getCode().trim().toUpperCase(Locale.ROOT), chapter);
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

    private AssessmentItemDto toDto(int orderIndex) {
      List<OutcomeMappingDto> mappings = new ArrayList<>();
      maxScoreByCloId.forEach(
          (cloId, maxScore) ->
              mappings.add(OutcomeMappingDto.builder().cloId(cloId).maxScore(maxScore).build()));
      return AssessmentItemDto.builder()
          .code(code)
          .orderIndex(orderIndex)
          .bloomLevel(bloomLevel)
          .outcomeMappings(mappings)
          .build();
    }
  }

  private record ParsedImport(
      List<String> chapterIds,
      List<AssessmentItemDto> items,
      List<AssessmentCloWeightDto> cloWeights,
      CoverageResponse coverageSummary,
      ChapterCoverageResponse chapterCoverage,
      List<String> warnings) {}
}
