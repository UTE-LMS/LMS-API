package com.hcmute.lms.lmsapi.service;

import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.notification.AffectedStudentResponse;
import com.hcmute.lms.lmsapi.dto.notification.CoverageNotificationResponse;
import com.hcmute.lms.lmsapi.dto.notification.ReconcileResponse;

public interface CoverageNotificationService {
  PageResponse<CoverageNotificationResponse> list(
      UserPrincipal principal, int page, int size, Boolean unread, Boolean resolved);

  long unreadCount(UserPrincipal principal);

  void markRead(UserPrincipal principal, String id);

  PageResponse<AffectedStudentResponse> students(
      UserPrincipal principal, String id, int page, int size);

  ReconcileResponse reconcile(UserPrincipal principal, int page, int size);
}
