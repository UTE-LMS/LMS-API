package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.AuditEntity;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.ImportBatch;
import com.hcmute.lms.lmsapi.document.ImportStats;
import com.hcmute.lms.lmsapi.document.Score;
import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.document.User;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.score.ImportBatchResponse;
import com.hcmute.lms.lmsapi.enums.AssessmentStatus;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.CalculationStatus;
import com.hcmute.lms.lmsapi.enums.ImportBatchStatus;
import com.hcmute.lms.lmsapi.enums.ReimportPolicy;
import com.hcmute.lms.lmsapi.mapper.ImportBatchMapper;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.ImportBatchRepository;
import com.hcmute.lms.lmsapi.repository.ScoreRepository;
import com.hcmute.lms.lmsapi.repository.StudentRepository;
import com.hcmute.lms.lmsapi.repository.UserRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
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
  private final StudentRepository studentRepository;
  private final CloRepository cloRepository;
  private final UserRepository userRepository;
  private final ImportBatchMapper batchMapper;
  private final AuditService auditService;
  private final AssessmentAttainmentProcessor attainmentProcessor;
  private final MongoTemplate mongoTemplate;

  /** Một điểm đổi giá trị, để ghi vào audit; {@code newRawScore} null khi điểm bị gỡ. */
  record ScoreChange(
      Score score,
      Double oldRawScore,
      String oldUpdatedBy,
      Double newRawScore,
      String newUpdatedBy) {}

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
    List<Score> toInsert = new ArrayList<>();
    List<Score> toUpdate = new ArrayList<>();
    List<ScoreChange> pendingChanges = new ArrayList<>();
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
          toInsert.add(toScore(draft, batch, assessment, actor, now));
        } else {
          Double oldRaw = existing.getRawScore();
          boolean modified = oldRaw == null || Double.compare(oldRaw, draft.rawScore()) != 0;
          if (modified) {
            changedCount++;
            pendingChanges.add(
                new ScoreChange(
                    existing, oldRaw, existing.getUpdatedBy(), draft.rawScore(), actor.getId()));
          }
          existing.keepCurrentVersion();
          existing.setRawScore(draft.rawScore());
          existing.setMaxScore(draft.maxScore());
          existing.setImportBatchId(batch.getId());
          existing.setSourceRow(draft.sourceRow());
          existing.setUpdatedBy(actor.getId());
          existing.setUpdatedAt(now);
          toUpdate.add(existing);
        }
      }
    } else {
      for (ScoreRowValidator.Draft draft : result.drafts()) {
        toInsert.add(toScore(draft, batch, assessment, actor, now));
      }
    }

    stats.setInsertedCount(toInsert.size());
    stats.setOverwrittenCount(toUpdate.size());
    batch.setStatus(ImportBatchStatus.CONFIRMED);
    batch.setConfirmedBy(actor.getId());
    batch.setConfirmedAt(now);
    batch.setStats(stats);
    ImportBatch saved = batchRepository.save(batch);

    if (!toInsert.isEmpty()) {
      scoreRepository.insert(toInsert);
    }
    if (!toUpdate.isEmpty()) {
      scoreRepository.saveAll(toUpdate);
    }

    if (assessmentBefore == AssessmentStatus.LOCKED) {
      assessment.setStatus(AssessmentStatus.SCORE_ENTERED);
    }

    // Tự động tính lại mức đạt CLO của bài kiểm tra và lưu vào assessment_clo_results +
    // assessments.attainmentSummary (cũng đồng thời lưu status SCORE_ENTERED nếu mới chuyển).
    if (!toInsert.isEmpty() || !toUpdate.isEmpty()) {
      attainmentProcessor.recalculateAndSave(section, assessment, now);
    } else if (assessmentBefore == AssessmentStatus.LOCKED) {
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
      recordScoreUpdateAudit(
          saved,
          section,
          assessment,
          actor,
          auditReason,
          Map.of("overwrittenCount", toUpdate.size(), "changedCount", changedCount),
          Map.of(
              "insertedCount",
              toInsert.size(),
              "overwrittenCount",
              toUpdate.size(),
              "changedCount",
              changedCount),
          pendingChanges);
    }

    if (!toInsert.isEmpty() || !toUpdate.isEmpty()) {
      markCalculationRunsStale(section, staleReason(section, policy, saved.getId(), auditReason));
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

  /** Ghi audit SCORE_UPDATE; {@code changes} chỉ lưu tối đa {@value #MAX_AUDIT_SAMPLE_CHANGES}. */
  void recordScoreUpdateAudit(
      ImportBatch saved,
      CourseSection section,
      Assessment assessment,
      UserPrincipal actor,
      String auditReason,
      Map<String, Object> beforeCounts,
      Map<String, Object> afterCounts,
      List<ScoreChange> changes) {
    List<ScoreChange> sample =
        changes.subList(0, Math.min(changes.size(), MAX_AUDIT_SAMPLE_CHANGES));
    List<Map<String, Object>> beforeChanges = new ArrayList<>(sample.size());
    List<Map<String, Object>> afterChanges = new ArrayList<>(sample.size());

    if (!sample.isEmpty()) {
      Set<String> studentIds = new LinkedHashSet<>();
      Set<String> cloIds = new LinkedHashSet<>();
      Set<String> userIds = new LinkedHashSet<>();
      for (ScoreChange change : sample) {
        addIfPresent(studentIds, change.score().getStudentId());
        addIfPresent(cloIds, change.score().getCloId());
        addIfPresent(userIds, change.oldUpdatedBy());
        addIfPresent(userIds, change.newUpdatedBy());
      }

      Map<String, Student> studentsById =
          studentIds.isEmpty()
              ? Collections.emptyMap()
              : studentRepository.findAllById(studentIds).stream()
                  .collect(Collectors.toMap(Student::getId, Function.identity(), (a, b) -> a));
      Map<String, Clo> closById =
          cloIds.isEmpty()
              ? Collections.emptyMap()
              : cloRepository.findAllById(cloIds).stream()
                  .collect(Collectors.toMap(Clo::getId, Function.identity(), (a, b) -> a));
      Map<String, User> usersById =
          userIds.isEmpty()
              ? Collections.emptyMap()
              : userRepository.findAllById(userIds).stream()
                  .collect(Collectors.toMap(User::getId, Function.identity(), (a, b) -> a));
      Map<String, String> itemCodesById = new HashMap<>();
      if (assessment.getItems() != null) {
        for (AssessmentItem item : assessment.getItems()) {
          if (item.getId() != null && item.getCode() != null) {
            itemCodesById.put(item.getId(), item.getCode());
          }
        }
      }

      for (ScoreChange change : sample) {
        Score score = change.score();
        Student student = studentsById.get(score.getStudentId());
        Clo clo = closById.get(score.getCloId());
        String itemCode = itemCodesById.get(score.getItemId());
        beforeChanges.add(
            scoreChangeEntry(
                score,
                student,
                itemCode,
                clo,
                change.oldRawScore(),
                change.oldUpdatedBy(),
                resolveDisplayName(usersById.get(change.oldUpdatedBy()))));
        afterChanges.add(
            scoreChangeEntry(
                score,
                student,
                itemCode,
                clo,
                change.newRawScore(),
                change.newUpdatedBy(),
                resolveDisplayName(usersById.get(change.newUpdatedBy()))));
      }
    }

    Map<String, Object> beforeAudit = new LinkedHashMap<>();
    putAuditContext(beforeAudit, saved, section, assessment);
    beforeAudit.putAll(beforeCounts);
    beforeAudit.put("changes", beforeChanges);

    Map<String, Object> afterAudit = new LinkedHashMap<>();
    putAuditContext(afterAudit, saved, section, assessment);
    afterAudit.putAll(afterCounts);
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

  private static void addIfPresent(Set<String> ids, String id) {
    if (id != null && !id.isBlank()) {
      ids.add(id);
    }
  }

  private static void putAuditContext(
      Map<String, Object> target, ImportBatch saved, CourseSection section, Assessment assessment) {
    target.put("sectionCode", section.getCode());
    target.put("assessmentCode", assessment.getCode());
    target.put("assessmentName", assessment.getName());
    target.put("fileName", saved.getFileName());
    target.put("batchId", saved.getId());
  }

  private static String resolveDisplayName(User user) {
    if (user == null) {
      return null;
    }
    return user.getFullName() != null && !user.getFullName().isBlank()
        ? user.getFullName()
        : user.getUsername();
  }

  private Map<String, Object> scoreChangeEntry(
      Score score,
      Student student,
      String itemCode,
      Clo clo,
      Double rawScore,
      String updatedBy,
      String updatedByName) {
    Map<String, Object> entry = new LinkedHashMap<>();
    entry.put("studentCode", student != null ? student.getStudentCode() : null);
    entry.put("studentName", student != null ? student.getFullName() : null);
    entry.put("itemCode", itemCode);
    entry.put("cloCode", clo != null ? clo.getCode() : null);
    entry.put("rawScore", rawScore);
    entry.put("maxScore", score.getMaxScore());
    entry.put("updatedByName", updatedByName);
    entry.put("scoreId", score.getId());
    entry.put("studentId", score.getStudentId());
    entry.put("itemId", score.getItemId());
    entry.put("cloId", score.getCloId());
    entry.put("updatedBy", updatedBy);
    return entry;
  }

  private static String staleReason(
      CourseSection section, ReimportPolicy policy, String batchId, String reason) {
    return policy == ReimportPolicy.OVERWRITE && reason != null
        ? "Điểm lớp ["
            + section.getCode()
            + "] đã được ghi đè qua import (lô "
            + batchId
            + "): "
            + reason
        : "Lớp [" + section.getCode() + "] có dữ liệu điểm mới được nhập (lô " + batchId + ")";
  }

  void markCalculationRunsStale(CourseSection section, String staleReason) {
    if (section.getId() == null || !ObjectId.isValid(section.getId())) {
      return;
    }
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
