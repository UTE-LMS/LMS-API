package com.hcmute.lms.lmsapi.dto.score;

/**
 * Thân yêu cầu hủy/gỡ lô nhập điểm (ADR 0027).
 *
 * @param reason lý do; bắt buộc khi gỡ lô đã xác nhận, tùy chọn khi hủy lô chưa xác nhận
 */
public record ImportBatchRollbackRequest(String reason) {}
