package com.hcmute.lms.lmsapi.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hcmute.lms.lmsapi.document.AuditLog;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.Program;
import com.hcmute.lms.lmsapi.document.ProgramVersion;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.enums.AssessmentStatus;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.CalculationScope;
import com.hcmute.lms.lmsapi.enums.CalculationStatus;
import com.hcmute.lms.lmsapi.enums.ProgramVersionStatus;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.enums.SectionStatus;
import com.hcmute.lms.lmsapi.enums.SyllabusStatus;
import com.hcmute.lms.lmsapi.enums.TermStatus;
import com.hcmute.lms.lmsapi.testsupport.ScoreImportIntegrationBase;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Integration tests cho luồng sửa điểm chỉ thông qua re-import CSV (`reimportPolicy = OVERWRITE`)
 * bắt buộc nêu lý do, kiểm tra khóa trạng thái, khung thời gian học kỳ, audit log `SCORE_UPDATE` và
 * đánh dấu `calculation_runs` là `isStale = true`.
 */
@DisplayName("F05b: Sửa điểm qua import OVERWRITE (reason bắt buộc, khóa trạng thái & thời gian)")
class ImportBatchOverwriteIntegrationTest extends ScoreImportIntegrationBase {

  private String initialBatchId;

  @BeforeEach
  void seedInitialConfirmedScores() throws Exception {
    String seedCsv = csv(s1.getStudentCode() + ",2,3", s2.getStudentCode() + ",3,4");
    initialBatchId = uploadAndValidate(seedCsv, "BLANK");
    mockMvc
        .perform(postAction(lecturerToken, initialBatchId, "confirm"))
        .andExpect(status().isOk());
    assessment =
        mongo().findById(assessment.getId(), com.hcmute.lms.lmsapi.document.Assessment.class);
  }

  private String uploadOverwrite(String bearer, String content, String reason) throws Exception {
    var builder =
        rawUpload(bearer, section.getId(), assessment.getId(), content)
            .param("reimportPolicy", "OVERWRITE")
            .param("columnMapping", defaultMapping());
    if (reason != null) {
      builder.param("reason", reason);
    }
    MvcResult res = mockMvc.perform(builder).andReturn();
    assertThat(res.getResponse().getStatus())
        .as(res.getResponse().getContentAsString())
        .isEqualTo(201);
    return read(res, "$.id");
  }

