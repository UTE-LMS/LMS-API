package com.hcmute.lms.lmsapi.controller;

import com.hcmute.lms.lmsapi.dto.assessment.AssessmentAttainmentPageResponse;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentImportMetadata;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentImportPreviewResponse;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentItemsRequest;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentRequest;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentResponse;
import com.hcmute.lms.lmsapi.dto.assessment.AssessmentUpdateRequest;
import com.hcmute.lms.lmsapi.dto.assessment.CoverageResponse;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreSummaryResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.exception.ErrorCode;
import com.hcmute.lms.lmsapi.service.AssessmentImportService;
import com.hcmute.lms.lmsapi.service.AssessmentService;
import com.hcmute.lms.lmsapi.util.ImportTemplateResponses;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** API bài đánh giá: khung, bản lớp, items, độ phủ và khóa/mở khóa ma trận (ADR 0014, v0.7). */
@Slf4j
@Validated
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class AssessmentController {

  private static final String ID_PATTERN = "^[0-9a-fA-F]{24}$";
  private static final String READ = "T(com.hcmute.lms.lmsapi.enums.AccessType).READ";
  private static final String WRITE = "T(com.hcmute.lms.lmsapi.enums.AccessType).WRITE";

  private final AssessmentService assessmentService;
  private final AssessmentImportService assessmentImportService;

  // ------------------------------------------------------------------ khung theo đề cương

  @GetMapping("/syllabi/{syllabusId}/assessment-templates")
  @PreAuthorize(
      "@scopeAuthorizationService.canAccessSyllabus(authentication.principal, #syllabusId, "
          + READ
          + ")")
  public ResponseEntity<List<AssessmentResponse>> getTemplates(
      @PathVariable("syllabusId")
          @Pattern(regexp = ID_PATTERN, message = "ID đề cương phải là ObjectId 24 ký tự hex")
          String syllabusId) {
    return ResponseEntity.ok(assessmentService.getTemplates(syllabusId));
  }

  @PostMapping("/syllabi/{syllabusId}/assessment-templates")
  @PreAuthorize(
      "hasAnyRole('ADMIN', 'DEAN', 'VICE_DEAN', 'LECTURER') and"
          + " @scopeAuthorizationService.canEditSyllabus(authentication.principal, #syllabusId)")
  public ResponseEntity<AssessmentResponse> createTemplate(
      @PathVariable("syllabusId")
          @Pattern(regexp = ID_PATTERN, message = "ID đề cương phải là ObjectId 24 ký tự hex")
          String syllabusId,
      @Valid @RequestBody AssessmentRequest request) {
    log.info(
        "API request: POST /syllabi/{}/assessment-templates code=[{}]",
        syllabusId,
        request.getCode());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(assessmentService.createTemplate(syllabusId, request));
  }

  // ------------------------------------------------------------------ bản lớp

  @GetMapping("/sections/{sectionId}/assessments")
  @PreAuthorize(
      "@scopeAuthorizationService.canAccessSection(authentication.principal, #sectionId, "
          + READ
          + ")")
  public ResponseEntity<List<AssessmentResponse>> getSectionAssessments(
      @PathVariable("sectionId")
          @Pattern(regexp = ID_PATTERN, message = "ID lớp học phần phải là ObjectId 24 ký tự hex")
          String sectionId) {
    return ResponseEntity.ok(assessmentService.getSectionAssessments(sectionId));
  }

  @PostMapping("/sections/{sectionId}/assessments")
  @PreAuthorize(
      "hasAnyRole('ADMIN', 'DEAN', 'VICE_DEAN', 'LECTURER') and"
          + " @scopeAuthorizationService.canAccessSection(authentication.principal, #sectionId, "
          + WRITE
          + ")")
  public ResponseEntity<AssessmentResponse> createSectionAssessment(
      @PathVariable("sectionId")
          @Pattern(regexp = ID_PATTERN, message = "ID lớp học phần phải là ObjectId 24 ký tự hex")
          String sectionId,
      @Valid @RequestBody AssessmentRequest request) {
    log.info("API request: POST /sections/{}/assessments code=[{}]", sectionId, request.getCode());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(assessmentService.createSectionAssessment(sectionId, request));
  }

  // ------------------------------------------------------------------ import bài đánh giá CSV/XLSX

  @GetMapping(
      value = "/syllabi/{syllabusId}/assessments/import-template",
      produces = {ImportTemplateResponses.CSV_MEDIA_TYPE, ImportTemplateResponses.XLSX_MEDIA_TYPE})
  @PreAuthorize(
      "@scopeAuthorizationService.canAccessSyllabus(authentication.principal, #syllabusId, "
          + READ
          + ")")
  public ResponseEntity<byte[]> getAssessmentImportTemplate(
      @PathVariable("syllabusId")
          @Pattern(regexp = ID_PATTERN, message = "ID đề cương phải là ObjectId 24 ký tự hex")
          String syllabusId,
      @RequestParam(name = "format", defaultValue = "csv") String format,
      @RequestParam(name = "chapterIds", required = false) List<String> chapterIds,
      @RequestParam(name = "part", defaultValue = "items") String part) {
    String normalized = format == null ? "csv" : format.trim().toLowerCase(Locale.ROOT);
    if ("xlsx".equals(normalized)) {
      AssessmentScoreTemplate xlsx =
          assessmentImportService.generateImportTemplateXlsx(syllabusId, chapterIds);
      return ResponseEntity.ok()
          .header(
              HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + xlsx.fileName() + "\"")
          .contentType(MediaType.parseMediaType(ImportTemplateResponses.XLSX_MEDIA_TYPE))
          .body(xlsx.content());
    }
    if ("csv".equals(normalized)) {
      AssessmentScoreTemplate template =
          assessmentImportService.generateImportTemplateCsv(syllabusId, chapterIds, part);
      return ImportTemplateResponses.of(template, "csv");
    }
    throw new AppException(
        ErrorCode.VALIDATION_ERROR,
        HttpStatus.BAD_REQUEST,
        "Định dạng tệp mẫu không hợp lệ: " + format + " (chỉ nhận csv hoặc xlsx)");
  }

  @PostMapping(
      value = "/sections/{sectionId}/assessments/import/preview",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize(
      "hasAnyRole('ADMIN', 'DEAN', 'VICE_DEAN', 'LECTURER') and"
          + " @scopeAuthorizationService.canAccessSection(authentication.principal, #sectionId, "
          + WRITE
          + ")")
  public ResponseEntity<AssessmentImportPreviewResponse> previewSectionAssessmentImport(
      @PathVariable("sectionId")
          @Pattern(regexp = ID_PATTERN, message = "ID lớp học phần phải là ObjectId 24 ký tự hex")
          String sectionId,
      @ModelAttribute AssessmentImportMetadata metadata,
      @RequestPart("file") MultipartFile file,
      @RequestPart(value = "cloWeightsFile", required = false) MultipartFile cloWeightsFile) {
    return ResponseEntity.ok(
        assessmentImportService.previewSectionImport(sectionId, metadata, file, cloWeightsFile));
  }

  @PostMapping(
      value = "/sections/{sectionId}/assessments/import",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize(
      "hasAnyRole('ADMIN', 'DEAN', 'VICE_DEAN', 'LECTURER') and"
          + " @scopeAuthorizationService.canAccessSection(authentication.principal, #sectionId, "
          + WRITE
          + ")")
  public ResponseEntity<AssessmentResponse> importSectionAssessment(
      @PathVariable("sectionId")
          @Pattern(regexp = ID_PATTERN, message = "ID lớp học phần phải là ObjectId 24 ký tự hex")
          String sectionId,
      @ModelAttribute AssessmentImportMetadata metadata,
      @RequestPart("file") MultipartFile file,
      @RequestPart(value = "cloWeightsFile", required = false) MultipartFile cloWeightsFile) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(
            assessmentImportService.importSectionAssessment(
                sectionId, metadata, file, cloWeightsFile));
  }

  @PostMapping(
      value = "/syllabi/{syllabusId}/assessment-templates/import/preview",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize(
      "hasAnyRole('ADMIN', 'DEAN', 'VICE_DEAN', 'LECTURER') and"
          + " @scopeAuthorizationService.canEditSyllabus(authentication.principal, #syllabusId)")
  public ResponseEntity<AssessmentImportPreviewResponse> previewTemplateAssessmentImport(
      @PathVariable("syllabusId")
          @Pattern(regexp = ID_PATTERN, message = "ID đề cương phải là ObjectId 24 ký tự hex")
          String syllabusId,
      @ModelAttribute AssessmentImportMetadata metadata,
      @RequestPart("file") MultipartFile file,
      @RequestPart(value = "cloWeightsFile", required = false) MultipartFile cloWeightsFile) {
    return ResponseEntity.ok(
        assessmentImportService.previewTemplateImport(syllabusId, metadata, file, cloWeightsFile));
  }

  @PostMapping(
      value = "/syllabi/{syllabusId}/assessment-templates/import",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize(
      "hasAnyRole('ADMIN', 'DEAN', 'VICE_DEAN', 'LECTURER') and"
          + " @scopeAuthorizationService.canEditSyllabus(authentication.principal, #syllabusId)")
  public ResponseEntity<AssessmentResponse> importTemplateAssessment(
      @PathVariable("syllabusId")
          @Pattern(regexp = ID_PATTERN, message = "ID đề cương phải là ObjectId 24 ký tự hex")
          String syllabusId,
      @ModelAttribute AssessmentImportMetadata metadata,
      @RequestPart("file") MultipartFile file,
      @RequestPart(value = "cloWeightsFile", required = false) MultipartFile cloWeightsFile) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(
            assessmentImportService.importTemplateAssessment(
                syllabusId, metadata, file, cloWeightsFile));
  }

  @PostMapping(
      value = "/assessments/{id}/items/import/preview",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize(
      "hasAnyRole('ADMIN', 'DEAN', 'VICE_DEAN', 'LECTURER') and"
          + " @scopeAuthorizationService.canAccessAssessment(authentication.principal, #id, "
          + WRITE
          + ")")
  public ResponseEntity<AssessmentImportPreviewResponse> previewItemsImport(
      @PathVariable("id")
          @Pattern(regexp = ID_PATTERN, message = "ID bài đánh giá phải là ObjectId 24 ký tự hex")
          String id,
      @RequestParam(value = "chapterIds", required = false) List<String> chapterIds,
      @RequestPart("file") MultipartFile file,
      @RequestPart(value = "cloWeightsFile", required = false) MultipartFile cloWeightsFile) {
    return ResponseEntity.ok(
        assessmentImportService.previewItemsImport(id, chapterIds, file, cloWeightsFile));
  }

  @PostMapping(
      value = "/assessments/{id}/items/import",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize(
      "hasAnyRole('ADMIN', 'DEAN', 'VICE_DEAN', 'LECTURER') and"
          + " @scopeAuthorizationService.canAccessAssessment(authentication.principal, #id, "
          + WRITE
          + ")")
  public ResponseEntity<AssessmentResponse> importItemsIntoAssessment(
      @PathVariable("id")
          @Pattern(regexp = ID_PATTERN, message = "ID bài đánh giá phải là ObjectId 24 ký tự hex")
          String id,
      @RequestParam(value = "chapterIds", required = false) List<String> chapterIds,
      @RequestPart("file") MultipartFile file,
      @RequestPart(value = "cloWeightsFile", required = false) MultipartFile cloWeightsFile) {
    return ResponseEntity.ok(
        assessmentImportService.importItemsIntoAssessment(id, chapterIds, file, cloWeightsFile));
  }

  // ------------------------------------------------------------------ một bài đánh giá

  @GetMapping("/assessments/{id}")
  @PreAuthorize(
      "@scopeAuthorizationService.canAccessAssessment(authentication.principal, #id, " + READ + ")")
  public ResponseEntity<AssessmentResponse> getAssessment(
      @PathVariable("id")
          @Pattern(regexp = ID_PATTERN, message = "ID bài đánh giá phải là ObjectId 24 ký tự hex")
          String id) {
    return ResponseEntity.ok(assessmentService.getAssessment(id));
  }

  @PutMapping("/assessments/{id}")
  @PreAuthorize(
      "hasAnyRole('ADMIN', 'DEAN', 'VICE_DEAN', 'LECTURER') and"
          + " @scopeAuthorizationService.canAccessAssessment(authentication.principal, #id, "
          + WRITE
          + ")")
  public ResponseEntity<AssessmentResponse> updateAssessment(
      @PathVariable("id")
          @Pattern(regexp = ID_PATTERN, message = "ID bài đánh giá phải là ObjectId 24 ký tự hex")
          String id,
      @Valid @RequestBody AssessmentUpdateRequest request) {
    log.info("API request: PUT /assessments/{}", id);
    return ResponseEntity.ok(assessmentService.updateAssessment(id, request));
  }

  @PutMapping("/assessments/{id}/items")
  @PreAuthorize(
      "hasAnyRole('ADMIN', 'DEAN', 'VICE_DEAN', 'LECTURER') and"
          + " @scopeAuthorizationService.canAccessAssessment(authentication.principal, #id, "
          + WRITE
          + ")")
  public ResponseEntity<AssessmentResponse> replaceItems(
      @PathVariable("id")
          @Pattern(regexp = ID_PATTERN, message = "ID bài đánh giá phải là ObjectId 24 ký tự hex")
          String id,
      @Valid @RequestBody AssessmentItemsRequest request) {
    log.info("API request: PUT /assessments/{}/items", id);
    return ResponseEntity.ok(assessmentService.replaceItems(id, request));
  }

  @GetMapping("/assessments/{id}/coverage")
  @PreAuthorize(
      "@scopeAuthorizationService.canAccessAssessment(authentication.principal, #id, " + READ + ")")
  public ResponseEntity<CoverageResponse> getCoverage(
      @PathVariable("id")
          @Pattern(regexp = ID_PATTERN, message = "ID bài đánh giá phải là ObjectId 24 ký tự hex")
          String id) {
    return ResponseEntity.ok(assessmentService.getCoverage(id));
  }

  // ------------------------------------------------------------------ khóa / mở khóa / xóa bài

  @PostMapping("/assessments/{id}/lock")
  @PreAuthorize(
      "hasAnyRole('ADMIN', 'LECTURER') and"
          + " @scopeAuthorizationService.canLockAssessment(authentication.principal, #id)")
  public ResponseEntity<AssessmentResponse> lock(
      @PathVariable("id")
          @Pattern(regexp = ID_PATTERN, message = "ID bài đánh giá phải là ObjectId 24 ký tự hex")
          String id,
      @AuthenticationPrincipal UserPrincipal principal) {
    log.info("API request: POST /assessments/{}/lock by [{}]", id, principal.getUsername());
    return ResponseEntity.ok(assessmentService.lock(id, principal.getId()));
  }

  @PostMapping("/assessments/{id}/unlock")
  @PreAuthorize(
      "hasAnyRole('ADMIN', 'LECTURER') and"
          + " @scopeAuthorizationService.canLockAssessment(authentication.principal, #id)")
  public ResponseEntity<AssessmentResponse> unlock(
      @PathVariable("id")
          @Pattern(regexp = ID_PATTERN, message = "ID bài đánh giá phải là ObjectId 24 ký tự hex")
          String id,
      @AuthenticationPrincipal UserPrincipal principal) {
    log.info("API request: POST /assessments/{}/unlock by [{}]", id, principal.getUsername());
    return ResponseEntity.ok(assessmentService.unlock(id, principal.getId()));
  }

  @DeleteMapping("/assessments/{id}")
  @PreAuthorize(
      "hasAnyRole('ADMIN', 'DEAN', 'VICE_DEAN', 'LECTURER') and"
          + " @scopeAuthorizationService.canAccessAssessment(authentication.principal, #id, "
          + WRITE
          + ")")
  public ResponseEntity<Void> deleteAssessment(
      @PathVariable("id")
          @Pattern(regexp = ID_PATTERN, message = "ID bài đánh giá phải là ObjectId 24 ký tự hex")
          String id,
      @AuthenticationPrincipal UserPrincipal principal) {
    log.info("API request: DELETE /assessments/{} by [{}]", id, principal.getUsername());
    assessmentService.deleteAssessment(id, principal.getId());
    return ResponseEntity.noContent().build();
  }

  // ------------------------------------------------------------------ xuất tệp CSV mẫu nhập điểm

  @GetMapping(
      value = "/assessments/{id}/scores/template-csv",
      produces = {ImportTemplateResponses.CSV_MEDIA_TYPE, ImportTemplateResponses.XLSX_MEDIA_TYPE})
  @PreAuthorize(
      "@scopeAuthorizationService.canAccessAssessment(authentication.principal, #id, " + READ + ")")
  public ResponseEntity<byte[]> getScoreTemplateCsv(
      @PathVariable("id")
          @Pattern(regexp = ID_PATTERN, message = "ID bài đánh giá phải là ObjectId 24 ký tự hex")
          String id,
      @RequestParam(name = "format", defaultValue = "csv") String format) {
    log.info("API request: GET /assessments/{}/scores/template-csv", id);
    AssessmentScoreTemplate template = assessmentService.generateScoreTemplateCsv(id);
    return ImportTemplateResponses.of(template, format);
  }

  // ------------------------------------------------------------------ xem & xuất danh sách điểm đã
  // nhập

  @GetMapping("/assessments/{id}/scores")
  @PreAuthorize(
      "@scopeAuthorizationService.canAccessAssessment(authentication.principal, #id, " + READ + ")")
  public ResponseEntity<com.hcmute.lms.lmsapi.dto.score.AssessmentScorePageResponse>
      getAssessmentScores(
          @PathVariable("id")
              @Pattern(
                  regexp = ID_PATTERN,
                  message = "ID bài đánh giá phải là ObjectId 24 ký tự hex")
              String id,
          @RequestParam(name = "search", required = false) String search,
          @RequestParam(name = "page", defaultValue = "0") int page,
          @RequestParam(name = "size", defaultValue = "20") int size) {
    log.info("API request: GET /api/v1/assessments/{}/scores", id);
    return ResponseEntity.ok(assessmentService.getAssessmentScores(id, search, page, size));
  }

  @GetMapping("/sections/{sectionId}/assessments/{assessmentId}/scores")
  @PreAuthorize(
      "@scopeAuthorizationService.canAccessSection(authentication.principal, #sectionId, "
          + READ
          + ")")
  public ResponseEntity<com.hcmute.lms.lmsapi.dto.score.AssessmentScorePageResponse>
      getSectionAssessmentScores(
          @PathVariable("sectionId")
              @Pattern(
                  regexp = ID_PATTERN,
                  message = "ID lớp học phần phải là ObjectId 24 ký tự hex")
              String sectionId,
          @PathVariable("assessmentId")
              @Pattern(
                  regexp = ID_PATTERN,
                  message = "ID bài đánh giá phải là ObjectId 24 ký tự hex")
              String assessmentId,
          @RequestParam(name = "search", required = false) String search,
          @RequestParam(name = "page", defaultValue = "0") int page,
          @RequestParam(name = "size", defaultValue = "20") int size) {
    log.info("API request: GET /api/v1/sections/{}/assessments/{}/scores", sectionId, assessmentId);
    return ResponseEntity.ok(
        assessmentService.getSectionAssessmentScores(sectionId, assessmentId, search, page, size));
  }

  @GetMapping("/assessments/{id}/scores/summary")
  @PreAuthorize(
      "@scopeAuthorizationService.canAccessAssessment(authentication.principal, #id, " + READ + ")")
  public ResponseEntity<AssessmentScoreSummaryResponse> getAssessmentScoreSummary(
      @PathVariable("id")
          @Pattern(regexp = ID_PATTERN, message = "ID bài đánh giá phải là ObjectId 24 ký tự hex")
          String id) {
    log.info("API request: GET /api/v1/assessments/{}/scores/summary", id);
    return ResponseEntity.ok(assessmentService.getAssessmentScoreSummary(id));
  }

  @GetMapping("/sections/{sectionId}/assessments/{assessmentId}/scores/summary")
  @PreAuthorize(
      "@scopeAuthorizationService.canAccessSection(authentication.principal, #sectionId, "
          + READ
          + ")")
  public ResponseEntity<AssessmentScoreSummaryResponse> getSectionAssessmentScoreSummary(
      @PathVariable("sectionId")
          @Pattern(regexp = ID_PATTERN, message = "ID lớp học phần phải là ObjectId 24 ký tự hex")
          String sectionId,
      @PathVariable("assessmentId")
          @Pattern(regexp = ID_PATTERN, message = "ID bài đánh giá phải là ObjectId 24 ký tự hex")
          String assessmentId) {
    log.info(
        "API request: GET /api/v1/sections/{}/assessments/{}/scores/summary",
        sectionId,
        assessmentId);
    return ResponseEntity.ok(
        assessmentService.getSectionAssessmentScoreSummary(sectionId, assessmentId));
  }

  @GetMapping(
      value = "/assessments/{id}/scores/export",
      produces = {ImportTemplateResponses.CSV_MEDIA_TYPE, ImportTemplateResponses.XLSX_MEDIA_TYPE})
  @PreAuthorize(
      "@scopeAuthorizationService.canAccessAssessment(authentication.principal, #id, " + READ + ")")
  public ResponseEntity<byte[]> exportAssessmentScores(
      @PathVariable("id")
          @Pattern(regexp = ID_PATTERN, message = "ID bài đánh giá phải là ObjectId 24 ký tự hex")
          String id,
      @RequestParam(name = "format", defaultValue = "csv") String format,
      @RequestParam(name = "search", required = false) String search) {
    log.info("API request: GET /api/v1/assessments/{}/scores/export format=[{}]", id, format);
    AssessmentScoreTemplate exportFile = assessmentService.exportAssessmentScores(id, search);
    return ImportTemplateResponses.of(exportFile, format);
  }

  @GetMapping(
      value = "/sections/{sectionId}/assessments/{assessmentId}/scores/export",
      produces = {ImportTemplateResponses.CSV_MEDIA_TYPE, ImportTemplateResponses.XLSX_MEDIA_TYPE})
  @PreAuthorize(
      "@scopeAuthorizationService.canAccessSection(authentication.principal, #sectionId, "
          + READ
          + ")")
  public ResponseEntity<byte[]> exportSectionAssessmentScores(
      @PathVariable("sectionId")
          @Pattern(regexp = ID_PATTERN, message = "ID lớp học phần phải là ObjectId 24 ký tự hex")
          String sectionId,
      @PathVariable("assessmentId")
          @Pattern(regexp = ID_PATTERN, message = "ID bài đánh giá phải là ObjectId 24 ký tự hex")
          String assessmentId,
      @RequestParam(name = "format", defaultValue = "csv") String format,
      @RequestParam(name = "search", required = false) String search) {
    log.info(
        "API request: GET /api/v1/sections/{}/assessments/{}/scores/export format=[{}]",
        sectionId,
        assessmentId,
        format);
    AssessmentScoreTemplate exportFile =
        assessmentService.exportSectionAssessmentScores(sectionId, assessmentId, search);
    return ImportTemplateResponses.of(exportFile, format);
  }

  // ------------------------------------------------------------------ xem mức độ đạt CLO bài KT

  @GetMapping("/assessments/{id}/attainment")
  @PreAuthorize(
      "@scopeAuthorizationService.canAccessAssessment(authentication.principal, #id, " + READ + ")")
  public ResponseEntity<AssessmentAttainmentPageResponse> getAssessmentAttainment(
      @PathVariable("id")
          @Pattern(regexp = ID_PATTERN, message = "ID bài đánh giá phải là ObjectId 24 ký tự hex")
          String id,
      @RequestParam(name = "cloId", required = false) String cloId,
      @RequestParam(name = "passed", required = false) Boolean passed,
      @RequestParam(name = "search", required = false) String search,
      @RequestParam(name = "page", defaultValue = "0") int page,
      @RequestParam(name = "size", defaultValue = "20") int size) {
    log.info("API request: GET /api/v1/assessments/{}/attainment", id);
    return ResponseEntity.ok(
        assessmentService.getAssessmentAttainment(id, cloId, passed, search, page, size));
  }

  @GetMapping("/sections/{sectionId}/assessments/{assessmentId}/attainment")
  @PreAuthorize(
      "@scopeAuthorizationService.canAccessSection(authentication.principal, #sectionId, "
          + READ
          + ")")
  public ResponseEntity<AssessmentAttainmentPageResponse> getSectionAssessmentAttainment(
      @PathVariable("sectionId")
          @Pattern(regexp = ID_PATTERN, message = "ID lớp học phần phải là ObjectId 24 ký tự hex")
          String sectionId,
      @PathVariable("assessmentId")
          @Pattern(regexp = ID_PATTERN, message = "ID bài đánh giá phải là ObjectId 24 ký tự hex")
          String assessmentId,
      @RequestParam(name = "cloId", required = false) String cloId,
      @RequestParam(name = "passed", required = false) Boolean passed,
      @RequestParam(name = "search", required = false) String search,
      @RequestParam(name = "page", defaultValue = "0") int page,
      @RequestParam(name = "size", defaultValue = "20") int size) {
    log.info(
        "API request: GET /api/v1/sections/{}/assessments/{}/attainment", sectionId, assessmentId);
    return ResponseEntity.ok(
        assessmentService.getSectionAssessmentAttainment(
            sectionId, assessmentId, cloId, passed, search, page, size));
  }
}
