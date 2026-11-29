package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.AuditEntity;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Enrollment;
import com.hcmute.lms.lmsapi.document.ImportBatch;
import com.hcmute.lms.lmsapi.document.ImportColumnMapping;
import com.hcmute.lms.lmsapi.document.ImportRowError;
import com.hcmute.lms.lmsapi.document.ImportStats;
import com.hcmute.lms.lmsapi.document.OutcomeMapping;
import com.hcmute.lms.lmsapi.document.Score;
import com.hcmute.lms.lmsapi.dto.ImportBatchCreateRequest;
import com.hcmute.lms.lmsapi.dto.ImportBatchResponse;
import com.hcmute.lms.lmsapi.dto.ImportColumnMappingDto;
import com.hcmute.lms.lmsapi.dto.ImportFilePreviewResponse;
import com.hcmute.lms.lmsapi.dto.ImportRowErrorResponse;
import com.hcmute.lms.lmsapi.dto.PageResponse;
import com.hcmute.lms.lmsapi.dto.UserPrincipal;
import com.hcmute.lms.lmsapi.enums.AssessmentScope;
import com.hcmute.lms.lmsapi.enums.AssessmentStatus;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.CalculationStatus;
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
import com.hcmute.lms.lmsapi.repository.ProgramCourseRepository;
import com.hcmute.lms.lmsapi.repository.ProgramVersionRepository;
import com.hcmute.lms.lmsapi.repository.ScoreRepository;
import com.hcmute.lms.lmsapi.repository.StudentRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.repository.TermRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.service.ImportBatchService;
import com.hcmute.lms.lmsapi.service.ImportFileStorage;
import com.hcmute.lms.lmsapi.util.ChecksumUtils;
import com.hcmute.lms.lmsapi.util.ImportFiles;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import com.hcmute.lms.lmsapi.util.ScoreCsvParser;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ImportBatchServiceImpl implements ImportBatchService {

  public static final String DEFAULT_STUDENT_COLUMN = "studentCode";
  private static final String BATCH_COLLECTION = "import_batches";
  private static final String SCORES_COLLECTION = "scores";
  private static final int MAX_REASON_LENGTH = 500;
  private static final int MAX_AUDIT_SAMPLE_CHANGES = 200;

  private final CourseSectionRepository sectionRepository;
  private final AssessmentRepository assessmentRepository;
  private final TermRepository termRepository;
  private final EnrollmentRepository enrollmentRepository;
  private final StudentRepository studentRepository;
  private final ImportBatchRepository batchRepository;
  private final ImportRowErrorRepository rowErrorRepository;
  private final ScoreRepository scoreRepository;
  private final SyllabusRepository syllabusRepository;
  private final ProgramCourseRepository programCourseRepository;
  private final ProgramVersionRepository programVersionRepository;
  private final AssessmentItemValidator assessmentItemValidator;
  private final ImportFileStorage fileStorage;
  private final ScoreRowValidator rowValidator;
  private final ImportBatchMapper batchMapper;
  private final AuditService auditService;
  private final MongoTemplate mongoTemplate;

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
    ImportSourceSystem source = resolveSource(request, xlsx);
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
        resolveMapping(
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
            .fileName(cleanFileName(fileName))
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
    ScoreCsvParser.Table table = ScoreCsvParser.parse(ImportFiles.toCsvBytes(fileName, content));
    return new ImportFilePreviewResponse(
        table.headers().stream().filter(header -> !header.isEmpty()).toList(), table.rows().size());
  }

  /**
   * Nguồn của lô do định dạng tệp quyết định: tệp .xlsx luôn là EXCEL (trừ khi người gọi khai báo
   * MOODLE_EXPORT), còn EXCEL chỉ hợp lệ với tệp .xlsx.
   */
  private ImportSourceSystem resolveSource(ImportBatchCreateRequest request, boolean xlsx) {
    ImportSourceSystem requested = request == null ? null : request.getSourceSystem();
    if (requested == ImportSourceSystem.EXCEL && !xlsx) {
      throw new BusinessRuleViolationException(
          "Nguồn Excel (EXCEL) chỉ dùng cho tệp có đuôi .xlsx");
    }
    if (xlsx) {
      return requested == ImportSourceSystem.MOODLE_EXPORT ? requested : ImportSourceSystem.EXCEL;
    }
    return requested != null ? requested : ImportSourceSystem.CSV;
  }

  private String cleanFileName(String fileName) {
    if (fileName == null || fileName.isBlank()) {
      return "scores.csv";
    }
    String name = fileName.replace('\\', '/');
    int lastSlash = name.lastIndexOf('/');
    if (lastSlash >= 0) {
      name = name.substring(lastSlash + 1);
    }
    return name.isBlank() ? "scores.csv" : name;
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

  private ImportColumnMapping resolveMapping(
      ImportColumnMappingDto requested,
      String sectionId,
      Assessment assessment,
      ScoreCsvParser.Table table) {
    ImportColumnMapping mapping;
    if (requested != null && requested.getItems() != null && !requested.getItems().isEmpty()) {
      mapping = resolveRequested(requested, assessment);
    } else {
      mapping =
          autoDetectMapping(assessment, table)
              .or(() -> previousMapping(sectionId, assessment.getId()))
              .orElseThrow(
                  () ->
                      invalid(
                          "Chưa có ánh xạ cột: gửi columnMapping hoặc sử dụng tệp CSV mẫu đúng định dạng"));
    }
    if (table.indexOf(mapping.getStudentColumn()) < 0) {
      throw invalid("Tệp thiếu cột mã sinh viên [" + mapping.getStudentColumn() + "]");
    }
    for (ImportColumnMapping.Entry entry : mapping.getItems()) {
      if (table.indexOf(entry.getColumn()) < 0) {
        throw invalid("Tệp thiếu cột [" + entry.getColumn() + "] đã ánh xạ");
      }
    }
    return mapping;
  }

  private Optional<ImportColumnMapping> autoDetectMapping(
      Assessment assessment, ScoreCsvParser.Table table) {
    if (table.headers().isEmpty()
        || assessment.getItems() == null
        || assessment.getItems().isEmpty()) {
      return Optional.empty();
    }

    String studentColumn = detectStudentColumn(table.headers());
    if (studentColumn == null) {
      return Optional.empty();
    }

    Map<String, String> cloCodeMap =
        assessmentItemValidator.resolveCloCodeMap(assessment.getItems());

    List<AutoDetectTarget> targets = new ArrayList<>();
    for (AssessmentItem item : assessment.getItems()) {
      if (item.getOutcomeMappings() == null) {
        continue;
      }
      for (OutcomeMapping mapping : item.getOutcomeMappings()) {
        String cloCode = cloCodeMap.getOrDefault(mapping.getCloId(), mapping.getCloId());
        targets.add(new AutoDetectTarget(item, mapping, cloCode));
      }
    }
    if (targets.isEmpty()) {
      return Optional.empty();
    }

    Set<String> matchedTargets = new HashSet<>();
    List<ImportColumnMapping.Entry> entries = new ArrayList<>();

    for (String header : table.headers()) {
      if (header.equalsIgnoreCase(studentColumn) || isNonScoreColumn(header)) {
        continue;
      }
      AutoDetectTarget matched = findMatchingTarget(header, targets, matchedTargets);
      if (matched != null) {
        String targetKey = matched.item().getId() + ":" + matched.mapping().getCloId();
        matchedTargets.add(targetKey);
        entries.add(
            ImportColumnMapping.Entry.builder()
                .column(header)
                .itemId(matched.item().getId())
                .cloId(matched.mapping().getCloId())
                .build());
      }
    }

    if (entries.isEmpty()) {
      return Optional.empty();
    }

    log.info(
        "Tự động nhận diện ánh xạ cột từ header tệp mẫu cho bài [{}]: {} cột điểm, cột sinh viên=[{}]",
        assessment.getCode(),
        entries.size(),
        studentColumn);

    return Optional.of(
        ImportColumnMapping.builder().studentColumn(studentColumn).items(entries).build());
  }

  private String detectStudentColumn(List<String> headers) {
    Set<String> knownStudentHeaders =
        Set.of(
            "masv",
            "mã sv",
            "mã sinh viên",
            "mssv",
            "studentref",
            "student_ref",
            "student id",
            "student_id",
            "studentcode",
            "student_code",
            "ma_sv",
            "mã_sv");
    for (String header : headers) {
      String norm = header.trim().toLowerCase(Locale.ROOT);
      if (knownStudentHeaders.contains(norm)) {
        return header;
      }
    }
    for (String header : headers) {
      String norm = header.trim().toLowerCase(Locale.ROOT);
      if (norm.startsWith("masv") || norm.startsWith("mssv") || norm.startsWith("studentref")) {
        return header;
      }
    }
    for (String header : headers) {
      if (header.equalsIgnoreCase(DEFAULT_STUDENT_COLUMN)) {
        return header;
      }
    }
    return null;
  }

  private boolean isNonScoreColumn(String header) {
    String norm = header.trim().toLowerCase(Locale.ROOT);
    return norm.equals("hoten")
        || norm.equals("họ tên")
        || norm.equals("họ và tên")
        || norm.equals("ho va ten")
        || norm.equals("fullname")
        || norm.equals("full name")
        || norm.equals("name")
        || norm.equals("tên")
        || norm.equals("stt")
        || norm.equals("email");
  }

  private AutoDetectTarget findMatchingTarget(
      String header, List<AutoDetectTarget> targets, Set<String> matchedTargets) {
    String hTrim = header.trim();
    String separator = null;
    if (hTrim.contains(" - ")) {
      separator = " - ";
    } else if (hTrim.contains("_")) {
      separator = "_";
    }

    if (separator == null) {
      return null;
    }

    int sepIndex = hTrim.indexOf(separator);
    String itemCodeCandidate = hTrim.substring(0, sepIndex).trim();
    String rest = hTrim.substring(sepIndex + separator.length()).trim().toLowerCase(Locale.ROOT);

    List<AutoDetectTarget> candidateTargets =
        targets.stream()
            .filter(t -> t.item().getCode().equalsIgnoreCase(itemCodeCandidate))
            .filter(t -> !matchedTargets.contains(t.item().getId() + ":" + t.mapping().getCloId()))
            .toList();

    if (candidateTargets.isEmpty()) {
      return null;
    }

    if (candidateTargets.size() == 1) {
      return candidateTargets.get(0);
    }

    for (AutoDetectTarget t : candidateTargets) {
      if (t.cloCode() != null && !t.cloCode().isBlank()) {
        String cloCodeLower = t.cloCode().toLowerCase(Locale.ROOT);
        if (rest.contains(cloCodeLower)) {
          return t;
        }
      }
    }

    for (AutoDetectTarget t : candidateTargets) {
      String maxScoreStr =
          java.math.BigDecimal.valueOf(t.mapping().getMaxScore())
              .stripTrailingZeros()
              .toPlainString();
      if (rest.contains(maxScoreStr)) {
        return t;
      }
    }

    return candidateTargets.get(0);
  }

  private record AutoDetectTarget(AssessmentItem item, OutcomeMapping mapping, String cloCode) {}

  private Optional<ImportColumnMapping> previousMapping(String sectionId, String assessmentId) {
    return batchRepository
        .findFirstBySectionIdAndAssessmentIdAndColumnMappingNotNullOrderByCreatedAtDesc(
            sectionId, assessmentId)
        .map(ImportBatch::getColumnMapping);
  }

  private ImportColumnMapping resolveRequested(
      ImportColumnMappingDto requested, Assessment assessment) {
    String studentColumn =
        requested.getStudentColumn() == null || requested.getStudentColumn().isBlank()
            ? DEFAULT_STUDENT_COLUMN
            : requested.getStudentColumn().trim();
    Set<String> columns = new HashSet<>();
    columns.add(studentColumn.toLowerCase(Locale.ROOT));
    Set<String> itemKeys = new HashSet<>();
    List<ImportColumnMapping.Entry> entries = new ArrayList<>();
    for (ImportColumnMappingDto.Entry dto : requested.getItems()) {
      if (dto == null
          || dto.getColumn() == null
          || dto.getColumn().isBlank()
          || dto.getItemId() == null
          || dto.getItemId().isBlank()) {
        throw invalid("Mỗi mục ánh xạ phải có column và item");
      }
      String column = dto.getColumn().trim();
      if (!columns.add(column.toLowerCase(Locale.ROOT))) {
        throw invalid("Cột [" + column + "] bị ánh xạ nhiều lần hoặc trùng cột mã sinh viên");
      }
      AssessmentItem item = findItem(assessment, dto.getItemId().trim());
      String cloId = dto.getCloId();
      if (cloId == null || cloId.isBlank()) {
        if (!item.getOutcomeMappings().isEmpty()) {
          cloId = item.getOutcomeMappings().get(0).getCloId();
        }
      }
      String key = item.getId() + ":" + (cloId == null ? "" : cloId);
      if (!itemKeys.add(key)) {
        throw new BusinessRuleViolationException(
            "Câu hỏi [" + item.getCode() + "] bị ánh xạ từ nhiều cột");
      }
      entries.add(
          ImportColumnMapping.Entry.builder()
              .column(column)
              .itemId(item.getId())
              .cloId(cloId)
              .build());
    }
    return ImportColumnMapping.builder().studentColumn(studentColumn).items(entries).build();
  }

  private AssessmentItem findItem(Assessment assessment, String ref) {
    for (AssessmentItem item : assessment.getItems()) {
      if (ref.equals(item.getId()) || ref.equalsIgnoreCase(item.getCode())) {
        return item;
      }
    }
    throw new BusinessRuleViolationException(
        "Không tìm thấy câu hỏi nào khớp với ID hoặc mã [" + ref + "]");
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
                    AssessmentItem item = findItem(assessment, entry.getItemId());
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
      throw new BusinessRuleViolationException(cannotConfirmMessage(batch.getStatus()));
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

    ScoreRowValidator.Result result = runValidation(batch, assessment);
    if (!result.errors().isEmpty()) {
      throw new BusinessRuleViolationException(
          "Dữ liệu đã đổi kể từ lúc kiểm tra ("
              + result.errorRows()
              + " dòng lỗi); hãy chạy lại bước kiểm tra");
    }

    Instant now = Instant.now();
    AssessmentStatus assessmentBefore = assessment.getStatus();
    batch.setStatus(ImportBatchStatus.CONFIRMED);
    batch.setConfirmedBy(actor.getId());
    batch.setConfirmedAt(now);
    batch.setStats(toStats(result));
    ImportBatch saved = batchRepository.save(batch);

    List<Score> toInsert = new ArrayList<>();
    List<Score> toUpdate = new ArrayList<>();
    List<Map<String, Object>> beforeChanges = new ArrayList<>();
    List<Map<String, Object>> afterChanges = new ArrayList<>();
    int changedCount = 0;

    if (policy == ReimportPolicy.OVERWRITE) {
      Map<String, Score> existingByKey = new HashMap<>();
      for (Score existing :
          scoreRepository.findBySectionIdAndAssessmentId(
              batch.getSectionId(), batch.getAssessmentId())) {
        existingByKey.put(
            ScoreRowValidator.key(
                existing.getStudentId(), existing.getItemId(), existing.getCloId()),
            existing);
      }
      for (ScoreRowValidator.Draft draft : result.drafts()) {
        String key = ScoreRowValidator.key(draft.studentId(), draft.itemId(), draft.cloId());
        Score existing = existingByKey.get(key);
        if (existing == null) {
          toInsert.add(toScore(draft, saved, assessment, actor, now));
        } else {
          Double oldRaw = existing.getRawScore();
          boolean modified = oldRaw == null || Double.compare(oldRaw, draft.rawScore()) != 0;
          if (modified) {
            changedCount++;
          }
          if (beforeChanges.size() < MAX_AUDIT_SAMPLE_CHANGES) {
            beforeChanges.add(
                scoreChangeEntry(existing.getId(), draft, oldRaw, existing.getUpdatedBy()));
            afterChanges.add(
                scoreChangeEntry(existing.getId(), draft, draft.rawScore(), actor.getId()));
          }
          existing.setRawScore(draft.rawScore());
          existing.setMaxScore(draft.maxScore());
          existing.setImportBatchId(saved.getId());
          existing.setSourceRow(draft.sourceRow());
          existing.setUpdatedBy(actor.getId());
          existing.setUpdatedAt(now);
          toUpdate.add(existing);
        }
      }
    } else {
      for (ScoreRowValidator.Draft draft : result.drafts()) {
        toInsert.add(toScore(draft, saved, assessment, actor, now));
      }
    }

    if (!toInsert.isEmpty()) {
      scoreRepository.insert(toInsert);
    }
    if (!toUpdate.isEmpty()) {
      scoreRepository.saveAll(toUpdate);
    }

    if (assessmentBefore == AssessmentStatus.LOCKED) {
      assessment.setStatus(AssessmentStatus.SCORE_ENTERED);
      assessmentRepository.save(assessment);
    }

    String auditReason = batchReason.isEmpty() ? null : batchReason;
    auditService.record(
        AuditAction.IMPORT_CONFIRM,
        AuditEntity.builder().collection(BATCH_COLLECTION).id(saved.getId()).build(),
        Map.of("status", ImportBatchStatus.VALIDATED.name()),
        confirmedState(saved, assessment, toInsert.size(), toUpdate.size()),
        auditReason,
        actor.getId(),
        null);

    if (policy == ReimportPolicy.OVERWRITE && !toUpdate.isEmpty()) {
      Map<String, Object> beforeAudit = new LinkedHashMap<>();
      beforeAudit.put("batchId", saved.getId());
      beforeAudit.put("overwrittenCount", toUpdate.size());
      beforeAudit.put("changedCount", changedCount);
      beforeAudit.put("changes", beforeChanges);

      Map<String, Object> afterAudit = new LinkedHashMap<>();
      afterAudit.put("batchId", saved.getId());
      afterAudit.put("insertedCount", toInsert.size());
      afterAudit.put("overwrittenCount", toUpdate.size());
      afterAudit.put("changedCount", changedCount);
      afterAudit.put("changes", afterChanges);

      auditService.record(
          AuditAction.SCORE_UPDATE,
          AuditEntity.builder().collection(SCORES_COLLECTION).id(saved.getId()).build(),
          beforeAudit,
          afterAudit,
          auditReason,
          actor.getId(),
          null);
    }

    if (!toInsert.isEmpty() || !toUpdate.isEmpty()) {
      markAffectedCalculationRunsStale(section, policy, saved.getId(), auditReason);
    }

    log.info(
        "Xác nhận lô nhập điểm id=[{}] policy=[{}]: thêm {}, ghi đè {} (thay đổi {}), bài {} -> {} bởi user=[{}]",
        saved.getId(),
        policy,
        toInsert.size(),
        toUpdate.size(),
        changedCount,
        assessmentBefore,
        assessment.getStatus(),
        actor.getUsername());
    return batchMapper.toResponse(saved);
  }

  private Map<String, Object> scoreChangeEntry(
      String scoreId, ScoreRowValidator.Draft draft, Double rawScore, String updatedBy) {
    Map<String, Object> entry = new LinkedHashMap<>();
    entry.put("scoreId", scoreId);
    entry.put("studentId", draft.studentId());
    entry.put("itemId", draft.itemId());
    entry.put("cloId", draft.cloId());
    entry.put("rawScore", rawScore);
    entry.put("updatedBy", updatedBy);
    return entry;
  }

  private void markAffectedCalculationRunsStale(
      CourseSection section, ReimportPolicy policy, String batchId, String reason) {
    if (section.getId() == null || !ObjectId.isValid(section.getId())) {
      return;
    }
    String staleReason =
        policy == ReimportPolicy.OVERWRITE && reason != null
            ? "Điểm lớp ["
                + section.getCode()
                + "] đã được ghi đè qua import (lô "
                + batchId
                + "): "
                + reason
            : "Lớp [" + section.getCode() + "] có dữ liệu điểm mới được nhập (lô " + batchId + ")";
    Query staleQuery =
        new Query(
            Criteria.where("status")
                .is(CalculationStatus.SUCCESS)
                .and("scopeRef.sectionIds")
                .is(new ObjectId(section.getId())));
    Update staleUpdate = new Update().set("isStale", true).set("staleReason", staleReason);
    mongoTemplate.updateMulti(staleQuery, staleUpdate, CalculationRun.class);
  }

  private Score toScore(
      ScoreRowValidator.Draft draft,
      ImportBatch batch,
      Assessment assessment,
      UserPrincipal actor,
      Instant now) {
    return Score.builder()
        .sectionId(batch.getSectionId())
        .assessmentId(assessment.getId())
        .itemId(draft.itemId())
        .cloId(draft.cloId())
        .studentId(draft.studentId())
        .rawScore(draft.rawScore())
        .maxScore(draft.maxScore())
        .importBatchId(batch.getId())
        .sourceRow(draft.sourceRow())
        .updatedBy(actor.getId())
        .updatedAt(now)
        .build();
  }

  private Map<String, Object> confirmedState(
      ImportBatch batch, Assessment assessment, int insertedCount, int overwrittenCount) {
    Map<String, Object> state = new LinkedHashMap<>();
    state.put("status", batch.getStatus().name());
    state.put("scoreCount", batch.getStats().getScoreCount());
    state.put("insertedCount", insertedCount);
    state.put("overwrittenCount", overwrittenCount);
    state.put("assessmentId", assessment.getId());
    state.put("assessmentStatus", assessment.getStatus().name());
    return state;
  }

  private String cannotConfirmMessage(ImportBatchStatus status) {
    return switch (status) {
      case HAS_ERRORS -> "Lô còn lỗi (HAS_ERRORS), không xác nhận được; sửa tệp rồi tải lô mới";
      case UPLOADED -> "Lô chưa được kiểm tra (UPLOADED); hãy chạy bước kiểm tra trước";
      case CONFIRMED -> "Lô đã được xác nhận, không xác nhận lại";
      case ROLLED_BACK -> "Lô đã bị hủy (ROLLED_BACK), không xác nhận được";
      case VALIDATED -> "Lô hợp lệ";
    };
  }

  @Override
  @Transactional
  public ImportBatchResponse rollbackBatch(String batchId, UserPrincipal actor) {
    ImportBatch batch = requireBatch(batchId);
    if (batch.getStatus() == ImportBatchStatus.CONFIRMED) {
      throw new BusinessRuleViolationException("Không thể hủy lô đã xác nhận (CONFIRMED)");
    } else if (batch.getStatus() == ImportBatchStatus.ROLLED_BACK) {
      throw new BusinessRuleViolationException("Lô đã bị hủy trước đó");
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
        "Hủy lô nhập điểm");
    return batchMapper.toResponse(saved);
  }

  @Override
  public ImportBatchResponse getBatch(String batchId) {
    return batchMapper.toResponse(requireBatch(batchId));
  }

  @Override
  public List<ImportBatchResponse> listBatches(String sectionId, String assessmentId) {
    CourseSection section = requireSection(sectionId);
    Assessment assessment = requireSectionAssessment(section, assessmentId);
    return batchRepository
        .findBySectionIdAndAssessmentIdOrderByCreatedAtDesc(section.getId(), assessment.getId())
        .stream()
        .map(batchMapper::toResponse)
        .toList();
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
    ScoreModificationGuard.verifyScoreEntryAllowed(
        section,
        assessment,
        syllabusRepository,
        programCourseRepository,
        programVersionRepository,
        termRepository);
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

  private AppException invalid(String message) {
    return new AppException(ErrorCode.VALIDATION_ERROR, HttpStatus.BAD_REQUEST, message);
  }
}
