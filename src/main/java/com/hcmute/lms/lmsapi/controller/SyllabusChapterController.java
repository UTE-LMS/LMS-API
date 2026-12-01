package com.hcmute.lms.lmsapi.controller;

import com.hcmute.lms.lmsapi.dto.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.SyllabusChapterImportResponse;
import com.hcmute.lms.lmsapi.dto.SyllabusChapterRequest;
import com.hcmute.lms.lmsapi.dto.SyllabusChapterResponse;
import com.hcmute.lms.lmsapi.service.SyllabusChapterService;
import com.hcmute.lms.lmsapi.util.ImportTemplateResponses;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** API quản lý danh sách chương (import CSV/XLSX) và gán CLO theo từng chương của đề cương. */
@Slf4j
@Validated
@RestController
@RequestMapping("/api/v1/syllabi/{syllabusId}/chapters")
@RequiredArgsConstructor
public class SyllabusChapterController {

  private static final String ID_PATTERN = "^[0-9a-fA-F]{24}$";

  private final SyllabusChapterService chapterService;

  @GetMapping
  public ResponseEntity<List<SyllabusChapterResponse>> getChapters(
      @PathVariable("syllabusId")
          @Pattern(regexp = ID_PATTERN, message = "ID đề cương phải là ObjectId 24 ký tự hex")
          String syllabusId) {
    return ResponseEntity.ok(chapterService.getChapters(syllabusId));
  }

  @GetMapping(
      value = "/import-template",
      produces = {ImportTemplateResponses.CSV_MEDIA_TYPE, ImportTemplateResponses.XLSX_MEDIA_TYPE})
  @PreAuthorize(
      "hasRole('ADMIN') or (hasRole('PROGRAM_MANAGER') and"
          + " @scopeAuthorizationService.canManageSyllabus(authentication.principal, #syllabusId))")
  public ResponseEntity<byte[]> getImportTemplate(
      @PathVariable("syllabusId")
          @Pattern(regexp = ID_PATTERN, message = "ID đề cương phải là ObjectId 24 ký tự hex")
          String syllabusId,
      @RequestParam(name = "format", defaultValue = "csv") String format) {
    log.info(
        "API request: GET /syllabi/{}/chapters/import-template format=[{}]", syllabusId, format);
    AssessmentScoreTemplate template = chapterService.generateImportTemplateCsv(syllabusId);
    return ImportTemplateResponses.of(template, format);
  }

  @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize(
      "hasRole('ADMIN') or (hasRole('PROGRAM_MANAGER') and"
          + " @scopeAuthorizationService.canManageSyllabus(authentication.principal, #syllabusId))")
  public ResponseEntity<SyllabusChapterImportResponse> importChapters(
      @PathVariable("syllabusId")
          @Pattern(regexp = ID_PATTERN, message = "ID đề cương phải là ObjectId 24 ký tự hex")
          String syllabusId,
      @RequestPart("file") MultipartFile file) {
    log.info(
        "API request: POST /syllabi/{}/chapters/import file=[{}]",
        syllabusId,
        file != null ? file.getOriginalFilename() : "null");
    return ResponseEntity.ok(chapterService.importChapters(syllabusId, file));
  }

  @PutMapping("/{chapterId}")
  @PreAuthorize(
      "hasRole('ADMIN') or (hasRole('PROGRAM_MANAGER') and"
          + " @scopeAuthorizationService.canManageSyllabus(authentication.principal, #syllabusId))")
  public ResponseEntity<SyllabusChapterResponse> updateChapter(
      @PathVariable("syllabusId")
          @Pattern(regexp = ID_PATTERN, message = "ID đề cương phải là ObjectId 24 ký tự hex")
          String syllabusId,
      @PathVariable("chapterId")
          @Pattern(regexp = ID_PATTERN, message = "ID chương phải là ObjectId 24 ký tự hex")
          String chapterId,
      @Valid @RequestBody SyllabusChapterRequest request) {
    log.info("API request: PUT /syllabi/{}/chapters/{}", syllabusId, chapterId);
    return ResponseEntity.ok(chapterService.updateChapter(syllabusId, chapterId, request));
  }

  @DeleteMapping("/{chapterId}")
  @PreAuthorize(
      "hasRole('ADMIN') or (hasRole('PROGRAM_MANAGER') and"
          + " @scopeAuthorizationService.canManageSyllabus(authentication.principal, #syllabusId))")
  public ResponseEntity<Void> deleteChapter(
      @PathVariable("syllabusId")
          @Pattern(regexp = ID_PATTERN, message = "ID đề cương phải là ObjectId 24 ký tự hex")
          String syllabusId,
      @PathVariable("chapterId")
          @Pattern(regexp = ID_PATTERN, message = "ID chương phải là ObjectId 24 ký tự hex")
          String chapterId) {
    log.info("API request: DELETE /syllabi/{}/chapters/{}", syllabusId, chapterId);
    chapterService.deleteChapter(syllabusId, chapterId);
    return ResponseEntity.noContent().build();
  }
}
