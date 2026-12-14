package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.CoverageSummary;
import com.hcmute.lms.lmsapi.document.SyllabusChapter;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentCloWeightDto;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentImportMetadata;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentImportPreviewResponse;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentItemDto;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentResponse;
import com.hcmute.lms.lmsapi.dto.assessment.ChapterCoverageResponse;
import com.hcmute.lms.lmsapi.dto.assessment.CoverageResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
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
  private final AssessmentImportParser importParser;

  @Override
  public AssessmentScoreTemplate generateImportTemplateCsv(
      String syllabusId, List<String> chapterIds, String part) {
    List<Clo> templateClos = resolveTemplateClos(syllabusId, chapterIds);
    return importParser.buildCsvTemplate(templateClos, part);
  }

  @Override
  public AssessmentScoreTemplate generateImportTemplateXlsx(
      String syllabusId, List<String> chapterIds) {
    List<Clo> templateClos = resolveTemplateClos(syllabusId, chapterIds);
    return importParser.buildXlsxTemplate(templateClos);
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
    return importParser.toPreviewResponse(
        section.getSyllabusId(),
        sectionId,
        AssessmentScope.SECTION,
        metadata,
        parsed.chapterIds(),
        parsed.items(),
        parsed.cloWeights(),
        parsed.coverageSummary(),
        parsed.chapterCoverage(),
        parsed.warnings());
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
    return importParser.toPreviewResponse(
        syllabusId,
        null,
        AssessmentScope.SYLLABUS_TEMPLATE,
        metadata,
        parsed.chapterIds(),
        parsed.items(),
        parsed.cloWeights(),
        parsed.coverageSummary(),
        parsed.chapterCoverage(),
        parsed.warnings());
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
    return importParser.toPreviewResponse(
        assessment.getSyllabusId(),
        assessment.getSectionId(),
        assessment.getScope(),
        meta,
        parsed.chapterIds(),
        parsed.items(),
        parsed.cloWeights(),
        parsed.coverageSummary(),
        parsed.chapterCoverage(),
        parsed.warnings());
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
    Map<String, Clo> cloByUpperCode = loadCloMapByCode(syllabusId);
    AssessmentImportParser.ParsedItemsAndWeights raw =
        importParser.parseItemsAndWeights(cloByUpperCode, file, cloWeightsFile);
    List<AssessmentItemDto> items = raw.items();
    List<AssessmentCloWeightDto> cloWeights = raw.cloWeights();
    List<String> warnings = new ArrayList<>(raw.warnings());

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

  private record ParsedImport(
      List<String> chapterIds,
      List<AssessmentItemDto> items,
      List<AssessmentCloWeightDto> cloWeights,
      CoverageResponse coverageSummary,
      ChapterCoverageResponse chapterCoverage,
      List<String> warnings) {}
}
