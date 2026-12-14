package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AuditEntity;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.ImportBatch;
import com.hcmute.lms.lmsapi.document.ImportStats;
import com.hcmute.lms.lmsapi.document.Score;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.score.ImportBatchResponse;
import com.hcmute.lms.lmsapi.enums.AssessmentStatus;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.CalculationStatus;
import com.hcmute.lms.lmsapi.enums.ImportBatchStatus;
import com.hcmute.lms.lmsapi.enums.ReimportPolicy;
import com.hcmute.lms.lmsapi.mapper.ImportBatchMapper;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.ImportBatchRepository;
import com.hcmute.lms.lmsapi.repository.ScoreRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

/** Helper xử lý xác nhận lô nhập điểm, ghi đè điểm, ghi audit và đánh dấu stale lượt tính. */
@Slf4j
@Component
@RequiredArgsConstructor
class ImportBatchConfirmProcessor {

  private static final String BATCH_COLLECTION = "import_batches";
  private static final String SCORES_COLLECTION = "scores";
  private static final int MAX_AUDIT_SAMPLE_CHANGES = 200;

  private final ImportBatchRepository batchRepository;
  private final ScoreRepository scoreRepository;
  private final AssessmentRepository assessmentRepository;
  private final ImportBatchMapper batchMapper;
  private final AuditService auditService;
  private final MongoTemplate mongoTemplate;

  ImportBatchResponse confirm(
      ImportBatch batch,
      CourseSection section,
      Assessment assessment,
      ReimportPolicy policy,
      String batchReason,
      ScoreRowValidator.Result result,
      ImportStats stats,
      UserPrincipal actor) {
    Instant now = Instant.now();
    AssessmentStatus assessmentBefore = assessment.getStatus();
    batch.setStatus(ImportBatchStatus.CONFIRMED);
    batch.setConfirmedBy(actor.getId());
    batch.setConfirmedAt(now);
    batch.setStats(stats);
    ImportBatch saved = batchRepository.save(batch);

    List<Score> toInsert = new ArrayList<>();
    List<Score> toUpdate = new ArrayList<>();
    List<Map<String, Object>> beforeChanges = new ArrayList<>();
    List<Map<String, Object>> afterChanges = new ArrayList<>();
    int changedCount = 0;

    if (policy == ReimportPolicy.OVERWRITE) {
      Map<String, Score> existingByKey = new HashMap<>();
      for (Score existing :
          scoreRepository.findBySectionIdAndAssessmentId(
              batch.getSectionId(), batch.getAssessmentId())) {
        existingByKey.put(
            ScoreRowValidator.key(
                existing.getStudentId(), existing.getItemId(), existing.getCloId()),
            existing);
      }
      for (ScoreRowValidator.Draft draft : result.drafts()) {
        String key = ScoreRowValidator.key(draft.studentId(), draft.itemId(), draft.cloId());
        Score existing = existingByKey.get(key);
        if (existing == null) {
          toInsert.add(toScore(draft, saved, assessment, actor, now));
        } else {
          Double oldRaw = existing.getRawScore();
          boolean modified = oldRaw == null || Double.compare(oldRaw, draft.rawScore()) != 0;
          if (modified) {
            changedCount++;
          }
          if (beforeChanges.size() < MAX_AUDIT_SAMPLE_CHANGES) {
            beforeChanges.add(
                scoreChangeEntry(existing.getId(), draft, oldRaw, existing.getUpdatedBy()));
            afterChanges.add(
                scoreChangeEntry(existing.getId(), draft, draft.rawScore(), actor.getId()));
          }
          existing.setRawScore(draft.rawScore());
          existing.setMaxScore(draft.maxScore());
          existing.setImportBatchId(saved.getId());
          existing.setSourceRow(draft.sourceRow());
          existing.setUpdatedBy(actor.getId());
          existing.setUpdatedAt(now);
          toUpdate.add(existing);
        }
      }
    } else {
      for (ScoreRowValidator.Draft draft : result.drafts()) {
        toInsert.add(toScore(draft, saved, assessment, actor, now));
      }
    }

    if (!toInsert.isEmpty()) {
      scoreRepository.insert(toInsert);
    }
    if (!toUpdate.isEmpty()) {
      scoreRepository.saveAll(toUpdate);
    }

    if (assessmentBefore == AssessmentStatus.LOCKED) {
      assessment.setStatus(AssessmentStatus.SCORE_ENTERED);
      assessmentRepository.save(assessment);
    }

    String auditReason = batchReason.isEmpty() ? null : batchReason;
    auditService.record(
        AuditAction.IMPORT_CONFIRM,
        AuditEntity.builder().collection(BATCH_COLLECTION).id(saved.getId()).build(),
        Map.of("status", ImportBatchStatus.VALIDATED.name()),
        confirmedState(saved, assessment, toInsert.size(), toUpdate.size()),
        auditReason,
        actor.getId(),
        null);

    if (policy == ReimportPolicy.OVERWRITE && !toUpdate.isEmpty()) {
      Map<String, Object> beforeAudit = new LinkedHashMap<>();
      beforeAudit.put("batchId", saved.getId());
      beforeAudit.put("overwrittenCount", toUpdate.size());
      beforeAudit.put("changedCount", changedCount);
      beforeAudit.put("changes", beforeChanges);

      Map<String, Object> afterAudit = new LinkedHashMap<>();
      afterAudit.put("batchId", saved.getId());
      afterAudit.put("insertedCount", toInsert.size());
      afterAudit.put("overwrittenCount", toUpdate.size());
      afterAudit.put("changedCount", changedCount);
      afterAudit.put("changes", afterChanges);

      auditService.record(
          AuditAction.SCORE_UPDATE,
          AuditEntity.builder().collection(SCORES_COLLECTION).id(saved.getId()).build(),
          beforeAudit,
          afterAudit,
          auditReason,
          actor.getId(),
          null);
    }

    if (!toInsert.isEmpty() || !toUpdate.isEmpty()) {
      markAffectedCalculationRunsStale(section, policy, saved.getId(), auditReason);
    }

    log.info(
        "Xác nhận lô nhập điểm id=[{}] policy=[{}]: thêm {}, ghi đè {} (thay đổi {}), bài {} -> {} bởi user=[{}]",
        saved.getId(),
        policy,
        toInsert.size(),
        toUpdate.size(),
        changedCount,
        assessmentBefore,
        assessment.getStatus(),
        actor.getUsername());
    return batchMapper.toResponse(saved);
  }

