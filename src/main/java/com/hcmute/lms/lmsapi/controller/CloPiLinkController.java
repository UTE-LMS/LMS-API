package com.hcmute.lms.lmsapi.controller;

import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.syllabus.CloPiLinkImportResponse;
import com.hcmute.lms.lmsapi.dto.syllabus.CloPiLinkResponse;
import com.hcmute.lms.lmsapi.dto.syllabus.CloPiMatrixResponse;
import com.hcmute.lms.lmsapi.service.CloPiLinkService;
import com.hcmute.lms.lmsapi.util.ImportTemplateResponses;
import jakarta.validation.constraints.Pattern;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Validated
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class CloPiLinkController {

  private static final String ID_PATTERN = "^[0-9a-fA-F]{24}$";

  private final CloPiLinkService cloPiLinkService;

  @GetMapping("/syllabi/{syllabusId}/clo-pi-links")
  public ResponseEntity<List<CloPiLinkResponse>> getLinks(
      @PathVariable("syllabusId")
          @Pattern(regexp = ID_PATTERN, message = "ID đề cương phải là ObjectId 24 ký tự hex")
          String syllabusId,
      @RequestParam(value = "programVersionId", required = false) String programVersionId) {
    return ResponseEntity.ok(cloPiLinkService.getLinks(syllabusId, programVersionId));
  }

  @GetMapping("/syllabi/{syllabusId}/clo-pi-matrix")
  public ResponseEntity<CloPiMatrixResponse> getMatrix(
      @PathVariable("syllabusId")
          @Pattern(regexp = ID_PATTERN, message = "ID đề cương phải là ObjectId 24 ký tự hex")
          String syllabusId,
      @RequestParam("programVersionId")
          @Pattern(regexp = ID_PATTERN, message = "ID phiên bản CTĐT phải là ObjectId 24 ký tự hex")
          String programVersionId) {
    return ResponseEntity.ok(cloPiLinkService.getMatrix(syllabusId, programVersionId));
  }

  @GetMapping(
      value = "/syllabi/{syllabusId}/clo-pi-links/import-template",
      produces = {ImportTemplateResponses.CSV_MEDIA_TYPE, ImportTemplateResponses.XLSX_MEDIA_TYPE})
  @PreAuthorize(
      "hasRole('ADMIN') or (hasAnyRole('DEAN', 'VICE_DEAN') and @scopeAuthorizationService.canAccessProgramVersion(authentication.principal, #programVersionId, T(com.hcmute.lms.lmsapi.enums.AccessType).WRITE))")
  public ResponseEntity<byte[]> getImportTemplate(
      @PathVariable("syllabusId")
          @Pattern(regexp = ID_PATTERN, message = "ID đề cương phải là ObjectId 24 ký tự hex")
          String syllabusId,
      @RequestParam("programVersionId")
          @Pattern(regexp = ID_PATTERN, message = "ID phiên bản CTĐT phải là ObjectId 24 ký tự hex")
          String programVersionId,
      @RequestParam(name = "format", defaultValue = "csv") String format) {
    log.info(
        "API request: GET /api/v1/syllabi/{}/clo-pi-links/import-template format=[{}]",
        syllabusId,
        format);
    AssessmentScoreTemplate template =
        cloPiLinkService.generateImportTemplate(syllabusId, programVersionId, format);
    return ImportTemplateResponses.of(template, format);
  }

  @PostMapping(
      value = "/syllabi/{syllabusId}/clo-pi-links/import/preview",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize(
      "hasRole('ADMIN') or (hasAnyRole('DEAN', 'VICE_DEAN') and @scopeAuthorizationService.canAccessProgramVersion(authentication.principal, #programVersionId, T(com.hcmute.lms.lmsapi.enums.AccessType).WRITE))")
  public ResponseEntity<CloPiLinkImportResponse> previewImportLinks(
      @PathVariable("syllabusId")
          @Pattern(regexp = ID_PATTERN, message = "ID đề cương phải là ObjectId 24 ký tự hex")
          String syllabusId,
      @RequestParam("programVersionId")
          @Pattern(regexp = ID_PATTERN, message = "ID phiên bản CTĐT phải là ObjectId 24 ký tự hex")
          String programVersionId,
      @RequestPart("file") MultipartFile file) {
    log.info(
        "API request: POST /api/v1/syllabi/{}/clo-pi-links/import/preview pv=[{}]",
        syllabusId,
        programVersionId);
    return ResponseEntity.ok(
        cloPiLinkService.previewImportLinks(syllabusId, programVersionId, file));
  }

  @PostMapping(
      value = "/syllabi/{syllabusId}/clo-pi-links/import",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize(
      "hasRole('ADMIN') or (hasAnyRole('DEAN', 'VICE_DEAN') and @scopeAuthorizationService.canAccessProgramVersion(authentication.principal, #programVersionId, T(com.hcmute.lms.lmsapi.enums.AccessType).WRITE))")
  public ResponseEntity<CloPiLinkImportResponse> importLinks(
      @PathVariable("syllabusId")
          @Pattern(regexp = ID_PATTERN, message = "ID đề cương phải là ObjectId 24 ký tự hex")
          String syllabusId,
      @RequestParam("programVersionId")
          @Pattern(regexp = ID_PATTERN, message = "ID phiên bản CTĐT phải là ObjectId 24 ký tự hex")
          String programVersionId,
      @RequestPart("file") MultipartFile file,
      @AuthenticationPrincipal UserPrincipal principal) {
    log.info(
        "API request: POST /api/v1/syllabi/{}/clo-pi-links/import pv=[{}]",
        syllabusId,
        programVersionId);
    String actorId = principal != null ? principal.getId() : null;
    return ResponseEntity.ok(
        cloPiLinkService.importLinks(syllabusId, programVersionId, file, actorId));
  }
}
