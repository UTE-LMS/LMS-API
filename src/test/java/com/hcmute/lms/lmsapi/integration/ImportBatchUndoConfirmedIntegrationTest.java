package com.hcmute.lms.lmsapi.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.CalculationScope;
import com.hcmute.lms.lmsapi.enums.CalculationStatus;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.enums.SectionStatus;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.testsupport.ScoreImportIntegrationBase;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * US-24/AC-4 (TD-36, ADR 0027): gỡ lô nhập điểm đã CONFIRMED trên MongoDB replica set thật. Dữ liệu
 * là DỮ LIỆU THỬ NGHIỆM: Q1 tối đa 4, Q2 tối đa 6, cùng một CLO ngưỡng 0,5, lớp có 3 sinh viên
 * ENROLLED. Mức đạt CLO của một sinh viên tính tay = (Q1 + Q2) / 10.
 */
@DisplayName("US-24/AC-4: gỡ lô nhập điểm đã xác nhận (ADR 0027)")
class ImportBatchUndoConfirmedIntegrationTest extends ScoreImportIntegrationBase {

  private static final String REASON = "Nhập nhầm tệp của lớp khác";

  @MockitoSpyBean private AuditService auditService;

  // ---------------------------------------------------------------- hàm hỗ trợ

  private String confirmNew(String content) throws Exception {
    String id = uploadAndValidate(content, null);
    mockMvc.perform(postAction(lecturerToken, id, "confirm")).andExpect(status().isOk());
    return id;
  }

