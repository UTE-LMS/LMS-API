package com.hcmute.lms.lmsapi.controller;

import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.section.AcademicYearCreateRequest;
import com.hcmute.lms.lmsapi.dto.section.AcademicYearGroupResponse;
import com.hcmute.lms.lmsapi.dto.section.TermResponse;
import com.hcmute.lms.lmsapi.dto.section.TermStatusUpdateRequest;
import com.hcmute.lms.lmsapi.enums.TermStatus;
import com.hcmute.lms.lmsapi.service.TermService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.security.Principal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@Validated
@RestController
@RequestMapping("/api/v1/terms")
@RequiredArgsConstructor
public class TermController {

  private final TermService termService;

  @GetMapping
  @PreAuthorize("isAuthenticated()")
  public ResponseEntity<PageResponse<TermResponse>> getTerms(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) String academicYear,
      @RequestParam(required = false) TermStatus status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return ResponseEntity.ok(termService.getTerms(search, academicYear, status, page, size));
  }

  @GetMapping("/grouped")
  @PreAuthorize("isAuthenticated()")
  public ResponseEntity<List<AcademicYearGroupResponse>> getTermsGrouped(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) TermStatus status) {
    return ResponseEntity.ok(termService.getTermsGrouped(search, status));
  }

  @GetMapping("/{id}")
  @PreAuthorize("isAuthenticated()")
  public ResponseEntity<TermResponse> getTerm(
      @PathVariable("id")
          @Pattern(
              regexp = "^[0-9a-fA-F]{24}$",
              message = "ID học kỳ phải là ObjectId 24 ký tự hex")
          String id) {
    return ResponseEntity.ok(termService.getTerm(id));
  }

  @PostMapping("/academic-years")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<AcademicYearGroupResponse> createAcademicYear(
      @Valid @RequestBody AcademicYearCreateRequest request) {
    log.info(
        "API request: POST /api/v1/terms/academic-years academicYear=[{}]",
        request.getAcademicYear());
    return ResponseEntity.status(HttpStatus.CREATED).body(termService.createAcademicYear(request));
  }

  @PutMapping("/{id}/status")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<TermResponse> updateStatus(
      @PathVariable("id")
          @Pattern(
              regexp = "^[0-9a-fA-F]{24}$",
              message = "ID học kỳ phải là ObjectId 24 ký tự hex")
          String id,
      @Valid @RequestBody TermStatusUpdateRequest request,
      Principal principal) {
    String actor = principal != null ? principal.getName() : "system";
    log.info(
        "API request: PUT /api/v1/terms/{}/status to [{}] by [{}]", id, request.getStatus(), actor);
    return ResponseEntity.ok(termService.updateStatus(id, request, actor));
  }

  @DeleteMapping("/{id}")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<Void> deleteTerm(
      @PathVariable("id")
          @Pattern(
              regexp = "^[0-9a-fA-F]{24}$",
              message = "ID học kỳ phải là ObjectId 24 ký tự hex")
          String id) {
    log.info("API request: DELETE /api/v1/terms/{}", id);
    termService.deleteTerm(id);
    return ResponseEntity.noContent().build();
  }

  @DeleteMapping("/academic-years/{academicYear}")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<Void> deleteAcademicYear(
      @PathVariable("academicYear")
          @Pattern(regexp = "^\\d{4}-\\d{4}$", message = "Năm học phải theo định dạng YYYY-YYYY")
          String academicYear) {
    log.info("API request: DELETE /api/v1/terms/academic-years/{}", academicYear);
    termService.deleteAcademicYear(academicYear);
    return ResponseEntity.noContent().build();
  }
}
