package com.hcmute.lms.lmsapi.controller;

import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.common.AuditLogResponse;
import com.hcmute.lms.lmsapi.dto.common.AuditScoreDiffResponse;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.service.AuditLogQueryService;
import com.hcmute.lms.lmsapi.util.PageableValidationUtils;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST Controller xem nhật ký thao tác (F01 / US-04). Chỉ đọc; việc ghi nhật ký do các nghiệp vụ
 * gọi {@code AuditService}. ADMIN xem toàn hệ thống; DEAN/VICE_DEAN xem theo phạm vi Khoa.
 */
@Slf4j
@Validated
@RestController
@RequestMapping("/api/v1/audit-logs")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN', 'DEAN', 'VICE_DEAN')")
public class AuditLogController {

  private final AuditLogQueryService auditLogQueryService;

  @GetMapping
  public ResponseEntity<PageResponse<AuditLogResponse>> getAuditLogs(
      @RequestParam(required = false) AuditAction action,
      @RequestParam(required = false) @Size(max = 64, message = "Tên collection tối đa 64 ký tự")
          String entity,
      @RequestParam(required = false) @Size(max = 64, message = "ID thực thể tối đa 64 ký tự")
          String entityId,
      @RequestParam(required = false)
          @Pattern(
              regexp = "^[0-9a-fA-F]{24}$",
              message = "Định dạng định danh (ObjectId) không hợp lệ")
          String userId,
      @RequestParam(required = false)
          @Pattern(
              regexp = "^[0-9a-fA-F]{24}$",
              message = "Định dạng định danh Khoa (ObjectId) không hợp lệ")
          String facultyId,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          Instant from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          Instant to,
      @RequestParam(defaultValue = "0", required = false)
          @Min(value = 0, message = "Chỉ số trang (page) phải lớn hơn hoặc bằng 0")
          Integer page,
      @RequestParam(defaultValue = "20", required = false)
          @Min(value = 1, message = "Kích thước trang (size) phải lớn hơn hoặc bằng 1")
          @Max(value = 100, message = "Kích thước trang (size) phải nằm trong khoảng từ 1 đến 100")
          Integer size,
      @AuthenticationPrincipal UserPrincipal principal) {

    log.debug("API request: GET /api/v1/audit-logs page [{}] size [{}]", page, size);
    PageableValidationUtils.validate(page, size);
    return ResponseEntity.ok(
        auditLogQueryService.searchAuditLogs(
            userId,
            facultyId,
            entity,
            entityId,
            action,
            from,
            to,
            page != null ? page : PageableValidationUtils.DEFAULT_PAGE,
            size != null ? size : PageableValidationUtils.DEFAULT_SIZE,
            principal));
  }

  @GetMapping("/{id}/score-diffs")
  public ResponseEntity<PageResponse<AuditScoreDiffResponse>> getScoreDiffs(
      @PathVariable("id")
          @Pattern(
              regexp = "^[0-9a-fA-F]{24}$",
              message = "Định dạng định danh (ObjectId) không hợp lệ")
          String id,
      @RequestParam(required = false)
          @Size(max = 120, message = "Từ khóa tìm kiếm tối đa 120 ký tự")
          String search,
      @RequestParam(required = false) @Size(max = 40, message = "Mã CLO tối đa 40 ký tự")
          String cloCode,
      @RequestParam(required = false) @Size(max = 40, message = "Mã câu hỏi tối đa 40 ký tự")
          String itemCode,
      @RequestParam(defaultValue = "0", required = false)
          @Min(value = 0, message = "Chỉ số trang (page) phải lớn hơn hoặc bằng 0")
          Integer page,
      @RequestParam(defaultValue = "50", required = false)
          @Min(value = 1, message = "Kích thước trang (size) phải lớn hơn hoặc bằng 1")
          @Max(value = 100, message = "Kích thước trang (size) phải nằm trong khoảng từ 1 đến 100")
          Integer size,
      @AuthenticationPrincipal UserPrincipal principal) {

    log.debug(
        "API request: GET /api/v1/audit-logs/{}/score-diffs page [{}] size [{}]", id, page, size);
    PageableValidationUtils.validate(page, size);
    return ResponseEntity.ok(
        auditLogQueryService.getScoreDiffs(
            id,
            search,
            cloCode,
            itemCode,
            page != null ? page : PageableValidationUtils.DEFAULT_PAGE,
            size != null ? size : 50,
            principal));
  }
}
