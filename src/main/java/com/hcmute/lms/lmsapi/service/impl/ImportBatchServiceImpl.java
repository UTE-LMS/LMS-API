package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Enrollment;
import com.hcmute.lms.lmsapi.document.ImportBatch;
import com.hcmute.lms.lmsapi.document.ImportColumnMapping;
import com.hcmute.lms.lmsapi.document.ImportRowError;
import com.hcmute.lms.lmsapi.document.ImportStats;
import com.hcmute.lms.lmsapi.document.OutcomeMapping;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.score.ImportBatchAttainmentPreviewResponse;
import com.hcmute.lms.lmsapi.dto.score.ImportBatchCreateRequest;
import com.hcmute.lms.lmsapi.dto.score.ImportBatchResponse;
import com.hcmute.lms.lmsapi.dto.score.ImportFilePreviewResponse;
import com.hcmute.lms.lmsapi.dto.score.ImportRowErrorResponse;
import com.hcmute.lms.lmsapi.enums.AssessmentScope;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.EnrollmentStatus;
import com.hcmute.lms.lmsapi.enums.ImportBatchStatus;
import com.hcmute.lms.lmsapi.enums.ImportSourceSystem;
import com.hcmute.lms.lmsapi.enums.ReimportPolicy;
import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ErrorCode;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.mapper.ImportBatchMapper;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.EnrollmentRepository;
import com.hcmute.lms.lmsapi.repository.ImportBatchRepository;
import com.hcmute.lms.lmsapi.repository.ImportRowErrorRepository;
import com.hcmute.lms.lmsapi.repository.ScoreRepository;
import com.hcmute.lms.lmsapi.repository.StudentRepository;
import com.hcmute.lms.lmsapi.repository.UserRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.service.ImportBatchService;
import com.hcmute.lms.lmsapi.service.ImportFileStorage;
import com.hcmute.lms.lmsapi.util.ChecksumUtils;
import com.hcmute.lms.lmsapi.util.ImportFiles;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import com.hcmute.lms.lmsapi.util.ScoreCsvParser;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ImportBatchServiceImpl implements ImportBatchService {

  public static final String DEFAULT_STUDENT_COLUMN = "studentCode";
  private static final int MAX_REASON_LENGTH = 500;

  private final CourseSectionRepository sectionRepository;
  private final AssessmentRepository assessmentRepository;
  private final EnrollmentRepository enrollmentRepository;
  private final StudentRepository studentRepository;
  private final ImportBatchRepository batchRepository;
  private final ImportRowErrorRepository rowErrorRepository;
  private final ScoreRepository scoreRepository;
  private final ImportFileStorage fileStorage;
  private final ScoreRowValidator rowValidator;
  private final ImportBatchMapper batchMapper;
  private final AuditService auditService;
  private final ImportColumnMappingResolver columnMappingResolver;
  private final ImportBatchConfirmProcessor confirmProcessor;
  private final ImportBatchRollbackProcessor rollbackProcessor;
  private final ImportBatchAttainmentPreviewer attainmentPreviewer;
  private final UserRepository userRepository;

  @Override
  public ImportBatchResponse createBatch(
      String sectionId,
      String assessmentId,
      String fileName,
      byte[] content,
      ImportBatchCreateRequest request,
      UserPrincipal actor) {
    CourseSection section = requireSection(sectionId);
    Assessment assessment = requireSectionAssessment(section, assessmentId);
    requireScoreEntryAllowed(section, assessment);
    boolean xlsx = ImportFiles.isXlsx(fileName);
    ImportSourceSystem source = columnMappingResolver.resolveSource(request, xlsx);
    ReimportPolicy policy = resolveReimportPolicy(request);
    String reason = resolveReason(request, policy);

    String checksum = ChecksumUtils.sha256Hex(content);
    if (policy == ReimportPolicy.REJECT_ON_CONFLICT
        && batchRepository.existsBySectionIdAndAssessmentIdAndFileChecksumAndStatus(
            section.getId(), assessment.getId(), checksum, ImportBatchStatus.CONFIRMED)) {
      throw new AppException(
          ErrorCode.CONFLICT,
          "Tệp này đã được nhập và xác nhận cho bài đánh giá này (cùng checksum)");
    }
    // .xlsx được đổi sang CSV để dùng chung bộ đọc; tệp gốc vẫn được lưu và tính checksum nguyên
    // trạng
    ScoreCsvParser.Table table = ScoreCsvParser.parse(ImportFiles.toCsvBytes(fileName, content));
    ImportColumnMapping mapping =
        columnMappingResolver.resolveMapping(
            request == null ? null : request.getColumnMapping(),
            section.getId(),
            assessment,
            table);

    String batchId = new ObjectId().toHexString();
    String fileRef =
        fileStorage.save(
            batchId, content, xlsx ? ImportFiles.XLSX_EXTENSION : ImportFiles.CSV_EXTENSION);
    ImportBatch batch =
        ImportBatch.builder()
            .id(batchId)
            .sectionId(section.getId())
            .assessmentId(assessment.getId())
            .fileName(columnMappingResolver.cleanFileName(fileName))
            .fileChecksum(checksum)
            .fileRef(fileRef)
            .sourceSystem(source)
            .columnMapping(mapping)
            .reimportPolicy(policy)
            .reason(reason)
            .status(ImportBatchStatus.UPLOADED)
            .uploadedBy(actor.getId())
            .createdAt(Instant.now())
            .build();
    ImportBatch saved;
    try {
      saved = batchRepository.save(batch);
    } catch (RuntimeException ex) {
      fileStorage.delete(fileRef);
      throw ex;
    }
    log.info(
        "Tạo lô nhập điểm id=[{}] lớp=[{}] bài=[{}] bởi user=[{}]",
        saved.getId(),
        section.getCode(),
        assessment.getCode(),
        actor.getUsername());
    return batchMapper.toResponse(saved);
  }

  @Override
  public ImportFilePreviewResponse previewFile(String fileName, byte[] content) {
    return columnMappingResolver.previewFile(fileName, content);
  }

  private ReimportPolicy resolveReimportPolicy(ImportBatchCreateRequest request) {
    ReimportPolicy policy = request == null ? null : request.getReimportPolicy();
    if (policy == null) {
      throw invalid("Thiếu chính sách nhập lại reimportPolicy");
    }
    if (policy != ReimportPolicy.REJECT_ON_CONFLICT && policy != ReimportPolicy.OVERWRITE) {
      throw new BusinessRuleViolationException(
          "Chính sách nhập lại [" + policy + "] chưa được hỗ trợ (chờ câu hỏi Q19)");
    }
    return policy;
  }

  private String resolveReason(ImportBatchCreateRequest request, ReimportPolicy policy) {
    String raw = request != null ? request.getReason() : null;
    String trimmed = raw != null ? raw.trim() : "";
    if (policy == ReimportPolicy.OVERWRITE) {
      if (trimmed.isEmpty()) {
        throw invalid("Lý do sửa điểm (reason) là bắt buộc khi chọn chính sách ghi đè (OVERWRITE)");
      }
      if (trimmed.length() > MAX_REASON_LENGTH) {
        throw invalid("Lý do sửa điểm (reason) tối đa " + MAX_REASON_LENGTH + " ký tự");
      }
      return trimmed;
    }
    if (trimmed.length() > MAX_REASON_LENGTH) {
      throw invalid("Lý do (reason) tối đa " + MAX_REASON_LENGTH + " ký tự");
    }
    return trimmed.isEmpty() ? null : trimmed;
  }

  @Override
  @Transactional
  public ImportBatchResponse validateBatch(String batchId, UserPrincipal actor) {
    ImportBatch batch = requireBatch(batchId);
    if (batch.getStatus() != ImportBatchStatus.UPLOADED
        && batch.getStatus() != ImportBatchStatus.VALIDATED
        && batch.getStatus() != ImportBatchStatus.HAS_ERRORS) {
      throw new BusinessRuleViolationException(
          "Không thể kiểm tra lô ở trạng thái " + batch.getStatus());
    }
    Assessment assessment = loadAssessment(batch);
    requireScoreEntryAllowed(requireSection(batch.getSectionId()), assessment);

    ScoreRowValidator.Result result = runValidation(batch, assessment);
    rowErrorRepository.deleteByBatchId(batch.getId());
    if (!result.errors().isEmpty()) {
      List<ImportRowError> errorDocs =
          result.errors().stream()
              .map(
                  err ->
                      ImportRowError.builder()
                          .batchId(batch.getId())
                          .rowNumber(err.rowNumber())
                          .column(err.column())
                          .errorType(err.errorType())
                          .rawValue(err.rawValue())
                          .message(err.message())
                          .build())
              .toList();
      rowErrorRepository.insert(errorDocs);
    }
    batch.setStats(toStats(result));
    batch.setStatus(
        result.errors().isEmpty() ? ImportBatchStatus.VALIDATED : ImportBatchStatus.HAS_ERRORS);
    ImportBatch saved = batchRepository.save(batch);
    log.info(
        "Kiểm tra lô nhập điểm id=[{}]: {} dòng, {} dòng lỗi, trạng thái {} bởi user=[{}]",
        saved.getId(),
        result.totalRows(),
        result.errorRows(),
        saved.getStatus(),
        actor.getUsername());
    return batchMapper.toResponse(saved);
  }

  private ScoreRowValidator.Result runValidation(ImportBatch batch, Assessment assessment) {
    byte[] content = fileStorage.load(batch.getFileRef());
    if (!ChecksumUtils.sha256Hex(content).equals(batch.getFileChecksum())) {
      throw new AppException(
          ErrorCode.INTERNAL_ERROR,
          HttpStatus.INTERNAL_SERVER_ERROR,
          "Tệp gốc đã lưu không còn khớp checksum của lô " + batch.getId());
    }
    // fileRef có đúng đuôi của tệp đã lưu (.csv hoặc .xlsx)
    ScoreCsvParser.Table table =
        ScoreCsvParser.parse(ImportFiles.toCsvBytes(batch.getFileRef(), content));
    ImportColumnMapping mapping = batch.getColumnMapping();
    List<ScoreRowValidator.Column> columns =
        mapping.getItems().stream()
            .map(
                entry -> {
                  String cloId = entry.getCloId();
                  if (cloId == null) {
                    AssessmentItem item =
                        ImportColumnMappingResolver.findItem(assessment, entry.getItemId());
                    if (!item.getOutcomeMappings().isEmpty()) {
                      cloId = item.getOutcomeMappings().get(0).getCloId();
                    }
                  }
                  return new ScoreRowValidator.Column(
                      table.indexOf(entry.getColumn()),
                      entry.getColumn(),
                      entry.getItemId(),
                      cloId,
                      maxScoreOf(assessment, entry.getItemId(), cloId));
                })
            .toList();

    Set<String> existingKeys =
        scoreRepository
            .findBySectionIdAndAssessmentId(batch.getSectionId(), batch.getAssessmentId())
            .stream()
            .map(
                score ->
                    ScoreRowValidator.key(
                        score.getStudentId(), score.getItemId(), score.getCloId()))
            .collect(Collectors.toSet());

    ReimportPolicy policy =
        batch.getReimportPolicy() != null
            ? batch.getReimportPolicy()
            : ReimportPolicy.REJECT_ON_CONFLICT;
    Map<String, String> enrolledByRef = enrolledStudentIdByRef(batch.getSectionId());
    int studentIndex = table.indexOf(mapping.getStudentColumn());
    return policy == ReimportPolicy.OVERWRITE
        ? rowValidator.validate(
            table, studentIndex, mapping, columns, enrolledByRef, existingKeys, policy)
        : rowValidator.validate(table, studentIndex, mapping, columns, enrolledByRef, existingKeys);
  }

  private double maxScoreOf(Assessment assessment, String itemId, String cloId) {
    AssessmentItem item =
        assessment.getItems().stream()
            .filter(it -> itemId.equals(it.getId()))
            .findFirst()
            .orElseThrow(
                () ->
                    new BusinessRuleViolationException(
                        "Câu hỏi " + itemId + " không còn trong bài đánh giá"));
    return item.getOutcomeMappings().stream()
        .filter(m -> cloId == null || cloId.equals(m.getCloId()))
        .findFirst()
        .map(OutcomeMapping::getMaxScore)
        .orElseThrow(
            () ->
                new BusinessRuleViolationException(
                    "CLO " + cloId + " không còn trong câu hỏi " + item.getCode()));
  }

  private Map<String, String> enrolledStudentIdByRef(String sectionId) {
    List<Enrollment> enrolled =
        enrollmentRepository.findBySectionIdAndStatus(sectionId, EnrollmentStatus.ENROLLED);
    Set<String> studentIds =
        enrolled.stream().map(Enrollment::getStudentId).collect(Collectors.toSet());
    Map<String, String> refToId = new HashMap<>();
    studentRepository
        .findAllById(studentIds)
        .forEach(student -> refToId.put(student.getStudentCode(), student.getId()));
    return refToId;
  }

  private ImportStats toStats(ScoreRowValidator.Result result) {
    return ImportStats.builder()
        .totalRows(result.totalRows())
        .errorRows(result.errorRows())
        .validRows(result.totalRows() - result.errorRows())
        .scoreCount(result.drafts().size())
        .build();
  }

  @Override
  @Transactional
  public ImportBatchResponse confirmBatch(String batchId, UserPrincipal actor) {
    ImportBatch batch = requireBatch(batchId);
    if (batch.getStatus() != ImportBatchStatus.VALIDATED) {
      throw new BusinessRuleViolationException(
          confirmProcessor.cannotConfirmMessage(batch.getStatus()));
    }
    CourseSection section = requireSection(batch.getSectionId());
    Assessment assessment = loadAssessment(batch);
    requireScoreEntryAllowed(section, assessment);

    ReimportPolicy policy =
        batch.getReimportPolicy() != null
            ? batch.getReimportPolicy()
            : ReimportPolicy.REJECT_ON_CONFLICT;
    String batchReason = batch.getReason() != null ? batch.getReason().trim() : "";
    if (policy == ReimportPolicy.OVERWRITE && batchReason.isEmpty()) {
      throw new BusinessRuleViolationException(
          "REASON_REQUIRED", "Lý do sửa điểm (reason) là bắt buộc khi ghi đè điểm (OVERWRITE)");
    }

    ScoreRowValidator.Result result = revalidateBeforeConfirm(batch, assessment);

    return confirmProcessor.confirm(
        batch, section, assessment, policy, batchReason, result, toStats(result), actor);
  }

  @Override
  public ImportBatchAttainmentPreviewResponse previewAttainment(String batchId) {
    ImportBatch batch = requireBatch(batchId);
    if (batch.getStatus() != ImportBatchStatus.VALIDATED) {
      throw new BusinessRuleViolationException(
          "Chỉ xem trước được mức đạt CLO của lô đã kiểm tra và chưa xác nhận (VALIDATED), hiện là "
              + batch.getStatus());
    }
    CourseSection section = requireSection(batch.getSectionId());
    Assessment assessment = loadAssessment(batch);
    requireScoreEntryAllowed(section, assessment);
    return attainmentPreviewer.preview(
        batch, section, assessment, revalidateBeforeConfirm(batch, assessment).drafts());
  }

  private ScoreRowValidator.Result revalidateBeforeConfirm(
      ImportBatch batch, Assessment assessment) {
    ScoreRowValidator.Result result = runValidation(batch, assessment);
    if (!result.errors().isEmpty()) {
      throw new BusinessRuleViolationException(
          "Dữ liệu đã đổi kể từ lúc kiểm tra ("
              + result.errorRows()
              + " dòng lỗi); hãy chạy lại bước kiểm tra");
    }
    return result;
  }

  @Override
  @Transactional
  public ImportBatchResponse rollbackBatch(String batchId, String reason, UserPrincipal actor) {
    ImportBatch batch = requireBatch(batchId);
    if (batch.getStatus() == ImportBatchStatus.ROLLED_BACK) {
      throw new BusinessRuleViolationException("Lô đã bị hủy trước đó");
    }
    String cleanReason = reason == null ? "" : reason.trim();
    if (cleanReason.length() > MAX_REASON_LENGTH) {
      throw invalid("Lý do (reason) tối đa " + MAX_REASON_LENGTH + " ký tự");
    }
    if (batch.getStatus() == ImportBatchStatus.CONFIRMED) {
      if (cleanReason.isEmpty()) {
        throw invalid("Lý do (reason) là bắt buộc khi gỡ lô đã xác nhận (CONFIRMED)");
      }
      CourseSection section = requireSection(batch.getSectionId());
      Assessment assessment = loadAssessment(batch);
      requireScoreEntryAllowed(section, assessment);
      return rollbackProcessor.rollback(batch, section, assessment, cleanReason, actor);
    }
    batch.setStatus(ImportBatchStatus.ROLLED_BACK);
    ImportBatch saved = batchRepository.save(batch);
    log.info("Hủy lô nhập điểm id=[{}] bởi user=[{}]", saved.getId(), actor.getUsername());
    AuditLogHelper.record(
        auditService,
        AuditAction.STATUS_CHANGE,
        "import_batches",
        saved.getId(),
        null,
        Map.of("status", ImportBatchStatus.ROLLED_BACK),
        cleanReason.isEmpty() ? "Hủy lô nhập điểm" : cleanReason);
    return batchMapper.toResponse(saved);
  }

  @Override
  public ImportBatchResponse getBatch(String batchId) {
    ImportBatch batch = requireBatch(batchId);
    return enrichBatchResponse(batchMapper.toResponse(batch), userNamesById(List.of(batch)));
  }

  @Override
  public List<ImportBatchResponse> listBatches(String sectionId, String assessmentId) {
    CourseSection section = requireSection(sectionId);
    Assessment assessment = requireSectionAssessment(section, assessmentId);
    List<ImportBatch> batches =
        batchRepository.findBySectionIdAndAssessmentIdOrderByCreatedAtDesc(
            section.getId(), assessment.getId());
    Map<String, String> userNames = userNamesById(batches);
    return batches.stream()
        .map(b -> enrichBatchResponse(batchMapper.toResponse(b), userNames))
        .toList();
  }

  private Map<String, String> userNamesById(List<ImportBatch> batches) {
    java.util.LinkedHashSet<String> userIds = new java.util.LinkedHashSet<>();
    for (ImportBatch batch : batches) {
      if (batch.getUploadedBy() != null && !batch.getUploadedBy().isBlank()) {
        userIds.add(batch.getUploadedBy());
      }
      if (batch.getConfirmedBy() != null && !batch.getConfirmedBy().isBlank()) {
        userIds.add(batch.getConfirmedBy());
      }
    }
    if (userIds.isEmpty()) {
      return Map.of();
    }
    Map<String, String> names = new HashMap<>();
    userRepository
        .findAllById(userIds)
        .forEach(
            u -> names.put(u.getId(), u.getFullName() != null ? u.getFullName() : u.getUsername()));
    return names;
  }

  private ImportBatchResponse enrichBatchResponse(
      ImportBatchResponse response, Map<String, String> userNamesById) {
    if (response == null) {
      return null;
    }
    if (response.getUploadedBy() != null) {
      response.setUploadedByName(userNamesById.get(response.getUploadedBy()));
    }
    if (response.getConfirmedBy() != null) {
      response.setConfirmedByName(userNamesById.get(response.getConfirmedBy()));
    }
    return response;
  }

  @Override
  public PageResponse<ImportRowErrorResponse> getErrors(String batchId, Pageable pageable) {
    ImportBatch batch = requireBatch(batchId);
    return PageResponse.from(
        rowErrorRepository
            .findByBatchIdOrderByRowNumberAscIdAsc(batch.getId(), pageable)
            .map(batchMapper::toResponse));
  }

  private void requireScoreEntryAllowed(CourseSection section, Assessment assessment) {
    ScoreModificationGuard.verifyScoreEntryAllowed(section, assessment);
  }

  private Assessment loadAssessment(ImportBatch batch) {
    return assessmentRepository
        .findById(batch.getAssessmentId())
        .orElseThrow(
            () ->
                new ResourceNotFoundException(
                    "Bài đánh giá của lô không tồn tại: " + batch.getAssessmentId()));
  }

  private ImportBatch requireBatch(String batchId) {
    ObjectIdUtils.requireValid(batchId, "batchId");
    return batchRepository
        .findById(batchId)
        .orElseThrow(() -> new ResourceNotFoundException("Lô nhập điểm không tồn tại: " + batchId));
  }

  private CourseSection requireSection(String sectionId) {
    ObjectIdUtils.requireValid(sectionId, "sectionId");
    return sectionRepository
        .findById(sectionId)
        .orElseThrow(
            () -> new ResourceNotFoundException("Lớp học phần không tồn tại: " + sectionId));
  }

  private Assessment requireSectionAssessment(CourseSection section, String assessmentId) {
    ObjectIdUtils.requireValid(assessmentId, "assessmentId");
    Assessment assessment =
        assessmentRepository
            .findById(assessmentId)
            .orElseThrow(
                () -> new ResourceNotFoundException("Bài đánh giá không tồn tại: " + assessmentId));
    if (assessment.getScope() != AssessmentScope.SECTION
        || !section.getId().equals(assessment.getSectionId())) {
      throw new ResourceNotFoundException(
          "Bài đánh giá " + assessmentId + " không thuộc lớp " + section.getId());
    }
    return assessment;
  }

  static AppException invalid(String message) {
    return new AppException(ErrorCode.VALIDATION_ERROR, HttpStatus.BAD_REQUEST, message);
  }
}