  private String validatedOverwrite(String content) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                rawUpload(lecturerToken, section.getId(), assessment.getId(), content)
                    .param("reimportPolicy", "OVERWRITE")
                    .param("reason", "Phúc khảo")
                    .param("columnMapping", defaultMapping()))
            .andExpect(status().isCreated())
            .andReturn();
    String id = read(result, "$.id");
    mockMvc
        .perform(postAction(lecturerToken, id, "validate"))
        .andExpect(jsonPath("$.status").value("VALIDATED"));
    return id;
  }

  private String confirmOverwrite(String bearer, String content) throws Exception {
    String id = validatedOverwrite(content);
    mockMvc.perform(postAction(bearer, id, "confirm")).andExpect(status().isOk());
    return id;
  }

  private MockHttpServletRequestBuilder undo(String bearer, String id, String reason) {
    return postAction(bearer, id, "rollback")
        .contentType(MediaType.APPLICATION_JSON)
        .content(new Document("reason", reason).toJson());
  }

  private void undoOk(String id) throws Exception {
    mockMvc
        .perform(undo(lecturerToken, id, REASON))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("ROLLED_BACK"));
  }

  /** Bị từ chối 422 với đúng quy tắc và không một document nào của lớp thay đổi. */
  private void assertUndoRejected(String id, String rule) throws Exception {
    List<Document> before = stateOfSection();
    mockMvc
        .perform(undo(lecturerToken, id, REASON))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("BUSINESS_RULE_VIOLATION"))
        .andExpect(jsonPath("$.message").value(containsString(rule)));
    assertThat(stateOfSection()).isEqualTo(before);
  }

  private List<Document> bySection(String collection) {
    return mongo()
        .find(
            Query.query(Criteria.where("sectionId").is(new ObjectId(section.getId())))
                .with(Sort.by("_id")),
            Document.class,
            collection);
  }

  private List<Document> stateOfSection() {
    List<Document> all = new ArrayList<>();
    for (String collection :
        List.of("scores", "import_batches", "assessments", "assessment_clo_results")) {
      all.addAll(bySection(collection));
    }
    all.addAll(
        mongo()
            .find(
                Query.query(Criteria.where("scopeRef.sectionIds").is(new ObjectId(section.getId())))
                    .with(Sort.by("_id")),
                Document.class,
                "calculation_runs"));
    return all;
  }

  /** Toàn bộ điểm của lớp, bỏ mảng giá trị cũ khi mảng rỗng (rỗng và không có là như nhau). */
  private List<Document> scoreValues() {
    List<Document> scores = bySection("scores");
    scores.forEach(
        score -> {
          List<Document> versions = score.getList("previousVersions", Document.class);
          if (versions != null && versions.isEmpty()) {
            score.remove("previousVersions");
          }
        });
    return scores;
  }

  private Document assessmentDocument() {
    return mongo()
        .findOne(
            Query.query(Criteria.where("_id").is(new ObjectId(assessment.getId()))),
            Document.class,
            "assessments");
  }

  private void assertAttainment(int passed, int failed, int insufficient, double mean) {
    Document clo =
        assessmentDocument()
            .get("attainmentSummary", Document.class)
            .getList("byClo", Document.class)
            .get(0);
    assertThat(clo.getInteger("passed")).isEqualTo(passed);
    assertThat(clo.getInteger("failed")).isEqualTo(failed);
    assertThat(clo.getInteger("insufficientData")).isEqualTo(insufficient);
    assertThat(clo.getDouble("mean")).isCloseTo(mean, within(1e-9));
  }

  private double rawScoreOf(Student student, int itemIndex) {
    return bySection("scores").stream()
        .filter(d -> d.getObjectId("studentId").toHexString().equals(student.getId()))
        .filter(d -> d.getObjectId("itemId").toHexString().equals(itemId(itemIndex)))
        .map(d -> d.getDouble("rawScore"))
        .findFirst()
        .orElseThrow();
  }

  private List<Document> audits(AuditAction action, String batchId) {
    return mongo()
        .find(
            Query.query(
                Criteria.where("action")
                    .is(action.name())
                    .and("entity._id")
                    .is(new ObjectId(batchId))
                    .and("reason")
                    .is(REASON)),
            Document.class,
            "audit_logs");
  }

  private CalculationRun saveRun(CalculationStatus status, boolean official, Instant finishedAt) {
    return mongo()
        .save(
            CalculationRun.builder()
                .scope(CalculationScope.SECTION)
                .scopeRef(
                    CalculationRun.ScopeRef.builder().sectionIds(List.of(section.getId())).build())
                .lockKey("ITEST:" + new ObjectId().toHexString())
                .official(official)
                .status(status)
                .startedAt(Instant.now().minusSeconds(3600))
                .finishedAt(finishedAt)
                .build());
  }

  private CalculationRun reload(CalculationRun run) {
    return mongo().findById(run.getId(), CalculationRun.class);
  }

  // ---------------------------------------------------------------- khôi phục đúng trạng thái cũ

  @Test
  @DisplayName(
      "US-24/AC-4: gỡ lô đầu tiên -> xóa hết 4 điểm của lô, bỏ mức đạt CLO, bài về LOCKED, lô ROLLED_BACK, audit có lý do")
  void us24_ac4_undoFirstBatchReturnsAssessmentToLocked() throws Exception {
    String id = confirmNew(csv(s1.getStudentCode() + ",3,6", s2.getStudentCode() + ",4,0"));
    assertThat(bySection("scores")).hasSize(4);
    assertThat(assessmentStatus()).isEqualTo("SCORE_ENTERED");

    undoOk(id);

    assertThat(bySection("scores")).isEmpty();
    assertThat(bySection("assessment_clo_results")).isEmpty();
    assertThat(assessmentStatus()).isEqualTo("LOCKED");
    assertThat(assessmentDocument().get("attainmentSummary")).isNull();
    assertThat(batchDocument(id).getString("status")).isEqualTo("ROLLED_BACK");
    // Vẫn giữ dấu vết ai đã xác nhận lô
    assertThat(batchDocument(id).getObjectId("confirmedBy").toHexString())
        .isEqualTo(lecturer.getId());

    List<Document> statusAudits = audits(AuditAction.STATUS_CHANGE, id);
    assertThat(statusAudits).hasSize(1);
    Document audit = statusAudits.get(0);
    assertThat(audit.getObjectId("userId").toHexString()).isEqualTo(lecturer.getId());
    assertThat(audit.get("before", Document.class))
        .containsEntry("status", "CONFIRMED")
        .containsEntry("assessmentStatus", "SCORE_ENTERED");
    assertThat(audit.get("after", Document.class))
        .containsEntry("status", "ROLLED_BACK")
        .containsEntry("assessmentStatus", "LOCKED")
        .containsEntry("removedCount", 4L)
        .containsEntry("restoredCount", 0);
    List<Document> scoreAudits = audits(AuditAction.SCORE_UPDATE, id);
    assertThat(scoreAudits).hasSize(1);
    // Điểm bị xóa vẫn đọc lại được trong nhật ký: 3 + 6 + 4 + 0 = 13
    assertThat(scoreAudits.get(0).get("before", Document.class).getList("changes", Document.class))
        .hasSize(4)
        .extracting(change -> change.getDouble("rawScore"))
        .containsExactlyInAnyOrder(3.0, 6.0, 4.0, 0.0);
    assertThat(scoreAudits.get(0).get("after", Document.class).getList("changes", Document.class))
        .extracting(change -> change.get("rawScore"))
        .containsOnlyNulls();
  }

  @Test
  @DisplayName(
      "US-24/AC-4: gỡ lô thứ hai chỉ thêm sinh viên khác -> điểm lô đầu giữ nguyên, bài vẫn SCORE_ENTERED, mức đạt tính lại trên điểm còn lại")
  void us24_ac4_undoKeepsScoresOfOtherBatches() throws Exception {
    confirmNew(csv(s1.getStudentCode() + ",3,6"));
    List<Document> before = scoreValues();
    String second = confirmNew(csv(s2.getStudentCode() + ",4,0"));
    // s1 = 9/10 = 0,9 (đạt); s2 = 4/10 = 0,4 (không đạt); trung bình 0,65; s3 chưa có điểm
    assertAttainment(1, 1, 1, 0.65);

    undoOk(second);

    assertThat(scoreValues()).isEqualTo(before);
    assertThat(assessmentStatus()).isEqualTo("SCORE_ENTERED");
    // Chỉ còn s1 = 0,9; s2 và s3 thiếu dữ liệu
    assertAttainment(1, 0, 2, 0.9);
  }

  @Test
  @DisplayName(
      "US-24/AC-4: gỡ lô OVERWRITE -> điểm bị ghi đè trở về đúng như cũ (điểm, lô, dòng, người và lúc sửa), điểm lô thêm bị xóa")
  void us24_ac4_undoOverwriteRestoresExactPreviousValues() throws Exception {
    String first = confirmNew(csv(s1.getStudentCode() + ",2,3", s2.getStudentCode() + ",3,4"));
    List<Document> before = scoreValues();
    // Đảo thứ tự dòng, người xác nhận khác, s2 giữ nguyên điểm, thêm s3
    String second =
        confirmOverwrite(
            adminToken,
            csv(
                s3.getStudentCode() + ",4,6",
                s2.getStudentCode() + ",3,4",
                s1.getStudentCode() + ",3.5,5.5"));
    // s1 = 0,9; s2 = 0,7; s3 = 1,0 -> trung bình 2,6/3
    assertAttainment(3, 0, 0, 2.6 / 3);
    assertThat(bySection("scores"))
        .allMatch(d -> d.getObjectId("importBatchId").toHexString().equals(second));

    undoOk(second);

    // So toàn bộ document (kể cả sourceRow, updatedBy, createdAt, updatedAt) với ảnh chụp trước lô
    // 2
    assertThat(scoreValues()).hasSize(4).isEqualTo(before);
    assertThat(rawScoreOf(s1, 0)).isEqualTo(2.0);
    assertThat(rawScoreOf(s1, 1)).isEqualTo(3.0);
    assertThat(bySection("scores"))
        .allMatch(d -> d.getObjectId("importBatchId").toHexString().equals(first));
    // s1 = 0,5 (bằng ngưỡng là đạt); s2 = 0,7; trung bình 0,6; s3 thiếu dữ liệu
    assertAttainment(2, 0, 1, 0.6);
    assertThat(assessmentStatus()).isEqualTo("SCORE_ENTERED");
    assertThat(audits(AuditAction.STATUS_CHANGE, second).get(0).get("after", Document.class))
        .containsEntry("removedCount", 2L)
        .containsEntry("restoredCount", 4);
    // 2 ô của s1 đổi lại + 2 ô của s3 bị xóa; s2 không đổi giá trị
    Document scoreAudit = audits(AuditAction.SCORE_UPDATE, second).get(0);
    assertThat(scoreAudit.get("after", Document.class).getInteger("changedCount")).isEqualTo(4);
    assertThat(scoreAudit.get("after", Document.class).getList("changes", Document.class))
        .extracting(change -> change.getDouble("rawScore"))
        .containsExactlyInAnyOrder(2.0, 3.0, null, null);
  }

  @Test
  @DisplayName(
      "US-24/AC-4: điểm bị ghi đè hai lần -> phải gỡ từ lô mới nhất; gỡ lần lượt C, B, A thì từng bước trở về đúng giá trị trước đó")
  void us24_ac4_laterOverwriteMustBeUndoneFirst() throws Exception {
    String a = confirmNew(csv(s1.getStudentCode() + ",1,1"));
    String b = confirmOverwrite(lecturerToken, csv(s1.getStudentCode() + ",2,2"));
    String c = confirmOverwrite(lecturerToken, csv(s1.getStudentCode() + ",3,3"));

    assertUndoRejected(a, "SCORES_CHANGED_LATER");
    assertUndoRejected(b, "SCORES_CHANGED_LATER");

    undoOk(c);
    assertThat(rawScoreOf(s1, 0)).isEqualTo(2.0);
    undoOk(b);
    assertThat(rawScoreOf(s1, 0)).isEqualTo(1.0);
    undoOk(a);
    assertThat(bySection("scores")).isEmpty();
    assertThat(assessmentStatus()).isEqualTo("LOCKED");
  }

  @Test
  @DisplayName(
      "US-24/AC-4: lô sau chỉ ghi đè một phần điểm -> vẫn từ chối gỡ lô trước, báo 1/4 điểm đã đổi")
  void us24_ac4_partialLaterOverwriteIsRejected() throws Exception {
    String a = confirmNew(csv(s1.getStudentCode() + ",1,1", s2.getStudentCode() + ",2,2"));
    mongo()
        .updateFirst(
            Query.query(Criteria.where("importBatchId").is(new ObjectId(a))),
            new Update().set("importBatchId", new ObjectId()),
            "scores");
    assertUndoRejected(a, "1/4 điểm");
  }

  @Test
  @DisplayName("US-24/AC-4: gỡ xong thì nhập lại được chính tệp đó (không bị chặn trùng checksum)")
  void us24_ac4_sameFileCanBeImportedAgain() throws Exception {
    String content = csv(s1.getStudentCode() + ",3,6");
    undoOk(confirmNew(content));

    String again = confirmNew(content);

    assertThat(bySection("scores"))
        .hasSize(2)
        .allMatch(d -> d.getObjectId("importBatchId").toHexString().equals(again));
    assertThat(assessmentStatus()).isEqualTo("SCORE_ENTERED");
    assertAttainment(1, 0, 2, 0.9);
  }

  // ---------------------------------------------------------------- lô xác nhận trước ADR 0027

  @Test
  @DisplayName(
      "US-24/AC-4: lô OVERWRITE cũ (chưa lưu giá trị trước đó) -> từ chối, không đoán, không xóa điểm")
  void us24_ac4_legacyOverwriteBatchIsRejected() throws Exception {
    confirmNew(csv(s1.getStudentCode() + ",2,3"));
    String legacy = confirmOverwrite(lecturerToken, csv(s1.getStudentCode() + ",4,6"));
    makeLegacy(legacy);

    assertUndoRejected(legacy, "PREVIOUS_SCORES_UNKNOWN");
  }

  @Test
  @DisplayName(
      "US-24/AC-4: lô nhập mới cũ (REJECT_ON_CONFLICT, chưa có số đếm) chỉ có điểm thêm mới -> gỡ được")
  void us24_ac4_legacyInsertOnlyBatchCanBeUndone() throws Exception {
    String legacy = confirmNew(csv(s1.getStudentCode() + ",2,3"));
    makeLegacy(legacy);

    undoOk(legacy);

    assertThat(bySection("scores")).isEmpty();
  }

  /** Đưa dữ liệu về dạng trước ADR 0027: không có số đếm trong stats, không có giá trị cũ. */
  private void makeLegacy(String batchId) {
    mongo()
        .updateFirst(
            Query.query(Criteria.where("_id").is(new ObjectId(batchId))),
            new Update().unset("stats.insertedCount").unset("stats.overwrittenCount"),
            "import_batches");
    mongo()
        .updateMulti(
            Query.query(Criteria.where("importBatchId").is(new ObjectId(batchId))),
            new Update().unset("previousVersions"),
            "scores");
  }

  // ---------------------------------------------------------------- điều kiện từ chối

  @Test
  @DisplayName("US-24/AC-4: điểm đã dùng trong lượt đo lường chính thức -> 422, không đổi gì")
  void us24_ac4_officialRunBlocksUndo() throws Exception {
    String id = confirmNew(csv(s1.getStudentCode() + ",3,6"));
    CalculationRun run = saveRun(CalculationStatus.SUCCESS, true, Instant.now().plusSeconds(1));

    assertUndoRejected(id, "SCORES_USED_IN_OFFICIAL_RUN");

    // Lượt chính thức bị đánh dấu cũ vẫn là lượt đã dùng điểm này
    mongo()
        .updateFirst(
            Query.query(Criteria.where("_id").is(new ObjectId(run.getId()))),
            new Update().set("isStale", true),
            "calculation_runs");
    assertUndoRejected(id, "SCORES_USED_IN_OFFICIAL_RUN");
  }

  @Test
  @DisplayName("US-24/AC-4: lớp đang có lượt đo lường chạy (kể cả không chính thức) -> 422")
  void us24_ac4_runningCalculationBlocksUndo() throws Exception {
    String id = confirmNew(csv(s1.getStudentCode() + ",3,6"));
    saveRun(CalculationStatus.PROCESSING, false, null);

    assertUndoRejected(id, "CALCULATION_RUNNING");
  }

  @Test
  @DisplayName(
      "US-24/AC-4: lượt chính thức xong trước khi lô được lưu, lượt không chính thức và lượt FAILED không chặn; lượt SUCCESS bị đánh dấu cần tính lại")
  void us24_ac4_runsNotUsingTheScoresDoNotBlock() throws Exception {
    CalculationRun olderOfficial =
        saveRun(CalculationStatus.SUCCESS, true, Instant.now().minusSeconds(600));
    String id = confirmNew(csv(s1.getStudentCode() + ",3,6"));
    CalculationRun unofficial =
        saveRun(CalculationStatus.SUCCESS, false, Instant.now().plusSeconds(1));
    CalculationRun failed = saveRun(CalculationStatus.FAILED, true, Instant.now().plusSeconds(1));

    undoOk(id);

    for (CalculationRun run : List.of(olderOfficial, unofficial)) {
      assertThat(reload(run).isStale()).isTrue();
      assertThat(reload(run).getStaleReason()).contains(REASON);
    }
    assertThat(reload(failed).isStale()).isFalse();
  }

  @Test
  @DisplayName("US-24/AC-4: thiếu lý do, lý do trống hoặc dài hơn 500 ký tự -> 400 và không đổi gì")
  void us24_ac4_reasonIsMandatoryForConfirmedBatch() throws Exception {
    String id = confirmNew(csv(s1.getStudentCode() + ",3,6"));
    List<Document> before = stateOfSection();

    for (String badReason : new String[] {null, "   ", "a".repeat(501)}) {
      mockMvc
          .perform(undo(lecturerToken, id, badReason))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
    assertThat(stateOfSection()).isEqualTo(before);
  }

  @Test
  @DisplayName("US-24/AC-4: lớp LOCKED (khóa sổ điểm) -> 422 SECTION_SCORE_LOCKED")
  void us24_ac4_lockedSectionBlocksUndo() throws Exception {
    String id = confirmNew(csv(s1.getStudentCode() + ",3,6"));
    setSectionStatus(SectionStatus.LOCKED);

    assertUndoRejected(id, "SECTION_SCORE_LOCKED");
  }

  @Test
  @DisplayName(
      "US-24/AC-4: chỉ ADMIN và giảng viên của lớp gỡ được (giống xác nhận); GV lớp khác, DEAN, VICE_DEAN 403, chưa đăng nhập 401")
  void us24_ac4_sameAuthorizationAsConfirm() throws Exception {
    String id = confirmNew(csv(s1.getStudentCode() + ",3,6"));
    List<Document> before = stateOfSection();

    for (String bearer :
        List.of(
            otherLecturerToken,
            fixtures.bearerFor(Role.DEAN),
            fixtures.bearerFor(Role.VICE_DEAN))) {
      mockMvc.perform(undo(bearer, id, REASON)).andExpect(status().isForbidden());
    }
    mockMvc.perform(undo(null, id, REASON)).andExpect(status().isUnauthorized());
    assertThat(stateOfSection()).isEqualTo(before);

    mockMvc.perform(undo(adminToken, id, REASON)).andExpect(status().isOk());
    assertThat(bySection("scores")).isEmpty();
  }

  // ---------------------------------------------------------------- nguyên tử và đồng thời

  @Test
  @DisplayName(
      "US-24/AC-4: lỗi ở bước cuối (ghi audit điểm) -> mọi thay đổi bị rollback, lô vẫn CONFIRMED, gỡ lại thành công")
  void us24_ac4_failureAtTheLastStepRollsEverythingBack() throws Exception {
    confirmNew(csv(s1.getStudentCode() + ",2,3"));
    String id =
        confirmOverwrite(
            lecturerToken, csv(s1.getStudentCode() + ",4,6", s2.getStudentCode() + ",1,1"));
    saveRun(CalculationStatus.SUCCESS, false, Instant.now().plusSeconds(1));
    List<Document> before = stateOfSection();
    doThrow(new IllegalStateException("DỮ LIỆU THỬ NGHIỆM: lỗi giả lập"))
        .when(auditService)
        .record(eq(AuditAction.SCORE_UPDATE), any(), any(), any(), eq(REASON), anyString(), any());

    mockMvc.perform(undo(lecturerToken, id, REASON)).andExpect(status().isInternalServerError());

    assertThat(stateOfSection()).isEqualTo(before);
    assertThat(audits(AuditAction.STATUS_CHANGE, id)).as("không có audit mồ côi").isEmpty();

    reset(auditService);
    undoOk(id);
    assertThat(rawScoreOf(s1, 0)).isEqualTo(2.0);
  }

  @Test
  @DisplayName(
      "US-24/AC-4: hai người gỡ cùng một lô đồng thời -> đúng một người thành công, một bản audit")
  void us24_ac4_concurrentUndoOnlyOneWins() throws Exception {
    confirmNew(csv(s1.getStudentCode() + ",2,3"));
    List<Document> before = scoreValues();
    String id = confirmOverwrite(lecturerToken, csv(s1.getStudentCode() + ",4,6"));

    List<Integer> statuses =
        inParallel(undo(lecturerToken, id, REASON), undo(adminToken, id, REASON));

    assertThat(statuses).filteredOn(code -> code == 200).hasSize(1);
    assertThat(statuses)
        .filteredOn(code -> code != 200)
        .allMatch(code -> code == 409 || code == 422);
    assertThat(scoreValues()).isEqualTo(before);
    assertThat(audits(AuditAction.STATUS_CHANGE, id)).hasSize(1);
  }

  @Test
  @DisplayName(
      "US-24/AC-4: gỡ lô B đồng thời với xác nhận lô C ghi đè cùng điểm -> không mất điểm, kết quả như chạy lần lượt")
  void us24_ac4_undoRacingWithOverwriteStaysConsistent() throws Exception {
    confirmNew(csv(s1.getStudentCode() + ",1,1"));
    String b = confirmOverwrite(lecturerToken, csv(s1.getStudentCode() + ",2,2"));
    String c = validatedOverwrite(csv(s1.getStudentCode() + ",3,3"));

    List<Integer> statuses =
        inParallel(undo(lecturerToken, b, REASON), postAction(adminToken, c, "confirm"));

    assertThat(statuses).contains(200).allMatch(code -> List.of(200, 409, 422).contains(code));
    boolean undone = statuses.get(0) == 200;
    boolean confirmed = statuses.get(1) == 200;
    assertThat(bySection("scores")).hasSize(2);
    assertThat(rawScoreOf(s1, 0)).isEqualTo(confirmed ? 3.0 : 1.0);
    if (confirmed) {
      // Giá trị C giữ lại là giá trị thật ngay trước C: 1 nếu B đã được gỡ, 2 nếu chưa
      Document score = bySection("scores").get(0);
      List<Document> versions = score.getList("previousVersions", Document.class);
      assertThat(versions.getLast().getDouble("rawScore")).isEqualTo(undone ? 1.0 : 2.0);
      assertThat(versions).hasSize(undone ? 1 : 2);
    }
    assertThat(batchDocument(b).getString("status"))
        .isEqualTo(undone ? "ROLLED_BACK" : "CONFIRMED");
  }

  private List<Integer> inParallel(MockHttpServletRequestBuilder... requests) throws Exception {
    ExecutorService pool = Executors.newFixedThreadPool(requests.length);
    CountDownLatch start = new CountDownLatch(1);
    try {
      List<Future<Integer>> results = new ArrayList<>();
      for (MockHttpServletRequestBuilder request : requests) {
        Callable<Integer> call =
            () -> {
              start.await();
              return mockMvc.perform(request).andReturn().getResponse().getStatus();
            };
        results.add(pool.submit(call));
      }
      start.countDown();
      List<Integer> statuses = new ArrayList<>();
      for (Future<Integer> result : results) {
        statuses.add(result.get(Duration.ofSeconds(30).toSeconds(), TimeUnit.SECONDS));
      }
      return statuses;
    } finally {
      pool.shutdownNow();
    }
  }
}
