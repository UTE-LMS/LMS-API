package com.hcmute.lms.lmsapi.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hcmute.lms.lmsapi.enums.EnrollmentStatus;
import com.hcmute.lms.lmsapi.enums.SectionStatus;
import com.hcmute.lms.lmsapi.testsupport.ScoreImportIntegrationBase;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.UpdateOptions;
import com.mongodb.client.model.Updates;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Xem trước mức đạt CLO của lô chưa xác nhận (ADR 0028). DỮ LIỆU THỬ NGHIỆM: bài có Q1 (tối đa 4)
 * và Q2 (tối đa 6) cùng đo CLO1, ngưỡng 0,5; lớp có 3 sinh viên ENROLLED.
 */
@DisplayName("F05b: xem trước mức đạt CLO trước khi xác nhận lô điểm (ADR 0028)")
class ImportBatchAttainmentPreviewIntegrationTest extends ScoreImportIntegrationBase {

  private static final String PREVIEW_URL = "/api/v1/import-batches/{id}/attainment-preview";

  private Map<String, Object> summaryWithoutTime(MvcResult result, String path) throws Exception {
    Map<String, Object> summary = new LinkedHashMap<>(read(result, path));
    summary.remove("calculatedAt");
    return summary;
  }

  /** Kết quả đang lưu của bài, đọc qua API chính thức. */
  private Map<String, Object> savedSummary() throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                getAs(lecturerToken, "/api/v1/assessments/{id}/attainment", assessment.getId()))
            .andExpect(status().isOk())
            .andReturn();
    return summaryWithoutTime(result, "$.attainmentSummary");
  }

  private void confirm(String batchId) throws Exception {
    mockMvc.perform(postAction(lecturerToken, batchId, "confirm")).andExpect(status().isOk());
  }

  private String validatedOverwriteBatch(String csv) throws Exception {
    MvcResult uploaded =
        mockMvc
            .perform(
                rawUpload(lecturerToken, section.getId(), assessment.getId(), csv)
                    .param("reimportPolicy", "OVERWRITE")
                    .param("reason", "DỮ LIỆU THỬ NGHIỆM phúc khảo")
                    .param("columnMapping", defaultMapping()))
            .andExpect(status().isCreated())
            .andReturn();
    String batchId = read(uploaded, "$.id");
    mockMvc
        .perform(postAction(lecturerToken, batchId, "validate"))
        .andExpect(jsonPath("$.status").value("VALIDATED"));
    return batchId;
  }

  /** Toàn bộ dữ liệu mà bước xác nhận có thể đụng tới. */
  private Map<String, List<Document>> databaseSnapshot() {
    ObjectId sectionId = new ObjectId(section.getId());
    Query bySection = Query.query(Criteria.where("sectionId").is(sectionId));
    Map<String, List<Document>> snapshot = new LinkedHashMap<>();
    for (String collection :
        List.of("import_batches", "scores", "assessments", "assessment_clo_results")) {
      snapshot.put(collection, mongo().find(bySection, Document.class, collection));
    }
    snapshot.put(
        "audit_logs",
        mongo()
            .find(
                Query.query(Criteria.where("userId").is(new ObjectId(lecturer.getId()))),
                Document.class,
                "audit_logs"));
    return snapshot;
  }

  @Test
  @DisplayName(
      "AC-1/AC-2/AC-3: lần nhập đầu, một SV không có trong tệp -> dự kiến có mẫu số và số thiếu dữ liệu; không ghi gì; bằng đúng kết quả sau xác nhận")
  void firstImport_previewWritesNothingAndEqualsConfirmedResult() throws Exception {
    // Tính tay: s1 = (2+3)/10 = 0,5 (đạt, bằng ngưỡng); s2 = (1+2)/10 = 0,3 (chưa đạt); s3 thiếu.
    // Đạt 1/2 SV đủ dữ liệu, trung bình (0,5+0,3)/2 = 0,4, độ phủ 2/3.
    String batchId =
        uploadAndValidate(csv(s1.getStudentCode() + ",2,3", s2.getStudentCode() + ",1,2"), "BLANK");
    Map<String, List<Document>> before = databaseSnapshot();

    MvcResult preview =
        mockMvc
            .perform(getAs(lecturerToken, PREVIEW_URL, batchId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.batchId").value(batchId))
            .andExpect(jsonPath("$.newScoreCount").value(4))
            .andExpect(jsonPath("$.overwrittenScoreCount").value(0))
            .andExpect(jsonPath("$.changedScoreCount").value(0))
            .andExpect(jsonPath("$.current").isEmpty())
            .andExpect(jsonPath("$.expected.enrolledCount").value(3))
            .andExpect(jsonPath("$.expected.byClo.length()").value(1))
            .andExpect(jsonPath("$.expected.byClo[0].cloCode").value("CLO1"))
            .andExpect(jsonPath("$.expected.byClo[0].passed").value(1))
            .andExpect(jsonPath("$.expected.byClo[0].failed").value(1))
            .andExpect(jsonPath("$.expected.byClo[0].insufficientData").value(1))
            .andExpect(jsonPath("$.expected.byClo[0].mean").value(closeTo(0.4, 1e-9), Double.class))
            .andExpect(
                jsonPath("$.expected.byClo[0].passRate").value(closeTo(0.5, 1e-9), Double.class))
            .andExpect(jsonPath("$.expected.byClo[0].passThreshold").value(0.5))
            .andExpect(
                jsonPath("$.expected.byClo[0].dataCompleteness")
                    .value(closeTo(2.0 / 3, 1e-9), Double.class))
            .andReturn();
    assertThat(databaseSnapshot()).isEqualTo(before);

    confirm(batchId);
    assertThat(savedSummary()).isEqualTo(summaryWithoutTime(preview, "$.expected"));
  }

  @Test
  @DisplayName(
      "AC-2/AC-3/AC-4: OVERWRITE giữ điểm SV không có trong tệp, ghi đè và thêm mới; dự kiến bằng kết quả sau xác nhận")
  void overwrite_previewIncludesExistingScores() throws Exception {
    // Đang lưu: s1 = 5/10 = 0,5 (đạt); s2 = 3/10 = 0,3 (chưa đạt); s3 thiếu.
    confirm(
        uploadAndValidate(
            csv(s1.getStudentCode() + ",2,3", s2.getStudentCode() + ",1,2"), "BLANK"));
    Map<String, Object> savedBefore = savedSummary();

    // Tệp ghi đè: s2 = 4 (cũ 1), 2 (không đổi) -> 6/10 = 0,6 (đạt); s3 = trống (0), 2 -> 0,2 (chưa
    // đạt); s1 không có trong tệp nên giữ 0,5 (đạt). Đạt 2/3, trung bình (0,5+0,6+0,2)/3 = 1,3/3.
    String batchId =
        validatedOverwriteBatch(csv(s2.getStudentCode() + ",4,2", s3.getStudentCode() + ",,2"));
    Map<String, List<Document>> before = databaseSnapshot();

    MvcResult preview =
        mockMvc
            .perform(getAs(lecturerToken, PREVIEW_URL, batchId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.reimportPolicy").value("OVERWRITE"))
            .andExpect(jsonPath("$.newScoreCount").value(2))
            .andExpect(jsonPath("$.overwrittenScoreCount").value(2))
            .andExpect(jsonPath("$.changedScoreCount").value(1))
            .andExpect(jsonPath("$.expected.byClo[0].passed").value(2))
            .andExpect(jsonPath("$.expected.byClo[0].failed").value(1))
            .andExpect(jsonPath("$.expected.byClo[0].insufficientData").value(0))
            .andExpect(
                jsonPath("$.expected.byClo[0].mean").value(closeTo(1.3 / 3, 1e-9), Double.class))
            .andExpect(
                jsonPath("$.expected.byClo[0].passRate")
                    .value(closeTo(2.0 / 3, 1e-9), Double.class))
            .andReturn();
    assertThat(summaryWithoutTime(preview, "$.current")).isEqualTo(savedBefore);
    assertThat(databaseSnapshot()).isEqualTo(before);

    confirm(batchId);
    assertThat(savedSummary()).isEqualTo(summaryWithoutTime(preview, "$.expected"));
  }

  @Test
  @DisplayName(
      "AC-5: CLO thiếu ngưỡng đạt -> 422 nêu rõ CLO, không trả 0%; xác nhận cùng lô cũng bị từ chối")
  void missingThreshold_isReported() throws Exception {
    String batchId = uploadAndValidate(csv(s1.getStudentCode() + ",2,3"), "BLANK");
    // Dữ liệu cũ thiếu ngưỡng: validator của MongoDB chặn khi ghi mới nên phải bỏ qua kiểm tra
    mongo()
        .getCollection("clos")
        .updateOne(
            Filters.eq("_id", new ObjectId(assessment.getCloWeights().get(0).getCloId())),
            Updates.unset("measurement"),
            new UpdateOptions().bypassDocumentValidation(true));

    String expectedMessage = "CLO CLO1 chưa có ngưỡng đạt";
    mockMvc
        .perform(getAs(lecturerToken, PREVIEW_URL, batchId))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.message").value(containsString(expectedMessage)));
    mockMvc
        .perform(postAction(lecturerToken, batchId, "confirm"))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.message").value(containsString(expectedMessage)));
  }

  @Test
  @DisplayName("AC-6: lô chưa kiểm tra, có lỗi hoặc đã xác nhận -> 422")
  void onlyValidatedBatchCanBePreviewed() throws Exception {
    String uploaded = uploadOk(csv(s1.getStudentCode() + ",2,3"), "BLANK");
    String withErrors = uploadAndValidate(csv("NOPE,1,1"), "BLANK");
    String confirmed = uploadAndValidate(csv(s2.getStudentCode() + ",1,2"), "BLANK");
    confirm(confirmed);

    for (Map.Entry<String, String> entry :
        Map.of(uploaded, "UPLOADED", withErrors, "HAS_ERRORS", confirmed, "CONFIRMED").entrySet()) {
      mockMvc
          .perform(getAs(lecturerToken, PREVIEW_URL, entry.getKey()))
          .andExpect(status().isUnprocessableEntity())
          .andExpect(jsonPath("$.message").value(containsString(entry.getValue())));
    }
  }

  @Test
  @DisplayName(
      "AC-6: dữ liệu đổi sau khi kiểm tra (SV rút khỏi lớp) hoặc lớp khóa sổ -> 422 như lúc xác nhận")
  void changedDataOrLockedSection_isRejected() throws Exception {
    String batchId = uploadAndValidate(csv(s1.getStudentCode() + ",2,3"), "BLANK");
    Query enrollment = Query.query(Criteria.where("studentId").is(new ObjectId(s1.getId())));
    mongo()
        .updateFirst(
            enrollment, Update.update("status", EnrollmentStatus.WITHDRAWN.name()), "enrollments");
    mockMvc
        .perform(getAs(lecturerToken, PREVIEW_URL, batchId))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.message").value(containsString("Dữ liệu đã đổi")));

    setSectionStatus(SectionStatus.LOCKED);
    mockMvc
        .perform(getAs(lecturerToken, PREVIEW_URL, batchId))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.message").value(containsString("LOCKED")));
  }

  @Test
  @DisplayName("AC-7: quyền giống xem lô: GV lớp và ADMIN 200; GV khác 403; chưa đăng nhập 401")
  void authorizationMatchesReadingTheBatch() throws Exception {
    String batchId = uploadAndValidate(csv(s1.getStudentCode() + ",2,3"), "BLANK");

    for (String token : List.of(lecturerToken, adminToken)) {
      mockMvc.perform(getAs(token, PREVIEW_URL, batchId)).andExpect(status().isOk());
      mockMvc
          .perform(getAs(token, "/api/v1/import-batches/{id}", batchId))
          .andExpect(status().isOk());
    }
    mockMvc
        .perform(getAs(otherLecturerToken, PREVIEW_URL, batchId))
        .andExpect(status().isForbidden());
    mockMvc.perform(getAs(null, PREVIEW_URL, batchId)).andExpect(status().isUnauthorized());
  }
}
