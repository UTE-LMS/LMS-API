package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentCloWeight;
import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.AuditEntity;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.dto.AssessmentItemDto;
import com.hcmute.lms.lmsapi.dto.AssessmentItemsRequest;
import com.hcmute.lms.lmsapi.dto.AssessmentRequest;
import com.hcmute.lms.lmsapi.dto.AssessmentResponse;
import com.hcmute.lms.lmsapi.dto.AssessmentScoreItemResponse;
import com.hcmute.lms.lmsapi.dto.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.AssessmentUpdateRequest;
import com.hcmute.lms.lmsapi.dto.CoverageResponse;
import com.hcmute.lms.lmsapi.dto.PageResponse;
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
import com.hcmute.lms.lmsapi.repository.ScoreRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.service.AssessmentService;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class AssessmentServiceImpl implements AssessmentService {

  private final AssessmentRepository assessmentRepository;
  private final SyllabusRepository syllabusRepository;
  private final CourseSectionRepository sectionRepository;
  private final CloRepository cloRepository;
  private final ScoreRepository scoreRepository;
  private final AssessmentItemValidator itemValidator;
  private final AssessmentCoverageCalculator coverageCalculator;
  private final AssessmentChapterCoverageEvaluator chapterCoverageEvaluator;
  private final AssessmentMapper assessmentMapper;
  private final AuditService auditService;
  private final AssessmentScoreQueryHelper scoreQueryHelper;

  @Override
  public List<AssessmentResponse> getTemplates(String syllabusId) {
    requireSyllabus(syllabusId);
    return toEnrichedResponses(
        assessmentRepository.findBySyllabusIdAndScopeOrderByCodeAsc(
            syllabusId, AssessmentScope.SYLLABUS_TEMPLATE));
  }

  @Override
  public AssessmentResponse createTemplate(String syllabusId, AssessmentRequest request) {
    requireSyllabus(syllabusId);
    if (request.getTemplateId() != null) {
      throw new BusinessRuleViolationException("templateId chỉ dùng khi tạo bài đánh giá cho lớp");
    }
    String code = request.getCode().trim();
    if (assessmentRepository.existsBySyllabusIdAndScopeAndCode(
        syllabusId, AssessmentScope.SYLLABUS_TEMPLATE, code)) {
      throw duplicateCode(code);
    }

    Assessment assessment =
        newAssessment(
            AssessmentScope.SYLLABUS_TEMPLATE, syllabusId, null, request, null, request.getItems());
    return save(assessment, code);
  }

  @Override
  public List<AssessmentResponse> getSectionAssessments(String sectionId) {
    requireSection(sectionId);
    return toEnrichedResponses(assessmentRepository.findBySectionIdOrderByCodeAsc(sectionId));
  }

  @Override
  public AssessmentResponse createSectionAssessment(String sectionId, AssessmentRequest request) {
    CourseSection section = requireSection(sectionId);
    String syllabusId = section.getSyllabusId();
    String code = request.getCode().trim();
    if (assessmentRepository.existsBySyllabusIdAndSectionIdAndCode(syllabusId, sectionId, code)) {
      throw duplicateCode(code);
    }

    Assessment template = null;
    List<AssessmentItemDto> itemDtos = request.getItems();
    if (request.getTemplateId() != null) {
      if (request.getItems() != null && !request.getItems().isEmpty()) {
        throw new BusinessRuleViolationException(
            "Chỉ chọn một trong hai: sao chép từ khung (templateId) hoặc tự khai báo items");
      }
      template = requireTemplateOf(syllabusId, request.getTemplateId());
      itemDtos = assessmentMapper.toCopyDtos(template.getItems());
    }

    Assessment assessment =
        newAssessment(AssessmentScope.SECTION, syllabusId, sectionId, request, template, itemDtos);
    return save(assessment, code);
  }

  @Override
  public AssessmentResponse getAssessment(String id) {
    return toEnrichedResponse(requireAssessment(id));
  }

  @Override
  public AssessmentResponse updateAssessment(String id, AssessmentUpdateRequest request) {
    Assessment assessment = requireAssessment(id);
    requireEditable(assessment);

    assessment.setName(request.getName().trim());
    assessment.setType(request.getType());
    assessment.setPhase(request.getPhase());
    assessment.setScheduledAt(request.getScheduledAt());

    if (request.getChapterIds() != null) {
      assessment.setChapterIds(
          chapterCoverageEvaluator.validateChapterIds(
              assessment.getSyllabusId(), request.getChapterIds()));
    }

    if (request.getCloWeights() != null) {
      itemValidator.validateCloWeights(
          assessment.getSyllabusId(),
          assessment.getSectionId(),
          assessment.getId(),
          request.getCloWeights(),
          assessmentMapper.toCopyDtos(assessment.getItems()));
      assessment.setCloWeights(assessmentMapper.toCloWeights(request.getCloWeights()));
    }

    Assessment saved = assessmentRepository.save(assessment);
    log.info("Cập nhật bài đánh giá id=[{}] mã [{}]", saved.getId(), saved.getCode());
    AuditLogHelper.record(
        auditService, AuditAction.UPDATE, "assessments", saved.getId(), null, saved, null);
    return toEnrichedResponse(saved);
  }

  @Override
  public AssessmentResponse replaceItems(String id, AssessmentItemsRequest request) {
    Assessment assessment = requireAssessment(id);
    requireEditable(assessment);

    itemValidator.validate(assessment.getSyllabusId(), request.getItems());
    if (assessment.getCloWeights() != null && !assessment.getCloWeights().isEmpty()) {
      itemValidator.validateCloWeights(
          assessment.getSyllabusId(),
          assessment.getSectionId(),
          assessment.getId(),
          assessmentMapper.toCloWeightDtos(assessment.getCloWeights()),
          request.getItems());
    }

    List<AssessmentItem> items = assessmentMapper.toItems(request.getItems());
    assessment.setItems(items);
    assessment.setCoverageSummary(coverageCalculator.compute(items));

    Assessment saved = assessmentRepository.save(assessment);
    log.info(
        "Thay items bài đánh giá id=[{}] mã [{}]: {} phần tử",
        saved.getId(),
        saved.getCode(),
        items.size());
    AuditLogHelper.record(
        auditService, AuditAction.UPDATE, "assessments", saved.getId(), null, saved, null);
    return toEnrichedResponse(saved);
  }

  @Override
  public CoverageResponse getCoverage(String id) {
    Assessment assessment = requireAssessment(id);
    var summary = coverageCalculator.compute(assessment.getItems());

    Map<String, String> cloCodes = new HashMap<>();
    cloRepository
        .findAllById(summary.getByClo().stream().map(c -> c.getCloId()).toList())
        .forEach(clo -> cloCodes.put(clo.getId(), clo.getCode()));
    CoverageResponse response = assessmentMapper.toCoverageResponse(summary, cloCodes);
    response.setChapterCoverage(
        chapterCoverageEvaluator.evaluateForItems(
            assessment.getSyllabusId(), assessment.getChapterIds(), assessment.getItems()));
    return response;
  }

  @Override
  public AssessmentResponse lock(String id, String actorId) {
    Assessment assessment = requireAssessment(id);
    if (assessment.getScope() != AssessmentScope.SECTION) {
      throw new BusinessRuleViolationException(
          "Chỉ bài đánh giá bản lớp (SECTION) mới thực hiện khóa ma trận đề");
    }
    if (assessment.getStatus() != AssessmentStatus.DRAFT) {
      throw new BusinessRuleViolationException(
          "Chỉ bài đánh giá ở trạng thái DRAFT mới có thể khóa");
    }
    if (assessment.getItems() == null || assessment.getItems().isEmpty()) {
      throw new BusinessRuleViolationException(
          "Bài đánh giá phải có ít nhất 1 câu hỏi (item) trước khi khóa");
    }

    itemValidator.validateCloWeights(
        assessment.getSyllabusId(),
        assessment.getSectionId(),
        assessment.getId(),
        assessmentMapper.toCloWeightDtos(assessment.getCloWeights()),
        assessmentMapper.toCopyDtos(assessment.getItems()));

    assessment.setStatus(AssessmentStatus.LOCKED);
    Assessment saved = assessmentRepository.save(assessment);
    log.info(
        "Khóa bài đánh giá id=[{}] mã [{}] bởi actor=[{}]",
        saved.getId(),
        saved.getCode(),
        actorId);

    auditService.record(
        AuditAction.ASSESSMENT_LOCK,
        AuditEntity.builder().collection("assessments").id(saved.getId()).build(),
        null,
        saved,
        "Khóa ma trận bài đánh giá",
        actorId,
        null);

    return toEnrichedResponse(saved);
  }

  @Override
  public AssessmentResponse unlock(String id, String actorId) {
    Assessment assessment = requireAssessment(id);
    if (assessment.getStatus() != AssessmentStatus.LOCKED) {
      throw new BusinessRuleViolationException(
          "Chỉ bài đánh giá ở trạng thái LOCKED mới có thể mở khóa");
    }
    if (scoreRepository.existsByAssessmentId(id)) {
      throw new AppException(
          ErrorCode.CONFLICT,
          HttpStatus.CONFLICT,
          "Không thể mở khóa bài đánh giá đã có điểm nhập trong hệ thống");
    }

    assessment.setStatus(AssessmentStatus.DRAFT);
    Assessment saved = assessmentRepository.save(assessment);
    log.info(
        "Mở khóa bài đánh giá id=[{}] mã [{}] bởi actor=[{}]",
        saved.getId(),
        saved.getCode(),
        actorId);

    auditService.record(
        AuditAction.ASSESSMENT_UNLOCK,
        AuditEntity.builder().collection("assessments").id(saved.getId()).build(),
        null,
        saved,
        "Mở khóa ma trận bài đánh giá",
        actorId,
        null);

    return toEnrichedResponse(saved);
  }

  @Override
  public void deleteAssessment(String id, String actorId) {
    Assessment assessment = requireAssessment(id);
    if (assessment.getStatus() != AssessmentStatus.DRAFT) {
      throw new BusinessRuleViolationException(
          "Chỉ bài đánh giá ở trạng thái DRAFT mới có thể xóa");
    }
    if (scoreRepository.existsByAssessmentId(id)) {
      throw new AppException(
          ErrorCode.CONFLICT, HttpStatus.CONFLICT, "Không thể xóa bài đánh giá đã có điểm");
    }
    assessmentRepository.delete(assessment);
    log.info(
        "Xóa bài đánh giá id=[{}] mã [{}] bởi actor=[{}]",
        assessment.getId(),
        assessment.getCode(),
        actorId);
    AuditLogHelper.record(
        auditService, AuditAction.DELETE, "assessments", id, assessment, null, null);
  }

  private Assessment newAssessment(
      AssessmentScope scope,
      String syllabusId,
      String sectionId,
      AssessmentRequest request,
      Assessment template,
      List<AssessmentItemDto> itemDtos) {
    itemValidator.validate(syllabusId, itemDtos);
    List<AssessmentItem> items = assessmentMapper.toItems(itemDtos);

    List<AssessmentCloWeight> cloWeights = null;
    if (request.getCloWeights() != null) {
      itemValidator.validateCloWeights(
          syllabusId, sectionId, null, request.getCloWeights(), itemDtos);
      cloWeights = assessmentMapper.toCloWeights(request.getCloWeights());
    } else if (template != null && template.getCloWeights() != null) {
      cloWeights = template.getCloWeights();
    }

    List<String> chapterIds;
    if (request.getChapterIds() != null) {
      chapterIds = chapterCoverageEvaluator.validateChapterIds(syllabusId, request.getChapterIds());
    } else if (template != null && template.getChapterIds() != null) {
      chapterIds = new ArrayList<>(template.getChapterIds());
    } else {
      chapterIds = new ArrayList<>();
    }

    return Assessment.builder()
        .syllabusId(syllabusId)
        .sectionId(sectionId)
        .templateId(template != null ? template.getId() : null)
        .chapterIds(chapterIds)
        .code(request.getCode().trim())
        .name(request.getName().trim())
        .scope(scope)
        .type(pick(request.getType(), template == null ? null : template.getType()))
        .phase(pick(request.getPhase(), template == null ? null : template.getPhase()))
        .scheduledAt(request.getScheduledAt())
        .status(AssessmentStatus.DRAFT)
        .cloWeights(cloWeights != null ? cloWeights : List.of())
        .items(items)
        .coverageSummary(coverageCalculator.compute(items))
        .build();
  }

  private <T> T pick(T requested, T fallback) {
    return requested != null ? requested : fallback;
  }

  private AssessmentResponse save(Assessment assessment, String code) {
    try {
      Assessment saved = assessmentRepository.save(assessment);
      log.info(
          "Tạo bài đánh giá id=[{}] mã [{}] phạm vi [{}]",
          saved.getId(),
          saved.getCode(),
          saved.getScope());
      AuditLogHelper.record(
          auditService, AuditAction.CREATE, "assessments", saved.getId(), null, saved, null);
      return toEnrichedResponse(saved);
    } catch (DuplicateKeyException ex) {
      throw duplicateCode(code);
    }
  }

  private AssessmentResponse toEnrichedResponse(Assessment assessment) {
    AssessmentResponse response = assessmentMapper.toResponse(assessment);
    response.setChapterCoverage(
        chapterCoverageEvaluator.evaluateForItems(
            assessment.getSyllabusId(), assessment.getChapterIds(), assessment.getItems()));
    return response;
  }

  private List<AssessmentResponse> toEnrichedResponses(List<Assessment> assessments) {
    if (assessments == null || assessments.isEmpty()) {
      return List.of();
    }
    return assessments.stream().map(this::toEnrichedResponse).toList();
  }

  private void requireEditable(Assessment assessment) {
    if (assessment.getScope() == AssessmentScope.SYLLABUS_TEMPLATE) {
      return;
    }
    AssessmentStatus status = assessment.getStatus();
    if (status != AssessmentStatus.DRAFT) {
      throw new BusinessRuleViolationException(
          String.format(
              "Không thể sửa bài đánh giá ở trạng thái %s%s",
              status, status != null && status.locksStructure() ? " (cấu trúc đã bị khóa)" : ""));
    }
  }

  private Assessment requireTemplateOf(String syllabusId, String templateId) {
    Assessment template =
        assessmentRepository
            .findById(templateId)
            .orElseThrow(
                () -> new BusinessRuleViolationException("Khung không tồn tại: " + templateId));
    if (template.getScope() != AssessmentScope.SYLLABUS_TEMPLATE
        || !syllabusId.equals(template.getSyllabusId())) {
      throw new BusinessRuleViolationException(
          "Khung [" + templateId + "] không phải khung của đề cương áp dụng cho lớp");
    }
    return template;
  }

  static Assessment requireAssessment(AssessmentRepository assessmentRepository, String id) {
    ObjectIdUtils.requireValid(id, "assessmentId");
    return assessmentRepository
        .findById(id)
        .orElseThrow(() -> new ResourceNotFoundException("Bài đánh giá không tồn tại: " + id));
  }

  private Assessment requireAssessment(String id) {
    return requireAssessment(assessmentRepository, id);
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

  private AppException duplicateCode(String code) {
    return new AppException(
        ErrorCode.CONFLICT,
        HttpStatus.CONFLICT,
        String.format("Mã bài đánh giá [%s] đã tồn tại trong phạm vi này", code));
  }

  @Override
  public AssessmentScoreTemplate generateScoreTemplateCsv(String id) {
    return scoreQueryHelper.generateScoreTemplateCsv(id);
  }

  @Override
  public PageResponse<AssessmentScoreItemResponse> getAssessmentScores(
      String id, String search, int page, int size) {
    return scoreQueryHelper.getAssessmentScores(id, search, page, size);
  }

  @Override
  public PageResponse<AssessmentScoreItemResponse> getSectionAssessmentScores(
      String sectionId, String assessmentId, String search, int page, int size) {
    return scoreQueryHelper.getSectionAssessmentScores(sectionId, assessmentId, search, page, size);
  }

  @Override
  public AssessmentScoreTemplate exportAssessmentScores(String id, String search) {
    return scoreQueryHelper.exportAssessmentScores(id, search);
  }

  @Override
  public AssessmentScoreTemplate exportSectionAssessmentScores(
      String sectionId, String assessmentId, String search) {
    return scoreQueryHelper.exportSectionAssessmentScores(sectionId, assessmentId, search);
  }
}
