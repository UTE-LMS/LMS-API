package com.hcmute.lms.lmsapi.controller;

import com.hcmute.lms.lmsapi.dto.syllabus.SyllabusChapterResponse;
import com.hcmute.lms.lmsapi.service.SyllabusChapterService;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * API tra cứu danh sách chương và CLO của đề cương. Việc tạo/cập nhật chương được thực hiện đồng
 * thời khi import đề cương tại {@code /api/v1/courses/{courseId}/syllabi/import}.
 */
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
}
