package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.ImportBatch;
import com.hcmute.lms.lmsapi.document.ImportStats;
import com.hcmute.lms.lmsapi.document.Score;
import com.hcmute.lms.lmsapi.document.ScoreVersion;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.score.ImportBatchResponse;
import com.hcmute.lms.lmsapi.enums.AssessmentStatus;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.CalculationStatus;
import com.hcmute.lms.lmsapi.enums.ImportBatchStatus;
import com.hcmute.lms.lmsapi.enums.ReimportPolicy;
import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ErrorCode;
import com.hcmute.lms.lmsapi.mapper.ImportBatchMapper;
import com.hcmute.lms.lmsapi.repository.ImportBatchRepository;
import com.hcmute.lms.lmsapi.repository.ScoreRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.BulkOperations;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

/**
 * Gỡ một lô nhập điểm đã CONFIRMED (US-24/AC-4, ADR 0027): điểm do lô thêm bị xóa, điểm do lô ghi
 * đè trở về giá trị ngay trước đó. Chạy trong transaction của {@code ImportBatchServiceImpl}; không
 * khôi phục được chính xác thì từ chối chứ không đoán.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class ImportBatchRollbackProcessor {

  private final ImportBatchRepository batchRepository;
  private final ScoreRepository scoreRepository;
  private final ImportBatchMapper batchMapper;
  private final AuditService auditService;
  private final AssessmentAttainmentProcessor attainmentProcessor;
  private final ImportBatchConfirmProcessor confirmProcessor;
  private final MongoTemplate mongoTemplate;

  ImportBatchResponse rollback(
      ImportBatch batch,
      CourseSection section,
      Assessment assessment,
      String reason,
      UserPrincipal actor) {
    requireNoDependentCalculationRun(batch);
    List<Score> batchScores = scoreRepository.findByImportBatchId(batch.getId());
    List<Score> overwritten =
        batchScores.stream().filter(score -> score.lastPreviousVersion() != null).toList();
    requireExactlyRestorable(batch, batchScores.size(), overwritten.size());
    AssessmentStatus assessmentBefore = assessment.getStatus();

    batch.setStatus(ImportBatchStatus.ROLLED_BACK);
    ImportBatch saved = batchRepository.save(batch);

    restorePreviousVersions(batch.getId(), overwritten);
    // Điểm được khôi phục đã trỏ về lô cũ, nên phần còn mang mã lô này là điểm do lô thêm mới.
    long removed = scoreRepository.deleteByImportBatchId(batch.getId());
    requireAffected(batchScores.size() - overwritten.size(), removed);

    if (scoreRepository.existsByAssessmentId(assessment.getId())) {
      attainmentProcessor.recalculateAndSave(section, assessment, Instant.now());
    } else {
      assessment.setStatus(AssessmentStatus.LOCKED);
      attainmentProcessor.clearAndSave(assessment);
    }
    confirmProcessor.markCalculationRunsStale(
        section,
        "Đã gỡ lần nhập điểm (lô "
            + batch.getId()
            + ") của lớp ["
            + section.getCode()
            + "]: "
            + reason);

    AuditLogHelper.record(
        auditService,
        AuditAction.STATUS_CHANGE,
        "import_batches",
        saved.getId(),
        Map.of(
            "status", ImportBatchStatus.CONFIRMED.name(),
            "assessmentStatus", assessmentBefore.name()),
        Map.of(
            "status", ImportBatchStatus.ROLLED_BACK.name(),
            "assessmentId", assessment.getId(),
            "assessmentStatus", assessment.getStatus().name(),
            "removedCount", removed,
            "restoredCount", overwritten.size()),
        reason);
    recordScoreChanges(saved, section, assessment, reason, actor, batchScores);

    log.info(
        "Gỡ lô nhập điểm đã xác nhận id=[{}]: xóa {}, khôi phục {}, bài {} -> {} bởi user=[{}]",
        saved.getId(),
        removed,
        overwritten.size(),
        assessmentBefore,
        assessment.getStatus(),
        actor.getUsername());
    return batchMapper.toResponse(saved);
  }

  /**
   * Lượt tính chính thức đã xong trước lúc lô được xác nhận thì không dùng điểm của lô nên không
   * chặn. Lượt đang chạy luôn chặn vì có thể đang đọc điểm của lô.
   */
  private void requireNoDependentCalculationRun(ImportBatch batch) {
    ObjectId sectionId = new ObjectId(batch.getSectionId());
    Query running =
        Query.query(
            Criteria.where("scopeRef.sectionIds")
                .is(sectionId)
                .and("status")
                .in(CalculationStaleRunRecovery.RUNNING_STATUSES));
    if (mongoTemplate.exists(running, CalculationRun.class)) {
      throw new BusinessRuleViolationException(
          "CALCULATION_RUNNING", "Lớp đang có lượt đo lường chạy; hãy chờ chạy xong rồi thử lại");
    }
    Query official =
        Query.query(
            Criteria.where("scopeRef.sectionIds")
                .is(sectionId)
                .and("status")
                .is(CalculationStatus.SUCCESS)
                .and("isOfficial")
                .is(true)
                .orOperator(
                    Criteria.where("finishedAt").is(null),
                    Criteria.where("finishedAt").gte(batch.getConfirmedAt())));
    if (mongoTemplate.exists(official, CalculationRun.class)) {
      throw new BusinessRuleViolationException(
          "SCORES_USED_IN_OFFICIAL_RUN",
          "Điểm của lần nhập này đã dùng trong lượt đo lường chính thức nên không gỡ được;"
              + " muốn sửa điểm hãy nhập lại với chính sách ghi đè");
    }
  }

  private void requireExactlyRestorable(ImportBatch batch, int currentCount, int versionCount) {
    ImportStats stats = batch.getStats();
    if (batch.getReimportPolicy() == ReimportPolicy.OVERWRITE
        && (stats == null || stats.getOverwrittenCount() == null)) {
      throw new BusinessRuleViolationException(
          "PREVIOUS_SCORES_UNKNOWN",
          "Lần nhập ghi đè này được lưu trước khi hệ thống giữ lại điểm cũ nên không thể trả điểm"
              + " về đúng giá trị trước đó");
    }
    if (stats == null) {
      throw new BusinessRuleViolationException(
          "SCORE_COUNT_UNKNOWN", "Lần nhập này không có thống kê số điểm nên không gỡ được");
    }
    if (currentCount < stats.getScoreCount()) {
      throw new BusinessRuleViolationException(
          "SCORES_CHANGED_LATER",
          (stats.getScoreCount() - currentCount)
              + "/"
              + stats.getScoreCount()
              + " điểm của lần nhập này đã bị lần nhập sau ghi đè; hãy gỡ lần nhập sau trước");
    }
    int expectedVersions = Objects.requireNonNullElse(stats.getOverwrittenCount(), 0);
    if (currentCount != stats.getScoreCount() || versionCount != expectedVersions) {
      throw new BusinessRuleViolationException(
          "SCORES_INCONSISTENT",
          "Số điểm hiện có không khớp thống kê của lần nhập nên không gỡ được");
    }
  }

  /** Dùng lệnh cập nhật thay cho save để updatedAt cũ không bị auditing ghi thành hiện tại. */
  private void restorePreviousVersions(String batchId, List<Score> overwritten) {
    if (overwritten.isEmpty()) {
      return;
    }
    BulkOperations bulk = mongoTemplate.bulkOps(BulkOperations.BulkMode.ORDERED, Score.class);
    for (Score score : overwritten) {
      ScoreVersion previous = score.lastPreviousVersion();
      bulk.updateOne(
          Query.query(Criteria.where("id").is(score.getId()).and("importBatchId").is(batchId)),
          new Update()
              .set("rawScore", previous.getRawScore())
              .set("maxScore", previous.getMaxScore())
              .set("importBatchId", previous.getImportBatchId())
              .set("sourceRow", previous.getSourceRow())
              .set("updatedBy", previous.getUpdatedBy())
              .set("updatedAt", previous.getUpdatedAt())
              .pop("previousVersions", Update.Position.LAST));
    }
    requireAffected(overwritten.size(), bulk.execute().getModifiedCount());
  }

  private static void requireAffected(long expected, long actual) {
    if (expected != actual) {
      throw new AppException(
          ErrorCode.CONFLICT, "Điểm vừa bị thay đổi đồng thời, hãy tải lại và thử lại");
    }
  }

  private void recordScoreChanges(
      ImportBatch batch,
      CourseSection section,
      Assessment assessment,
      String reason,
      UserPrincipal actor,
      List<Score> batchScores) {
    List<ImportBatchConfirmProcessor.ScoreChange> changes = new ArrayList<>();
    for (Score score : batchScores) {
      ScoreVersion previous = score.lastPreviousVersion();
      Double restoredScore = previous == null ? null : previous.getRawScore();
      if (!Objects.equals(score.getRawScore(), restoredScore)) {
        changes.add(
            new ImportBatchConfirmProcessor.ScoreChange(
                score,
                score.getRawScore(),
                score.getUpdatedBy(),
                restoredScore,
                previous == null ? actor.getId() : previous.getUpdatedBy()));
      }
    }
    Map<String, Object> counts = Map.of("changedCount", changes.size());
    confirmProcessor.recordScoreUpdateAudit(
        batch, section, assessment, actor, reason, counts, counts, changes);
  }
}
