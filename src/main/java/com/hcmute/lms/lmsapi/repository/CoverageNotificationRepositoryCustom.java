package com.hcmute.lms.lmsapi.repository;

import com.hcmute.lms.lmsapi.document.CoverageNotification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface CoverageNotificationRepositoryCustom {
  Page<CoverageNotification> search(
      String recipientId, String facultyId, Boolean unread, Boolean resolved, Pageable pageable);
}