  String cannotConfirmMessage(ImportBatchStatus status) {
    return switch (status) {
      case HAS_ERRORS -> "Lô còn lỗi (HAS_ERRORS), không xác nhận được; sửa tệp rồi tải lô mới";
      case UPLOADED -> "Lô chưa được kiểm tra (UPLOADED); hãy chạy bước kiểm tra trước";
      case CONFIRMED -> "Lô đã được xác nhận, không xác nhận lại";
      case ROLLED_BACK -> "Lô đã bị hủy (ROLLED_BACK), không xác nhận được";
      case VALIDATED -> "Lô hợp lệ";
    };
  }

  private Map<String, Object> scoreChangeEntry(
      String scoreId, ScoreRowValidator.Draft draft, Double rawScore, String updatedBy) {
    Map<String, Object> entry = new LinkedHashMap<>();
    entry.put("scoreId", scoreId);
    entry.put("studentId", draft.studentId());
    entry.put("itemId", draft.itemId());
    entry.put("cloId", draft.cloId());
    entry.put("rawScore", rawScore);
    entry.put("updatedBy", updatedBy);
    return entry;
  }

  private void markAffectedCalculationRunsStale(
      CourseSection section, ReimportPolicy policy, String batchId, String reason) {
    if (section.getId() == null || !ObjectId.isValid(section.getId())) {
      return;
    }
    String staleReason =
        policy == ReimportPolicy.OVERWRITE && reason != null
            ? "Điểm lớp ["
                + section.getCode()
                + "] đã được ghi đè qua import (lô "
                + batchId
                + "): "
                + reason
            : "Lớp [" + section.getCode() + "] có dữ liệu điểm mới được nhập (lô " + batchId + ")";
    Query staleQuery =
        new Query(
            Criteria.where("status")
                .is(CalculationStatus.SUCCESS)
                .and("scopeRef.sectionIds")
                .is(new ObjectId(section.getId())));
    Update staleUpdate = new Update().set("isStale", true).set("staleReason", staleReason);
    mongoTemplate.updateMulti(staleQuery, staleUpdate, CalculationRun.class);
  }

  private Score toScore(
      ScoreRowValidator.Draft draft,
      ImportBatch batch,
      Assessment assessment,
      UserPrincipal actor,
      Instant now) {
    return Score.builder()
        .sectionId(batch.getSectionId())
        .assessmentId(assessment.getId())
        .itemId(draft.itemId())
        .cloId(draft.cloId())
        .studentId(draft.studentId())
        .rawScore(draft.rawScore())
        .maxScore(draft.maxScore())
        .importBatchId(batch.getId())
        .sourceRow(draft.sourceRow())
        .updatedBy(actor.getId())
        .updatedAt(now)
        .build();
  }

  private Map<String, Object> confirmedState(
      ImportBatch batch, Assessment assessment, int insertedCount, int overwrittenCount) {
    Map<String, Object> state = new LinkedHashMap<>();
    state.put("status", batch.getStatus().name());
    state.put("scoreCount", batch.getStats().getScoreCount());
    state.put("insertedCount", insertedCount);
    state.put("overwrittenCount", overwrittenCount);
    state.put("assessmentId", assessment.getId());
    state.put("assessmentStatus", assessment.getStatus().name());
    return state;
  }
}
