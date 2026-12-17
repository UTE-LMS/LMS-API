package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.dto.common.CsvImportResultResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.util.ImportErrorLimitUtils;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Tiện ích dùng chung cho các helper import CSV/XLSX danh mục theo cơ chế best-effort: đóng gói tệp
 * mẫu UTF-8 BOM, tạo lỗi dòng và tổng hợp kết quả kèm ghi nhận audit log.
 */
final class CsvBestEffortImportSupport {

  private CsvBestEffortImportSupport() {}

  static AssessmentScoreTemplate template(String fileName, String csvWithoutBom) {
    return new AssessmentScoreTemplate(
        fileName, ("\uFEFF" + csvWithoutBom).getBytes(StandardCharsets.UTF_8));
  }

  static CsvImportResultResponse.RowError rowError(int rowNum, String key, String message) {
    return new CsvImportResultResponse.RowError(rowNum, key, message);
  }

  static CsvImportResultResponse buildResult(
      int totalRows, int successCount, List<CsvImportResultResponse.RowError> errors) {
    int totalErrorCount = ImportErrorLimitUtils.totalCount(errors);
    return CsvImportResultResponse.builder()
        .totalRows(totalRows)
        .successCount(successCount)
        .failureCount(totalErrorCount)
        .totalErrorCount(totalErrorCount)
        .errorsTruncated(ImportErrorLimitUtils.isTruncated(errors))
        .errors(ImportErrorLimitUtils.truncate(errors))
        .build();
  }

  static CsvImportResultResponse buildAndAudit(
      AuditService auditService,
      int totalRows,
      int successCount,
      List<CsvImportResultResponse.RowError> errors,
      AuditAction action,
      String collection,
      String entityId,
      String reason) {
    CsvImportResultResponse result = buildResult(totalRows, successCount, errors);
    AuditLogHelper.record(auditService, action, collection, entityId, null, result, reason);
    return result;
  }
}
