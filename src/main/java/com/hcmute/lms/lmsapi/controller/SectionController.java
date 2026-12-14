package com.hcmute.lms.lmsapi.controller;

import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.auth.UserResponse;
import com.hcmute.lms.lmsapi.dto.common.CsvImportResultResponse;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.section.SectionRequest;
import com.hcmute.lms.lmsapi.dto.section.SectionResponse;
import com.hcmute.lms.lmsapi.dto.section.SectionStatusUpdateRequest;
import com.hcmute.lms.lmsapi.dto.section.SectionUpdateRequest;
import com.hcmute.lms.lmsapi.service.ScopeAuthorizationService;
import com.hcmute.lms.lmsapi.service.SectionService;
import com.hcmute.lms.lmsapi.util.ImportTemplateResponses;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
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

/** API lớp học phần (F05a / US-19). */
@Slf4j
@Validated
@RestController
@RequestMapping("/api/v1/sections")
@RequiredArgsConstructor
public class SectionController {

  private final SectionService sectionService;
  private final ScopeAuthorizationService scopeAuthorizationService;

  @GetMapping
  @PreAuthorize("isAuthenticated()")
  public ResponseEntity<PageResponse<SectionResponse>> getSections(
      @RequestParam(required = false) String academicYear,
      @RequestParam(required = false) String termId,
      @RequestParam(required = false) String courseId,
      @RequestParam(required = false) List<String> lecturerIds,
      @RequestParam(required = false) String search,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      @AuthenticationPrincipal UserPrincipal principal) {
    return ResponseEntity.ok(
        sectionService.getSections(
            principal, academicYear, termId, courseId, lecturerIds, search, page, size));
  }

  @GetMapping("/lecturers")
  @PreAuthorize("hasAnyRole('ADMIN', 'DEAN', 'VICE_DEAN')")
  public ResponseEntity<List<UserResponse>> getActiveLecturers(
      @RequestParam(required = false) String facultyId) {
    log.debug("API request: GET /api/v1/sections/lecturers facultyId=[{}]", facultyId);
    return ResponseEntity.ok(sectionService.getActiveLecturers(facultyId));
  }

  @GetMapping("/{id}")
  @PreAuthorize(
      "@scopeAuthorizationService.canAccessSection(authentication.principal, #id, T(com.hcmute.lms.lmsapi.enums.AccessType).READ)"
          + " or @scopeAuthorizationService.canManageSection(authentication.principal, #id)")
  public ResponseEntity<SectionResponse> getSection(
      @PathVariable("id")
          @Pattern(
              regexp = "^[0-9a-fA-F]{24}$",
              message = "ID lớp học phần phải là ObjectId 24 ký tự hex")
          String id) {
    return ResponseEntity.ok(sectionService.getSection(id));
  }

  @GetMapping("/{id}/assessments-workspace")
  @PreAuthorize(
      "@scopeAuthorizationService.canAccessSection(authentication.principal, #id, T(com.hcmute.lms.lmsapi.enums.AccessType).READ)")
  public ResponseEntity<com.hcmute.lms.lmsapi.dto.section.SectionAssessmentsWorkspaceResponse>
      getAssessmentsWorkspace(
          @PathVariable("id")
              @Pattern(
                  regexp = "^[0-9a-fA-F]{24}$",
                  message = "ID lớp học phần phải là ObjectId 24 ký tự hex")
              String id,
          @AuthenticationPrincipal UserPrincipal principal) {
    return ResponseEntity.ok(sectionService.getAssessmentsWorkspace(id, principal));
  }

  @PostMapping
  @PreAuthorize(
      "@scopeAuthorizationService.canManageCourseSections(authentication.principal, #request.courseId)")
  public ResponseEntity<SectionResponse> createSection(@Valid @RequestBody SectionRequest request) {
    log.info("API request: POST /api/v1/sections code=[{}]", request.getCode());
    return ResponseEntity.status(HttpStatus.CREATED).body(sectionService.createSection(request));
  }

  @PutMapping("/{id}")
  @PreAuthorize("@scopeAuthorizationService.canManageSection(authentication.principal, #id)")
  public ResponseEntity<SectionResponse> updateSection(
      @PathVariable("id")
          @Pattern(
              regexp = "^[0-9a-fA-F]{24}$",
              message = "ID lớp học phần phải là ObjectId 24 ký tự hex")
          String id,
      @Valid @RequestBody SectionUpdateRequest request) {
    log.info("API request: PUT /api/v1/sections/{}", id);
    return ResponseEntity.ok(sectionService.updateLecturers(id, request));
  }

  @PutMapping("/{id}/status")
  @PreAuthorize(
      "@scopeAuthorizationService.canManageSection(authentication.principal, #id) or"
          + " @scopeAuthorizationService.canAccessSection(authentication.principal, #id,"
          + " T(com.hcmute.lms.lmsapi.enums.AccessType).WRITE)")
  public ResponseEntity<SectionResponse> updateStatus(
      @PathVariable("id")
          @Pattern(
              regexp = "^[0-9a-fA-F]{24}$",
              message = "ID lớp học phần phải là ObjectId 24 ký tự hex")
          String id,
      @Valid @RequestBody SectionStatusUpdateRequest request,
      @AuthenticationPrincipal UserPrincipal principal) {
    String actor = principal != null ? principal.getUsername() : "system";
    boolean canReopenLocked = scopeAuthorizationService.canManageSection(principal, id);
    log.info(
        "API request: PUT /api/v1/sections/{}/status to [{}] by [{}]",
        id,
        request.getStatus(),
        actor);
    return ResponseEntity.ok(sectionService.updateStatus(id, request, actor, canReopenLocked));
  }

  @GetMapping(
      value = "/import-template",
      produces = {ImportTemplateResponses.CSV_MEDIA_TYPE, ImportTemplateResponses.XLSX_MEDIA_TYPE})
  @PreAuthorize("hasAnyRole('ADMIN', 'DEAN', 'VICE_DEAN')")
  public ResponseEntity<byte[]> getImportTemplate(
      @RequestParam(name = "format", defaultValue = "csv") String format) {
    log.info("API request: GET /api/v1/sections/import-template");
    AssessmentScoreTemplate template = sectionService.generateTemplateCsv();
    return ImportTemplateResponses.of(template, format);
  }

  @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize("hasAnyRole('ADMIN', 'DEAN', 'VICE_DEAN')")
  public ResponseEntity<CsvImportResultResponse> importSections(
      @RequestPart("file") MultipartFile file, @AuthenticationPrincipal UserPrincipal principal) {
    log.info("API request: POST /api/v1/sections/import file=[{}]", file.getOriginalFilename());
    return ResponseEntity.ok(sectionService.importSections(file, principal));
  }
}
