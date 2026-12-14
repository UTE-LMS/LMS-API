package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsMatrixResponse;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsQueryRequest;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.enums.AnalyticsDimension;

/**
 * Chiến lược tổng hợp ma trận phân tích cho từng chiều (Strategy Pattern, OCP) trong {@link
 * AnalyticsServiceImpl}.
 */
public interface AnalyticsDimensionBuilder {

  AnalyticsDimension dimension();

  AnalyticsMatrixResponse build(
      AnalyticsQueryRequest request, CalculationRun run, UserPrincipal principal);
}
