package com.hcmute.lms.lmsapi.dto.notification;

/** Sinh viên hiện đang bị ảnh hưởng bởi cảnh báo. */
public record AffectedStudentResponse(String id, String studentCode, String fullName) {}
