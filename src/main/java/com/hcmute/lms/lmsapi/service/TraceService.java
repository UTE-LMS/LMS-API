package com.hcmute.lms.lmsapi.service;

import com.hcmute.lms.lmsapi.dto.calculation.AssessmentCloResultTraceResponse;
import com.hcmute.lms.lmsapi.dto.calculation.ScoreTraceResponse;
import com.hcmute.lms.lmsapi.dto.calculation.StudentResultTraceResponse;

/** Service truy vết ngược từ kết quả đo lường về điểm và dòng tệp CSV gốc (US-34). */
public interface TraceService {

  StudentResultTraceResponse traceStudentResult(String studentResultId);

  AssessmentCloResultTraceResponse traceAssessmentCloResult(String assessmentCloResultId);

  ScoreTraceResponse traceScore(String scoreId);
}
