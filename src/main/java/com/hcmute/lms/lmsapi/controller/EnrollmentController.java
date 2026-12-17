package com.hcmute.lms.lmsapi.controller;

import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.common.CsvImportResultResponse;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.section.EnrollmentImportResponse;
import com.hcmute.lms.lmsapi.dto.section.EnrollmentListResponse;
import com.hcmute.lms.lmsapi.dto.section.EnrollmentResponse;
import com.hcmute.lms.lmsapi.dto.section.EnrollmentStatusUpdateRequest;
import com.hcmute.lms.lmsapi.dto.section.StudentEnrollmentBriefResponse;
import com.hcmute.lms.lmsapi.enums.EnrollmentStatus;
import com.hcmute.lms.lmsapi.service.EnrollmentService;
import com.hcmute.lms.lmsapi.util.ImportFiles;
import com.hcmute.lms.lmsapi.util.ImportTemplateResponses;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** API ghi danh sinh viên vào lớp học phần (F05a / US-20). */
@Slf4j
@Validated
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class EnrollmentController {

  private final EnrollmentService enrollmentService;

  @GetMapping("/sections/{sectionId}/enrollments")
  @PreAuthorize(
      "@scopeAuthorizationService.canAccessSection(authentication.principal, #sectionId, T(com.hcmute.lms.lmsapi.enums.AccessType).READ)")
  public ResponseEntity<EnrollmentListResponse> getEnrollments(
      @PathVariable("sectionId")
          @Pattern(
              regexp = "^[0-9a-fA-F]{24}$",
              message = "ID lớp học phần phải là ObjectId 24 ký tự hex")
          String sectionId,
      @RequestParam(name = "status", required = false) EnrollmentStatus status,
      @RequestParam(name = "search", required = false) String search,
      @RequestParam(name = "page", defaultValue = "0") int page,
      @RequestParam(name = "size", defaultValue = "20") int size) {
    return ResponseEntity.ok(
        enrollmentService.getEnrollments(sectionId, status, search, page, size));
  }

  @GetMapping("/sections/enrollments")
  @PreAuthorize("hasAnyRole('ADMIN', 'DEAN', 'VICE_DEAN', 'LECTURER')")
  public ResponseEntity<PageResponse<StudentEnrollmentBriefResponse>> getEnrollmentsBySections(
      @RequestParam(name = "sectionIds") List<String> sectionIds,
      @RequestParam(name = "status", required = false) EnrollmentStatus status,
      @RequestParam(name = "search", required = false) String search,
      @RequestParam(name = "page", defaultValue = "0") int page,
      @RequestParam(name = "size", defaultValue = "20") int size,
      @AuthenticationPrincipal UserPrincipal principal) {
    return ResponseEntity.ok(
        enrollmentService.getEnrollmentsBySections(
            sectionIds, status, search, page, size, principal));
  }

  @PostMapping(
      value = "/sections/{sectionId}/enrollments/import",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize(
      "@scopeAuthorizationService.canAccessSection(authentication.principal, #sectionId, T(com.hcmute.lms.lmsapi.enums.AccessType).WRITE)")
  public ResponseEntity<EnrollmentImportResponse> importEnrollments(
      @PathVariable("sectionId")
          @Pattern(
              regexp = "^[0-9a-fA-F]{24}$",
              message = "ID lớp học phần phải là ObjectId 24 ký tự hex")
          String sectionId,
      @RequestPart("file") MultipartFile file,
      @AuthenticationPrincipal UserPrincipal principal)
      throws IOException {
    String actor = principal != null ? principal.getUsername() : "system";
    log.info(
        "API request: POST /api/v1/sections/{}/enrollments/import size=[{}] by [{}]",
        sectionId,
        file.getSize(),
        actor);
    // .xlsx được đổi sang CSV trước khi vào bộ đọc danh sách lớp (ADR 0015)
    try (InputStream csv = new ByteArrayInputStream(ImportFiles.toCsvBytes(file))) {
      return ResponseEntity.ok(enrollmentService.importEnrollments(sectionId, csv, actor));
    }
  }

  @PutMapping("/enrollments/{id}/status")
  @PreAuthorize(
      "@scopeAuthorizationService.canAccessEnrollment(authentication.principal, #id, T(com.hcmute.lms.lmsapi.enums.AccessType).WRITE)")
  public ResponseEntity<EnrollmentResponse> updateStatus(
      @PathVariable("id")
          @Pattern(
              regexp = "^[0-9a-fA-F]{24}$",
              message = "ID ghi danh phải là ObjectId 24 ký tự hex")
          String id,
      @Valid @RequestBody EnrollmentStatusUpdateRequest request,
      @AuthenticationPrincipal UserPrincipal principal) {
    String actor = principal != null ? principal.getUsername() : "system";
    log.info(
        "API request: PUT /api/v1/enrollments/{}/status to [{}] by [{}]",
        id,
        request.getStatus(),
        actor);
    return ResponseEntity.ok(enrollmentService.updateStatus(id, request, actor));
  }

  @GetMapping(
      value = "/sections/{sectionId}/enrollments/import-template",
      produces = {ImportTemplateResponses.CSV_MEDIA_TYPE, ImportTemplateResponses.XLSX_MEDIA_TYPE})
  @PreAuthorize(
      "@scopeAuthorizationService.canAccessSection(authentication.principal, #sectionId, T(com.hcmute.lms.lmsapi.enums.AccessType).READ)"
          + " or @scopeAuthorizationService.canManageSection(authentication.principal, #sectionId)")
  public ResponseEntity<byte[]> getSectionEnrollmentTemplate(
      @PathVariable("sectionId")
          @Pattern(
              regexp = "^[0-9a-fA-F]{24}$",
              message = "ID lớp học phần phải là ObjectId 24 ký tự hex")
          String sectionId,
      @RequestParam(name = "format", defaultValue = "csv") String format) {
    AssessmentScoreTemplate template = enrollmentService.generateTemplateCsv();
    return ImportTemplateResponses.of(template, format);
  }

  @GetMapping(
      value = "/enrollments/import-template",
      produces = {ImportTemplateResponses.CSV_MEDIA_TYPE, ImportTemplateResponses.XLSX_MEDIA_TYPE})
  @PreAuthorize("hasAnyRole('ADMIN', 'DEAN', 'VICE_DEAN', 'LECTURER')")
  public ResponseEntity<byte[]> getBulkEnrollmentTemplate(
      @RequestParam(name = "format", defaultValue = "csv") String format) {
    AssessmentScoreTemplate template = enrollmentService.generateBulkTemplateCsv();
    return ImportTemplateResponses.of(template, format);
  }

  @PostMapping(value = "/enrollments/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize("hasAnyRole('ADMIN', 'DEAN', 'VICE_DEAN', 'LECTURER')")
  public ResponseEntity<CsvImportResultResponse> importEnrollmentsBulk(
      @RequestPart("file") MultipartFile file, @AuthenticationPrincipal UserPrincipal principal) {
    log.info("API request: POST /api/v1/enrollments/import file=[{}]", file.getOriginalFilename());
    return ResponseEntity.ok(enrollmentService.importEnrollmentsBulk(file, principal));
  }
}
