package com.hcmute.lms.lmsapi.controller;

import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.notification.AffectedStudentResponse;
import com.hcmute.lms.lmsapi.dto.notification.CoverageNotificationResponse;
import com.hcmute.lms.lmsapi.dto.notification.ReconcileResponse;
import com.hcmute.lms.lmsapi.service.CoverageNotificationService;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN', 'DEAN', 'VICE_DEAN')")
public class CoverageNotificationController {
  private final CoverageNotificationService service;

  @PostMapping("/reconcile")
  @PreAuthorize("hasRole('ADMIN')")
  public ReconcileResponse reconcile(
      @AuthenticationPrincipal UserPrincipal principal,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return service.reconcile(principal, page, size);
  }

  @GetMapping
  public PageResponse<CoverageNotificationResponse> list(
      @AuthenticationPrincipal UserPrincipal principal,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      @RequestParam(required = false) Boolean unread,
      @RequestParam(required = false) Boolean resolved) {
    return service.list(principal, page, size, unread, resolved);
  }

  @GetMapping("/unread-count")
  public Map<String, Long> unreadCount(@AuthenticationPrincipal UserPrincipal principal) {
    return Map.of("count", service.unreadCount(principal));
  }

  @PutMapping("/{id}/read")
  public void markRead(@AuthenticationPrincipal UserPrincipal principal, @PathVariable String id) {
    service.markRead(principal, id);
  }

  @GetMapping("/{id}/students")
  public PageResponse<AffectedStudentResponse> students(
      @AuthenticationPrincipal UserPrincipal principal,
      @PathVariable String id,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return service.students(principal, id, page, size);
  }
}
