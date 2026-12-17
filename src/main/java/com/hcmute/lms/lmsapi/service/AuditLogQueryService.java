package com.hcmute.lms.lmsapi.service;

import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.common.AuditLogResponse;
import com.hcmute.lms.lmsapi.dto.common.AuditScoreDiffResponse;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import java.time.Instant;

/**
 * Dịch vụ đọc/lọc nhật ký thao tác (F01 / US-04). Tách khỏi {@link AuditService} (chỉ ghi) để mỗi
 * interface một trách nhiệm.
 */
public interface AuditLogQueryService {

  default PageResponse<AuditLogResponse> searchAuditLogs(
      String userId,
      String entityCollection,
      String entityId,
      AuditAction action,
      Instant from,
      Instant to,
      int page,
      int size) {
    return searchAuditLogs(
        userId, null, entityCollection, entityId, action, from, to, page, size, null);
  }

  PageResponse<AuditLogResponse> searchAuditLogs(
      String userId,
      String facultyId,
      String entityCollection,
      String entityId,
      AuditAction action,
      Instant from,
      Instant to,
      int page,
      int size,
      UserPrincipal principal);

  /**
   * Lấy danh sách chi tiết từng ô điểm thay đổi của một bản ghi nhật ký ghi đè điểm ({@code
   * SCORE_UPDATE}) có phân trang và lọc tùy chọn.
   */
  PageResponse<AuditScoreDiffResponse> getScoreDiffs(
      String auditLogId,
      String search,
      String cloCode,
      String itemCode,
      int page,
      int size,
      UserPrincipal principal);
}
