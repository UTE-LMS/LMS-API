package com.hcmute.lms.lmsapi.dto.notification;

/** Tiến độ quét các lớp để tạo cảnh báo từ dữ liệu cũ. */
public record ReconcileResponse(
    int page, int processed, long totalElements, int totalPages, boolean last) {}