  private String overwriteValidateAndConfirm(String content, String reason) throws Exception {
    String batchId = uploadOverwrite(lecturerToken, content, reason);
    mockMvc
        .perform(postAction(lecturerToken, batchId, "validate"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("VALIDATED"));
    mockMvc
        .perform(postAction(lecturerToken, batchId, "confirm"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CONFIRMED"))
        .andExpect(jsonPath("$.reason").value(reason.trim()));
    return batchId;
  }

  @Test
  @DisplayName(
      "Happy path OVERWRITE: ghi đè điểm cũ + thêm sinh viên mới, ghi audit SCORE_UPDATE có reason & đánh dấu calculation_run isStale")
  void overwrite_happyPath_updatesScoresLogsAuditAndMarksRunStale() throws Exception {
    CalculationRun calcRun =
        mongo()
            .save(
                CalculationRun.builder()
                    .scope(CalculationScope.SECTION)
                    .scopeRef(
                        CalculationRun.ScopeRef.builder()
                            .sectionIds(List.of(section.getId()))
                            .termId(term.getId())
                            .build())
                    .lockKey("SECTION:NONE:" + section.getId() + ":overwrite")
                    .syllabusIds(List.of(section.getSyllabusId()))
                    .official(false)
                    .stale(false)
                    .status(CalculationStatus.SUCCESS)
                    .triggeredBy(lecturer.getId())
                    .startedAt(Instant.now().minus(1, ChronoUnit.HOURS))
                    .finishedAt(Instant.now().minus(50, ChronoUnit.MINUTES))
                    .build());

    String reason = "Phúc khảo bài thi giữa kỳ";
    String newCsv =
        csv(
            s1.getStudentCode() + ",3.5,5.5",
            s2.getStudentCode() + ",3,4",
            s3.getStudentCode() + ",4,6");

    String overwriteBatchId = overwriteValidateAndConfirm(newCsv, reason);
    assertThat(overwriteBatchId).isNotEqualTo(initialBatchId);

    // 3 sinh viên x 2 câu = 6 bản ghi (không bị nhân bản)
    List<Document> scores = scoresOfSection();
    assertThat(scores).hasSize(6);

    List<Double> s1Scores =
        scores.stream()
            .filter(d -> s1.getId().equals(d.getObjectId("studentId").toHexString()))
            .map(d -> d.getDouble("rawScore"))
            .toList();
    assertThat(s1Scores).containsExactlyInAnyOrder(3.5, 5.5);

    for (Document d : scores) {
      assertThat(d.getObjectId("importBatchId").toHexString()).isEqualTo(overwriteBatchId);
      assertThat(d.getObjectId("updatedBy").toHexString()).isEqualTo(lecturer.getId());
    }

    List<AuditLog> confirmAudits =
        mongo()
            .find(
                Query.query(
                    Criteria.where("action")
                        .is(AuditAction.IMPORT_CONFIRM.name())
                        .and("entity.id")
                        .is(new ObjectId(overwriteBatchId))),
                AuditLog.class);
    assertThat(confirmAudits).hasSize(1);
    assertThat(confirmAudits.get(0).getReason()).isEqualTo(reason);

    List<AuditLog> scoreAudits =
        mongo()
            .find(
                Query.query(
                    Criteria.where("action")
                        .is(AuditAction.SCORE_UPDATE.name())
                        .and("entity.id")
                        .is(new ObjectId(overwriteBatchId))),
                AuditLog.class);
    assertThat(scoreAudits).hasSize(1);
    assertThat(scoreAudits.get(0).getReason()).isEqualTo(reason);
    assertThat(scoreAudits.get(0).getBefore()).isInstanceOf(java.util.Map.class);
    assertThat(scoreAudits.get(0).getAfter()).isInstanceOf(java.util.Map.class);
    @SuppressWarnings("unchecked")
    java.util.Map<String, Object> beforeMap =
        (java.util.Map<String, Object>) scoreAudits.get(0).getBefore();
    assertThat(beforeMap)
        .containsEntry("sectionCode", section.getCode())
        .containsEntry("assessmentCode", assessment.getCode());

    // ADR 0024: OVERWRITE cũng tự động tính lại assessment_clo_results (không nhân bản)
    List<Document> acrDocs =
        mongo()
            .find(
                Query.query(
                    Criteria.where("sectionId")
                        .is(new ObjectId(section.getId()))
                        .and("assessmentId")
                        .is(new ObjectId(assessment.getId()))),
                Document.class,
                "assessment_clo_results");
    assertThat(acrDocs).isNotEmpty();
    assertThat(acrDocs.stream().map(d -> d.getObjectId("studentId").toHexString()).distinct())
        .contains(s1.getId(), s2.getId(), s3.getId());
    @SuppressWarnings("unchecked")
    List<java.util.Map<String, Object>> beforeChanges =
        (List<java.util.Map<String, Object>>) beforeMap.get("changes");
    assertThat(beforeChanges).isNotEmpty();
    assertThat(beforeChanges.get(0)).containsKey("studentCode").containsKey("itemCode");

    CalculationRun updatedRun = mongo().findById(calcRun.getId(), CalculationRun.class);
    assertThat(updatedRun).isNotNull();
    assertThat(updatedRun.isStale()).isTrue();
    assertThat(updatedRun.getStaleReason()).contains(reason);
  }

  @Test
  @DisplayName(
      "Lớp CLOSED (đóng băng ghi danh) vẫn cho phép import OVERWRITE khi học kỳ đang mở -> 200")
  void overwrite_sectionClosed_isAllowed() throws Exception {
    section.setStatus(SectionStatus.CLOSED);
    mongo().save(section);

    overwriteValidateAndConfirm(
        csv(s1.getStudentCode() + ",4,6"), "Cập nhật điểm cho lớp đã đóng ghi danh");

    List<Double> s1Scores =
        scoresOfSection().stream()
            .filter(d -> s1.getId().equals(d.getObjectId("studentId").toHexString()))
            .map(d -> d.getDouble("rawScore"))
            .toList();
    assertThat(s1Scores).containsExactlyInAnyOrder(4.0, 6.0);
  }

  @Test
  @DisplayName("OVERWRITE thiếu reason, reason rỗng hoặc > 500 ký tự -> 400 VALIDATION_ERROR")
  void overwrite_missingOrTooLongReason_returns400() throws Exception {
    long before = countBatches();
    String reimportCsv = csv(s1.getStudentCode() + ",4,6");

    for (String badReason : new String[] {null, "   ", "a".repeat(501)}) {
      var req =
          rawUpload(lecturerToken, section.getId(), assessment.getId(), reimportCsv)
              .param("reimportPolicy", "OVERWRITE")
              .param("columnMapping", defaultMapping());
      if (badReason != null) {
        req.param("reason", badReason);
      }
      mockMvc
          .perform(req)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    assertThat(countBatches()).isEqualTo(before);
  }

  @Test
  @DisplayName("Lớp LOCKED chặn import OVERWRITE -> 422 SECTION_SCORE_LOCKED")
  void overwrite_sectionLocked_returns422() throws Exception {
    section.setStatus(SectionStatus.LOCKED);
    mongo().save(section);

    mockMvc
        .perform(
            rawUpload(
                    lecturerToken,
                    section.getId(),
                    assessment.getId(),
                    csv(s1.getStudentCode() + ",4,6"))
                .param("reimportPolicy", "OVERWRITE")
                .param("reason", "Phúc khảo")
                .param("columnMapping", defaultMapping()))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.message").value(containsString("SECTION_SCORE_LOCKED")));
  }

  @Test
  @DisplayName("Học kỳ trạng thái CLOSED vẫn cho phép import/ghi đè điểm")
  void overwrite_whenTermClosed_isAllowed() throws Exception {
    term.setStatus(TermStatus.CLOSED);
    mongo().save(term);

    overwriteValidateAndConfirm(csv(s1.getStudentCode() + ",3.5,5.5"), "Phúc khảo sau khi đóng kỳ");

    List<Double> s1Scores =
        scoresOfSection().stream()
            .filter(d -> s1.getId().equals(d.getObjectId("studentId").toHexString()))
            .map(d -> d.getDouble("rawScore"))
            .toList();
    assertThat(s1Scores).containsExactlyInAnyOrder(3.5, 5.5);
  }

  @Test
  @DisplayName("Học kỳ trạng thái OPEN cho phép import/ghi đè điểm")
  void overwrite_whenTermStillOpen_isAllowed() throws Exception {
    term.setStatus(TermStatus.OPEN);
    mongo().save(term);

    overwriteValidateAndConfirm(
        csv(s1.getStudentCode() + ",3.75,5.25"), "Nhập bù điểm sau khi kết thúc lịch học kỳ");

    List<Double> s1Scores =
        scoresOfSection().stream()
            .filter(d -> s1.getId().equals(d.getObjectId("studentId").toHexString()))
            .map(d -> d.getDouble("rawScore"))
            .toList();
    assertThat(s1Scores).containsExactlyInAnyOrder(3.75, 5.25);
  }

  @Test
  @DisplayName(
      "Bài đánh giá DRAFT chặn import OVERWRITE -> 422; đề cương ARCHIVED và CTĐT ARCHIVED vẫn cho phép nhập/ghi đè điểm")
  void overwrite_lockedParents_behavior() throws Exception {
    assessment.setStatus(AssessmentStatus.DRAFT);
    assessment = mongo().save(assessment);
    mockMvc
        .perform(
            rawUpload(
                    lecturerToken,
                    section.getId(),
                    assessment.getId(),
                    csv(s1.getStudentCode() + ",4,6"))
                .param("reimportPolicy", "OVERWRITE")
                .param("reason", "Phúc khảo")
                .param("columnMapping", defaultMapping()))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.message").value(containsString("ASSESSMENT_NOT_LOCKED")));
    assessment.setStatus(AssessmentStatus.SCORE_ENTERED);
    assessment = mongo().save(assessment);

    Syllabus syllabus = mongo().findById(section.getSyllabusId(), Syllabus.class);
    assertThat(syllabus).isNotNull();
    syllabus.setStatus(SyllabusStatus.ARCHIVED);
    mongo().save(syllabus);
    mockMvc
        .perform(
            rawUpload(
                    lecturerToken,
                    section.getId(),
                    assessment.getId(),
                    csv(s1.getStudentCode() + ",4,6"))
                .param("reimportPolicy", "OVERWRITE")
                .param("reason", "Phúc khảo khi đề cương ARCHIVED")
                .param("columnMapping", defaultMapping()))
        .andExpect(status().isCreated());
    syllabus.setStatus(SyllabusStatus.CONFIRMED);
    mongo().save(syllabus);

    Program program = fixtures.program();
    ProgramVersion archivedPv = fixtures.programVersion(program, ProgramVersionStatus.ARCHIVED);
    var course =
        mongo().findById(section.getCourseId(), com.hcmute.lms.lmsapi.document.Course.class);
    assertThat(course).isNotNull();
    fixtures.programCourse(archivedPv, course);
    mockMvc
        .perform(
            rawUpload(
                    lecturerToken,
                    section.getId(),
                    assessment.getId(),
                    csv(s1.getStudentCode() + ",5,7"))
                .param("reimportPolicy", "OVERWRITE")
                .param("reason", "Phúc khảo khi CTĐT ARCHIVED")
                .param("columnMapping", defaultMapping()))
        .andExpect(status().isCreated());
  }

  @Test
  @DisplayName(
      "OVERWRITE vẫn kiểm tra biên điểm vượt maxScore -> validate báo HAS_ERRORS và không confirm được")
  void overwrite_outOfRangeScore_failsValidation() throws Exception {
    String batchId =
        uploadOverwrite(lecturerToken, csv(s1.getStudentCode() + ",9.5,6"), "Nhập nhầm điểm");

    mockMvc
        .perform(postAction(lecturerToken, batchId, "validate"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("HAS_ERRORS"))
        .andExpect(jsonPath("$.stats.errorRows").value(1));

    mockMvc
        .perform(postAction(lecturerToken, batchId, "confirm"))
        .andExpect(status().isUnprocessableEntity());
  }

  @Test
  @DisplayName(
      "VICE_DEAN, DEAN hoặc giảng viên không phụ trách lớp -> 403 Forbidden; ADMIN được phép")
  void overwrite_unauthorizedUsers_return403() throws Exception {
    String viceDeanToken = fixtures.bearerFor(Role.VICE_DEAN);
    String deanToken = fixtures.bearerFor(Role.DEAN);

    for (String bearer : List.of(otherLecturerToken, viceDeanToken, deanToken)) {
      mockMvc
          .perform(
              rawUpload(
                      bearer,
                      section.getId(),
                      assessment.getId(),
                      csv(s1.getStudentCode() + ",4,6"))
                  .param("reimportPolicy", "OVERWRITE")
                  .param("reason", "Phúc khảo")
                  .param("columnMapping", defaultMapping()))
          .andExpect(status().isForbidden());
    }
  }
}
