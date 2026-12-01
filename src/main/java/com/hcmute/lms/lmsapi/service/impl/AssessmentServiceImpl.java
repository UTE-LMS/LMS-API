package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentCloWeight;
import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.AuditEntity;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Enrollment;
import com.hcmute.lms.lmsapi.document.OutcomeMapping;
import com.hcmute.lms.lmsapi.document.Score;
import com.hcmute.lms.lmsapi.document.Student;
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
import com.hcmute.lms.lmsapi.enums.EnrollmentStatus;
import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ErrorCode;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.mapper.AssessmentMapper;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.EnrollmentRepository;
import com.hcmute.lms.lmsapi.repository.ScoreRepository;
import com.hcmute.lms.lmsapi.repository.StudentRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.service.AssessmentService;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import com.hcmute.lms.lmsapi.util.PageableValidationUtils;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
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
  private final EnrollmentRepository enrollmentRepository;
  private final StudentRepository studentRepository;
  private final AssessmentItemValidator itemValidator;
  private final AssessmentCoverageCalculator coverageCalculator;
  private final AssessmentChapterCoverageEvaluator chapterCoverageEvaluator;
  private final AssessmentMapper assessmentMapper;
  private final AuditService auditService;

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

  private Assessment requireAssessment(String id) {
    ObjectIdUtils.requireValid(id, "assessmentId");
    return assessmentRepository
        .findById(id)
        .orElseThrow(() -> new ResourceNotFoundException("Bài đánh giá không tồn tại: " + id));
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
    Assessment assessment =
        requireSectionAssessmentScope(
            requireAssessment(id), "Chỉ xuất tệp CSV mẫu cho bài đánh giá của lớp học phần");
    if (assessment.getStatus() != AssessmentStatus.LOCKED
        && assessment.getStatus() != AssessmentStatus.SCORE_ENTERED) {
      throw new BusinessRuleViolationException(
          "Chỉ xuất tệp CSV mẫu khi bài đánh giá ở trạng thái LOCKED hoặc SCORE_ENTERED, hiện là "
              + assessment.getStatus());
    }
    List<AssessmentItem> items = assessment.getItems();
    if (items == null || items.isEmpty()) {
      throw new BusinessRuleViolationException(
          "Bài đánh giá chưa có câu hỏi nào để xuất tệp CSV mẫu");
    }
    List<ScoreColumn> columns = buildScoreColumns(assessment);
    if (columns.isEmpty()) {
      throw new BusinessRuleViolationException(
          "Bài đánh giá chưa có ma trận câu hỏi - CLO để xuất tệp CSV mẫu");
    }

    List<Enrollment> enrollments =
        enrollmentRepository.findBySectionIdAndStatus(
            assessment.getSectionId(), EnrollmentStatus.ENROLLED);
    Set<String> studentIds =
        enrollments.stream().map(Enrollment::getStudentId).collect(Collectors.toSet());
    List<Student> students = new ArrayList<>(studentRepository.findAllById(studentIds));
    students.sort(
        Comparator.comparing(Student::getStudentCode, Comparator.nullsLast(String::compareTo)));

    StringBuilder sb = new StringBuilder();
    appendCsvHeader(sb, columns);

    int scoreColCount = columns.size();
    for (Student student : students) {
      sb.append(escapeCsv(student.getStudentCode() != null ? student.getStudentCode() : ""));
      sb.append(',');
      sb.append(escapeCsv(student.getFullName() != null ? student.getFullName() : ""));
      for (int i = 0; i < scoreColCount; i++) {
        sb.append(',');
      }
      sb.append("\r\n");
    }

    byte[] content = sb.toString().getBytes(StandardCharsets.UTF_8);
    String fileName = sanitizeFileName(assessment.getCode()) + "-scores-template.csv";
    return new AssessmentScoreTemplate(fileName, content);
  }

  @Override
  public PageResponse<AssessmentScoreItemResponse> getAssessmentScores(
      String id, String search, int page, int size) {
    Assessment assessment = requireAssessment(id);
    return paginateScoresByStudent(assessment, search, page, size);
  }

  @Override
  public PageResponse<AssessmentScoreItemResponse> getSectionAssessmentScores(
      String sectionId, String assessmentId, String search, int page, int size) {
    Assessment assessment = requireSectionAssessment(sectionId, assessmentId);
    return paginateScoresByStudent(assessment, search, page, size);
  }

  @Override
  public AssessmentScoreTemplate exportAssessmentScores(String id, String search) {
    Assessment assessment = requireAssessment(id);
    return buildScoreExportTemplate(assessment, search);
  }

  @Override
  public AssessmentScoreTemplate exportSectionAssessmentScores(
      String sectionId, String assessmentId, String search) {
    Assessment assessment = requireSectionAssessment(sectionId, assessmentId);
    return buildScoreExportTemplate(assessment, search);
  }

  private Assessment requireSectionAssessment(String sectionId, String assessmentId) {
    ObjectIdUtils.requireValid(sectionId, "sectionId");
    Assessment assessment = requireAssessment(assessmentId);
    if (!sectionId.equals(assessment.getSectionId())) {
      throw new ResourceNotFoundException(
          "Không tìm thấy bài đánh giá ["
              + assessmentId
              + "] trong lớp học phần ["
              + sectionId
              + "]");
    }
    return assessment;
  }

  private Assessment requireSectionAssessmentScope(Assessment assessment, String message) {
    if (assessment.getScope() != AssessmentScope.SECTION || assessment.getSectionId() == null) {
      throw new BusinessRuleViolationException(message);
    }
    return assessment;
  }

  private PageResponse<AssessmentScoreItemResponse> paginateScoresByStudent(
      Assessment assessment, String search, int page, int size) {
    PageableValidationUtils.validate(page, size);
    List<AssessmentScoreItemResponse> filtered =
        filterScores(loadScoresForAssessment(assessment), search);
    if (filtered.isEmpty()) {
      return PageResponse.of(List.of(), page, size, 0L);
    }

    Map<String, List<AssessmentScoreItemResponse>> byStudent = groupScoresByStudent(filtered);
    List<List<AssessmentScoreItemResponse>> studentGroups = new ArrayList<>(byStudent.values());
    long totalStudents = studentGroups.size();
    long from = Math.min((long) page * size, totalStudents);
    long to = Math.min(from + size, totalStudents);

    List<AssessmentScoreItemResponse> content = new ArrayList<>();
    for (int i = (int) from; i < (int) to; i++) {
      content.addAll(studentGroups.get(i));
    }
    return PageResponse.of(content, page, size, totalStudents);
  }

  private AssessmentScoreTemplate buildScoreExportTemplate(Assessment assessment, String search) {
    requireSectionAssessmentScope(
        assessment, "Chỉ xuất được điểm cho bài đánh giá thuộc lớp học phần");
    List<AssessmentScoreItemResponse> filtered =
        filterScores(loadScoresForAssessment(assessment), search);
    List<ScoreColumn> columns = buildScoreColumns(assessment);

    StringBuilder sb = new StringBuilder();
    appendCsvHeader(sb, columns);

    Map<String, List<AssessmentScoreItemResponse>> byStudent = groupScoresByStudent(filtered);
    for (List<AssessmentScoreItemResponse> studentScores : byStudent.values()) {
      AssessmentScoreItemResponse first = studentScores.get(0);
      sb.append(escapeCsv(first.getStudentCode() != null ? first.getStudentCode() : ""));
      sb.append(',');
      sb.append(escapeCsv(first.getStudentName() != null ? first.getStudentName() : ""));

      Map<String, Double> scoreByCell = new HashMap<>();
      for (AssessmentScoreItemResponse s : studentScores) {
        scoreByCell.put(s.getItemId() + "#" + s.getCloId(), s.getRawScore());
      }
      for (ScoreColumn col : columns) {
        sb.append(',');
        Double raw = scoreByCell.get(col.itemId() + "#" + col.cloId());
        if (raw != null) {
          sb.append(escapeCsv(formatScore(raw)));
        }
      }
      sb.append("\r\n");
    }

    byte[] content = sb.toString().getBytes(StandardCharsets.UTF_8);
    String fileName = sanitizeFileName(assessment.getCode()) + "-scores.csv";
    return new AssessmentScoreTemplate(fileName, content);
  }

  private List<AssessmentScoreItemResponse> filterScores(
      List<AssessmentScoreItemResponse> scores, String search) {
    if (search == null || search.isBlank()) {
      return scores;
    }
    String keyword = search.trim().toLowerCase(Locale.ROOT);
    return scores.stream()
        .filter(
            s ->
                containsIgnoreCase(s.getStudentCode(), keyword)
                    || containsIgnoreCase(s.getStudentName(), keyword)
                    || containsIgnoreCase(s.getItemCode(), keyword)
                    || containsIgnoreCase(s.getCloCode(), keyword))
        .toList();
  }

  private boolean containsIgnoreCase(String value, String keyword) {
    return value != null && value.toLowerCase(Locale.ROOT).contains(keyword);
  }

  private Map<String, List<AssessmentScoreItemResponse>> groupScoresByStudent(
      List<AssessmentScoreItemResponse> scores) {
    Map<String, List<AssessmentScoreItemResponse>> byStudent = new LinkedHashMap<>();
    for (AssessmentScoreItemResponse item : scores) {
      String key = item.getStudentId() != null ? item.getStudentId() : "";
      byStudent.computeIfAbsent(key, k -> new ArrayList<>()).add(item);
    }
    return byStudent;
  }

  private List<ScoreColumn> buildScoreColumns(Assessment assessment) {
    List<AssessmentItem> items = assessment.getItems();
    if (items == null || items.isEmpty()) {
      return List.of();
    }
    Map<String, String> cloCodeMap = itemValidator.resolveCloCodeMap(items);
    List<ScoreColumn> columns = new ArrayList<>();
    for (AssessmentItem item : items) {
      if (item.getOutcomeMappings() == null) {
        continue;
      }
      for (OutcomeMapping mapping : item.getOutcomeMappings()) {
        String cloCode = cloCodeMap.getOrDefault(mapping.getCloId(), mapping.getCloId());
        String colHeader =
            item.getCode() + " - " + cloCode + " (Max: " + formatScore(mapping.getMaxScore()) + ")";
        columns.add(new ScoreColumn(item.getId(), mapping.getCloId(), colHeader));
      }
    }
    return columns;
  }

  private void appendCsvHeader(StringBuilder sb, List<ScoreColumn> columns) {
    sb.append('\uFEFF'); // UTF-8 BOM
    sb.append("MaSV,HoTen");
    for (ScoreColumn col : columns) {
      sb.append(',').append(escapeCsv(col.header()));
    }
    sb.append("\r\n");
  }

  private record ScoreColumn(String itemId, String cloId, String header) {}

  private List<AssessmentScoreItemResponse> loadScoresForAssessment(Assessment assessment) {
    requireSectionAssessmentScope(
        assessment, "Chỉ xem được điểm cho bài đánh giá thuộc lớp học phần");
    List<Score> scores =
        scoreRepository.findBySectionIdAndAssessmentId(
            assessment.getSectionId(), assessment.getId());
    if (scores.isEmpty()) {
      return List.of();
    }

    Set<String> studentIds = scores.stream().map(Score::getStudentId).collect(Collectors.toSet());
    Map<String, Student> studentMap = new HashMap<>();
    studentRepository.findAllById(studentIds).forEach(s -> studentMap.put(s.getId(), s));

    Set<String> cloIds = scores.stream().map(Score::getCloId).collect(Collectors.toSet());
    Map<String, String> cloCodeMap = new HashMap<>();
    cloRepository.findAllById(cloIds).forEach(c -> cloCodeMap.put(c.getId(), c.getCode()));

    Map<String, AssessmentItem> itemMap = new HashMap<>();
    if (assessment.getItems() != null) {
      for (AssessmentItem item : assessment.getItems()) {
        itemMap.put(item.getId(), item);
      }
    }

    return scores.stream()
        .map(
            score ->
                AssessmentScoreItemResponse.from(
                    score,
                    studentMap.get(score.getStudentId()),
                    itemMap.get(score.getItemId()),
                    cloCodeMap.get(score.getCloId())))
        .sorted(
            Comparator.comparing(
                    AssessmentScoreItemResponse::getStudentCode,
                    Comparator.nullsLast(String::compareTo))
                .thenComparing(
                    AssessmentScoreItemResponse::getItemCode,
                    Comparator.nullsLast(String::compareTo))
                .thenComparing(
                    AssessmentScoreItemResponse::getCloCode,
                    Comparator.nullsLast(String::compareTo)))
        .toList();
  }

  private String formatScore(Double score) {
    if (score == null) {
      return "0";
    }
    return BigDecimal.valueOf(score).stripTrailingZeros().toPlainString();
  }

  private String escapeCsv(String value) {
    if (value == null) {
      return "";
    }
    if (value.contains(",")
        || value.contains("\"")
        || value.contains("\n")
        || value.contains("\r")) {
      return "\"" + value.replace("\"", "\"\"") + "\"";
    }
    return value;
  }

  private String sanitizeFileName(String code) {
    if (code == null || code.isBlank()) {
      return "assessment";
    }
    return code.replaceAll("[^a-zA-Z0-9-_]", "_");
  }
}
