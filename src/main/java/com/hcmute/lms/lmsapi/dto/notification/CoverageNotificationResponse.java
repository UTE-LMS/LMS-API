package com.hcmute.lms.lmsapi.dto.notification;

import java.time.Instant;

/** Thông tin cảnh báo trả về cho người nhận. */
public record CoverageNotificationResponse(
    String id,
    String type,
    String title,
    String message,
    String facultyId,
    String sectionId,
    String syllabusId,
    String programVersionId,
    int affectedStudentCount,
    Instant readAt,
    Instant resolvedAt,
    Instant createdAt) {}
