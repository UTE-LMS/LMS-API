package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.ImportBatch;
import com.hcmute.lms.lmsapi.document.Score;
import com.hcmute.lms.lmsapi.dto.score.ImportBatchAttainmentPreviewResponse;
import com.hcmute.lms.lmsapi.mapper.AssessmentMapper;
import com.hcmute.lms.lmsapi.repository.ScoreRepository;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Tính mức đạt CLO dự kiến của một lô chưa xác nhận (ADR 0028): ghép điểm đang lưu với điểm trong
 * lô ở bộ nhớ, rồi gọi đúng phép tính mà bước xác nhận dùng. Không ghi vào CSDL.
 */
@Component
@RequiredArgsConstructor
class ImportBatchAttainmentPreviewer {

  private final ScoreRepository scoreRepository;
  private final AssessmentAttainmentProcessor attainmentProcessor;
  private final AssessmentItemValidator assessmentItemValidator;
  private final AssessmentMapper assessmentMapper;

  ImportBatchAttainmentPreviewResponse preview(
      ImportBatch batch,
      CourseSection section,
      Assessment assessment,
      List<ScoreRowValidator.Draft> drafts) {
    Map<String, Score> scoresByKey = new LinkedHashMap<>();
    for (Score existing :
        scoreRepository.findBySectionIdAndAssessmentId(section.getId(), assessment.getId())) {
      scoresByKey.put(
          ScoreRowValidator.key(existing.getStudentId(), existing.getItemId(), existing.getCloId()),
          existing);
    }

    int overwritten = 0;
    int changed = 0;
    for (ScoreRowValidator.Draft draft : drafts) {
      Score previous =
          scoresByKey.put(
              ScoreRowValidator.key(draft.studentId(), draft.itemId(), draft.cloId()),
              Score.builder()
                  .studentId(draft.studentId())
                  .itemId(draft.itemId())
                  .cloId(draft.cloId())
                  .rawScore(draft.rawScore())
                  .maxScore(draft.maxScore())
                  .build());
      if (previous != null) {
        overwritten++;
        if (previous.getRawScore() == null
            || Double.compare(previous.getRawScore(), draft.rawScore()) != 0) {
          changed++;
        }
      }
    }

    CourseCloCalculationEngine.AssessmentAttainmentComputeResult expected =
        attainmentProcessor.compute(
            section, assessment, List.copyOf(scoresByKey.values()), Instant.now());
    Map<String, String> cloCodes = assessmentItemValidator.resolveCloCodeMap(assessment.getItems());
    return ImportBatchAttainmentPreviewResponse.builder()
        .batchId(batch.getId())
        .assessmentId(assessment.getId())
        .reimportPolicy(batch.getReimportPolicy())
        .newScoreCount(drafts.size() - overwritten)
        .overwrittenScoreCount(overwritten)
        .changedScoreCount(changed)
        .current(
            assessmentMapper.toAttainmentSummaryResponse(
                assessment.getAttainmentSummary(), cloCodes))
        .expected(assessmentMapper.toAttainmentSummaryResponse(expected.summary(), cloCodes))
        .build();
  }
}
