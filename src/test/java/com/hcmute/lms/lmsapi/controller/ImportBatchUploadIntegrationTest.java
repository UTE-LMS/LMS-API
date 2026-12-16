package com.hcmute.lms.lmsapi.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentCloResult;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.enums.AssessmentStatus;
import com.hcmute.lms.lmsapi.enums.ResultStatus;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.enums.SectionStatus;
import com.hcmute.lms.lmsapi.enums.TermStatus;
import com.hcmute.lms.lmsapi.repository.AssessmentCloResultRepository;
import com.hcmute.lms.lmsapi.service.ImportFileStorage;
import com.hcmute.lms.lmsapi.testsupport.ApiTestFixtures;
import com.hcmute.lms.lmsapi.testsupport.ScoreImportIntegrationBase;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MvcResult;

@DisplayName("F05b: tải tệp điểm, ánh xạ cột, chống nhập trùng (US-21)")
class ImportBatchUploadIntegrationTest extends ScoreImportIntegrationBase {

  @Autowired private ImportFileStorage fileStorage;
  @Autowired private AssessmentCloResultRepository assessmentCloResultRepository;

  private String goodCsv() {
    return csv(s1.getStudentCode() + ",3,6", s2.getStudentCode() + ",4,0");
  }

  private static String sha256(String text) throws Exception {
    return HexFormat.of()
        .formatHex(
            MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
  }

  @Test
  @DisplayName(
      "US-21/AC-1: tải CSV hợp lệ cho lớp + bài APPROVED -> lô UPLOADED có checksum, tên tệp, người tải, tệp gốc đã lưu")
  void us21_ac1_uploadCreatesUploadedBatch() throws Exception {
    String csv = goodCsv();

    MvcResult result =
        mockMvc
            .perform(upload(lecturerToken, csv, "MISSING", defaultMapping()))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("UPLOADED"))
            .andExpect(jsonPath("$.sectionId").value(section.getId()))
            .andExpect(jsonPath("$.assessmentId").value(assessment.getId()))
            .andExpect(jsonPath("$.fileName").value("scores.csv"))
            .andExpect(jsonPath("$.fileChecksum").value(sha256(csv)))
            .andExpect(jsonPath("$.sourceSystem").value("CSV"))
            .andExpect(jsonPath("$.reimportPolicy").value("REJECT_ON_CONFLICT"))
            .andExpect(jsonPath("$.uploadedBy").value(lecturer.getId()))
            .andExpect(jsonPath("$.stats").doesNotExist())
            .andReturn();

    String batchId = read(result, "$.id");
    String fileRef = read(result, "$.fileRef");
    assertThat(fileRef).isEqualTo(batchId + ".csv");
    assertThat(new String(fileStorage.load(fileRef), StandardCharsets.UTF_8)).isEqualTo(csv);
    Document stored = batchDocument(batchId);
    assertThat(stored.getString("status")).isEqualTo("UPLOADED");
    assertThat(stored.getString("fileChecksum")).isEqualTo(sha256(csv));
    assertThat(stored.getDate("createdAt")).isNotNull();
  }

  @Test
  @DisplayName(
      "US-21/AC-2: ánh xạ cột (externalRef hoặc _id) được xác định về _id câu hỏi, lưu trong lô và dùng lại cho lô sau cùng bài")
  void us21_ac2_columnMappingIsStoredAndReused() throws Exception {
    MvcResult first =
        mockMvc
            .perform(upload(lecturerToken, goodCsv(), "BLANK", defaultMapping()))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.columnMapping.studentColumn").value("studentCode"))
            .andExpect(jsonPath("$.columnMapping.items", hasSize(2)))
            .andExpect(jsonPath("$.columnMapping.items[0].column").value("Q1"))
            .andExpect(jsonPath("$.columnMapping.items[0].item").value(itemId(0)))
            .andExpect(jsonPath("$.columnMapping.items[1].column").value("Q2"))
            .andExpect(jsonPath("$.columnMapping.items[1].item").value(itemId(1)))
            .andReturn();

    String firstId = read(first, "$.id");

    // Lô sau: tệp khác, không gửi columnMapping -> dùng lại ánh xạ của lô trước.
    mockMvc
        .perform(upload(lecturerToken, csv(s3.getStudentCode() + ",1,1"), "BLANK", null))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").value(org.hamcrest.Matchers.not(firstId)))
        .andExpect(jsonPath("$.columnMapping.items[0].item").value(itemId(0)))
        .andExpect(jsonPath("$.columnMapping.items[1].item").value(itemId(1)));
  }

  @Test
  @DisplayName(
      "US-21/AC-2: tên cột tùy ý và cột sinh viên đặt tên khác được ánh xạ theo cấu hình, không cần tên Q1/Q2")
  void us21_ac2_customColumnNames() throws Exception {
    String csv = "Mã SV;Câu 1.5;Điểm câu 2\n" + s1.getStudentCode() + ";3;6\n";
    String mapping =
        "{\"studentColumn\":\"Mã SV\",\"items\":[{\"column\":\"Câu 1.5\",\"item\":\""
            + itemId(0)
            + "\"},{\"column\":\"Điểm câu 2\",\"item\":\""
            + externalRef(1)
            + "\"}]}";

    mockMvc
        .perform(upload(lecturerToken, csv, "MISSING", mapping))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.columnMapping.studentColumn").value("Mã SV"))
        .andExpect(jsonPath("$.columnMapping.items[0].column").value("Câu 1.5"))
        .andExpect(jsonPath("$.columnMapping.items[1].item").value(itemId(1)));
  }

  @Test
  @DisplayName(
      "US-21/AC-3: tải lại đúng tệp đã CONFIRMED (cùng lớp, bài, checksum) -> 409, không tạo lô mới")
  void us21_ac3_sameConfirmedFileIsRejected() throws Exception {
    String csv = goodCsv();
    String id = uploadAndValidate(csv, "MISSING");
    mockMvc.perform(postAction(lecturerToken, id, "confirm")).andExpect(status().isOk());
    long batchesBefore = countBatches();

    mockMvc
        .perform(upload(lecturerToken, csv, "MISSING", defaultMapping()))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CONFLICT"));

    assertThat(countBatches()).isEqualTo(batchesBefore);
  }

  @Test
  @DisplayName(
      "US-21/AC-3 (biên): tệp trùng checksum nhưng lô trước chưa CONFIRMED (hoặc đã hủy) vẫn được tải lại")
  void us21_ac3_sameFileAllowedWhenPreviousWasNotConfirmed() throws Exception {
    String csv = goodCsv();
    String first = uploadOk(csv, "MISSING");
    mockMvc.perform(postAction(lecturerToken, first, "rollback")).andExpect(status().isOk());

    mockMvc
        .perform(upload(lecturerToken, csv, "MISSING", defaultMapping()))
        .andExpect(status().isCreated());
    mockMvc
        .perform(upload(lecturerToken, csv, "MISSING", defaultMapping()))
        .andExpect(status().isCreated());

    assertThat(countBatches()).isEqualTo(3);
  }

  @Test
  @DisplayName("US-21/AC-3 (biên): cùng nội dung nhưng ở bài/lớp khác không bị coi là nhập trùng")
  void us21_ac3_checksumIsScopedToSectionAndAssessment() throws Exception {
    String csv = goodCsv();
    String id = uploadAndValidate(csv, "MISSING");
    mockMvc.perform(postAction(lecturerToken, id, "confirm")).andExpect(status().isOk());
    Assessment second = fixtures.sectionAssessment(section, AssessmentStatus.LOCKED, 4, 6);
    String mapping =
        "{\"items\":[{\"column\":\"Q1\",\"item\":\""
            + second.getItems().get(0).getId()
            + "\"},{\"column\":\"Q2\",\"item\":\""
            + second.getItems().get(1).getId()
            + "\"}]}";

    mockMvc
        .perform(uploadTo(lecturerToken, section.getId(), second.getId(), csv, "MISSING", mapping))
        .andExpect(status().isCreated());
  }

  @Test
  @DisplayName("US-21/AC-4: bài DRAFT chưa LOCKED -> 422, không tạo lô")
  void us21_ac4_assessmentNotOpenForScores() throws Exception {
    Assessment closed = fixtures.sectionAssessment(section, AssessmentStatus.DRAFT, 4, 6);
    String mapping =
        "{\"items\":[{\"column\":\"Q1\",\"item\":\"" + closed.getItems().get(0).getId() + "\"}]}";

    mockMvc
        .perform(
            uploadTo(lecturerToken, section.getId(), closed.getId(), goodCsv(), "MISSING", mapping))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("BUSINESS_RULE_VIOLATION"))
        .andExpect(jsonPath("$.message").value(containsString("DRAFT")));

    assertThat(countBatches()).isZero();
  }

  @Test
  @DisplayName("US-21/AC-4: bài SCORE_ENTERED vẫn nhận lô mới (nhập thêm)")
  void us21_ac4_scoreEnteredAllowed() throws Exception {
    Assessment entered = fixtures.sectionAssessment(section, AssessmentStatus.SCORE_ENTERED, 4, 6);
    String mapping =
        "{\"items\":[{\"column\":\"Q1\",\"item\":\"" + entered.getItems().get(0).getId() + "\"}]}";
    mockMvc
        .perform(
            uploadTo(
                lecturerToken, section.getId(), entered.getId(), goodCsv(), "MISSING", mapping))
        .andExpect(status().isCreated());
  }

  @Test
  @DisplayName("US-21/AC-4: học kỳ đã đóng (CLOSED) vẫn cho phép nhập điểm -> 201")
  void us21_ac4_termClosedStillAllowsImport() throws Exception {
    setTermStatus(TermStatus.CLOSED);
    mockMvc
        .perform(upload(lecturerToken, goodCsv(), "MISSING", defaultMapping()))
        .andExpect(status().isCreated());

    assertThat(countBatches()).isEqualTo(1);
  }

  @Test
  @DisplayName(
      "US-21/AC-4: lớp LOCKED chặn nhập điểm, lớp CLOSED (chỉ đóng băng ghi danh) vẫn nhập được")
  void us21_ac4_sectionLockedBlocksImport() throws Exception {
    setSectionStatus(SectionStatus.CLOSED);
    mockMvc
        .perform(upload(lecturerToken, goodCsv(), "MISSING", defaultMapping()))
        .andExpect(status().isCreated());

    setSectionStatus(SectionStatus.LOCKED);
    mockMvc
        .perform(
            upload(lecturerToken, csv(s3.getStudentCode() + ",1,1"), "MISSING", defaultMapping()))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.message").value(containsString("LOCKED")));
    assertThat(countBatches()).isEqualTo(1);
  }

  @Test
  @DisplayName("US-21: bài của lớp khác hoặc không tồn tại -> 404; id sai định dạng -> 400")
  void us21_assessmentMustBelongToSection() throws Exception {
    CourseSection otherSection = fixtures.section(section.getCourseId(), List.of(lecturer.getId()));
    Assessment foreign = fixtures.sectionAssessment(otherSection, AssessmentStatus.LOCKED, 4);

    mockMvc
        .perform(
            uploadTo(
                lecturerToken,
                section.getId(),
                foreign.getId(),
                goodCsv(),
                "MISSING",
                defaultMapping()))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(
            uploadTo(
                lecturerToken,
                section.getId(),
                ApiTestFixtures.missingId(),
                goodCsv(),
                "MISSING",
                defaultMapping()))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(
            uploadTo(
                lecturerToken,
                section.getId(),
                "khong-phai-objectid",
                goodCsv(),
                "MISSING",
                defaultMapping()))
        .andExpect(status().isBadRequest());
  }

  @Test
  @DisplayName("US-23/AC-2: thiếu reimportPolicy -> 400")
  void us23_ac2_reimportPolicyIsMandatory() throws Exception {
    mockMvc
        .perform(
            rawUpload(lecturerToken, section.getId(), assessment.getId(), goodCsv())
                .param("columnMapping", defaultMapping()))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

    assertThat(countBatches()).isZero();
  }

  @Test
  @DisplayName(
      "US-23/AC-2: REJECT_ON_CONFLICT và OVERWRITE (có reason) được chấp nhận; UPDATE_BLANK_ONLY chờ Q19 -> 422; EXCEL -> 422")
  void us23_ac2_onlyRejectOnConflictAndNoExcel() throws Exception {
    mockMvc
        .perform(
            rawUpload(lecturerToken, section.getId(), assessment.getId(), goodCsv())
                .param("reimportPolicy", "UPDATE_BLANK_ONLY")
                .param("columnMapping", defaultMapping()))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.message").value(containsString("Q19")));
    mockMvc
        .perform(
            rawUpload(lecturerToken, section.getId(), assessment.getId(), goodCsv())
                .param("reimportPolicy", "OVERWRITE")
                .param("columnMapping", defaultMapping()))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    mockMvc
        .perform(
            rawUpload(lecturerToken, section.getId(), assessment.getId(), goodCsv())
                .param("reimportPolicy", "OVERWRITE")
                .param("reason", "Cập nhật điểm sau phúc khảo")
                .param("columnMapping", defaultMapping()))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.reimportPolicy").value("OVERWRITE"))
        .andExpect(jsonPath("$.reason").value("Cập nhật điểm sau phúc khảo"));
    mockMvc
        .perform(
            rawUpload(lecturerToken, section.getId(), assessment.getId(), goodCsv())
                .param("reimportPolicy", "REJECT_ON_CONFLICT")
                .param("sourceSystem", "EXCEL")
                .param("columnMapping", defaultMapping()))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.message").value(containsString("Excel")));
    mockMvc
        .perform(
            rawUpload(lecturerToken, section.getId(), assessment.getId(), goodCsv())
                .param("reimportPolicy", "REJECT_ON_CONFLICT")
                .param("sourceSystem", "MOODLE_EXPORT")
                .param("columnMapping", defaultMapping()))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.sourceSystem").value("MOODLE_EXPORT"));

    assertThat(countBatches()).isEqualTo(2);
  }

  @Test
  @DisplayName(
      "US-22/AC-4: lỗi cấp tệp (rỗng, chỉ tiêu đề, thiếu cột, ánh xạ sai, JSON sai) -> 400/422 rõ ràng, không 500, không tạo lô")
  void us22_ac4_fileLevelErrorsCreateNoBatch() throws Exception {
    assertRejected(upload(lecturerToken, "", "BLANK", defaultMapping()), 400, "rỗng");
    assertRejected(
        upload(lecturerToken, "studentCode,Q1,Q2\n", "BLANK", defaultMapping()),
        400,
        "không có dòng dữ liệu");
    assertRejected(
        upload(lecturerToken, "ref,Q1,Q2\nA,1,2\n", "BLANK", defaultMapping()),
        400,
        "thiếu cột mã sinh viên");
    assertRejected(
        upload(lecturerToken, "studentCode,Q1\nA,1\n", "BLANK", defaultMapping()),
        400,
        "thiếu cột [Q2]");
    assertRejected(
        upload(lecturerToken, "studentCode,Q1,q1\nA,1,2\n", "BLANK", defaultMapping()),
        400,
        "nhiều lần");
    assertRejected(upload(lecturerToken, goodCsv(), "BLANK", "{không phải json"), 400, "JSON");
    assertRejected(upload(lecturerToken, goodCsv(), "BLANK", null), 400, "Chưa có ánh xạ");
    assertRejected(
        upload(
            lecturerToken,
            goodCsv(),
            "BLANK",
            "{\"items\":[{\"column\":\"Q1\",\"item\":\"khong-co-cau-nay\"}]}"),
        422,
        "khớp");
    assertRejected(
        upload(
            lecturerToken,
            goodCsv(),
            "BLANK",
            "{\"items\":[{\"column\":\"Q1\",\"item\":\""
                + itemId(0)
                + "\"},"
                + "{\"column\":\"Q2\",\"item\":\""
                + itemId(0)
                + "\"}]}"),
        422,
        "nhiều cột");
    assertRejected(
        upload(
            lecturerToken,
            goodCsv(),
            "BLANK",
            "{\"items\":[{\"column\":\"Q1\",\"item\":\""
                + itemId(0)
                + "\"},"
                + "{\"column\":\"q1\",\"item\":\""
                + itemId(1)
                + "\"}]}"),
        400,
        "nhiều lần");
    assertRejected(
        upload(lecturerToken, goodCsv(), "BLANK", "{\"items\":[{\"column\":\"Q1\"}]}"),
        400,
        "column và item");

    assertThat(countBatches()).isZero();
  }

  private void assertRejected(
      org.springframework.test.web.servlet.RequestBuilder request, int expected, String part)
      throws Exception {
    mockMvc
        .perform(request)
        .andExpect(status().is(expected))
        .andExpect(jsonPath("$.message").value(containsString(part)));
  }

  @Test
  @DisplayName("US-21: ánh xạ hai cột cùng khớp một câu hỏi -> 422")
  void us21_duplicateItemMapping() throws Exception {
    mockMvc
        .perform(
            upload(
                lecturerToken,
                goodCsv(),
                "BLANK",
                "{\"items\":[{\"column\":\"Q1\",\"item\":\""
                    + itemId(0)
                    + "\"},{\"column\":\"Q2\",\"item\":\""
                    + itemId(0)
                    + "\"}]}"))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.message").value(containsString("nhiều")));
  }

  @Test
  @DisplayName(
      "Chung: người ngoài lớp (GV khác), DEAN/VICE_DEAN và người chưa đăng nhập không tải được lô; ADMIN được tải")
  void authorizationOnUpload() throws Exception {
    String viceDean = fixtures.bearerFor(Role.VICE_DEAN);
    String dean = fixtures.bearerFor(Role.DEAN);

    mockMvc
        .perform(upload(otherLecturerToken, goodCsv(), "BLANK", defaultMapping()))
        .andExpect(status().isForbidden());
    for (String token : new String[] {viceDean, dean}) {
      mockMvc
          .perform(upload(token, goodCsv(), "BLANK", defaultMapping()))
          .andExpect(status().isForbidden());
    }
    mockMvc
        .perform(upload(null, goodCsv(), "BLANK", defaultMapping()))
        .andExpect(status().isUnauthorized());

    assertThat(countBatches()).isZero();
  }

  @Test
  @DisplayName(
      "US-21 (Phase 3): tự động nhận diện cột điểm và sinh viên từ header tệp mẫu khi không gửi columnMapping")
  void us21_autoDetectMappingFromTemplateCsvHeaders() throws Exception {
    String csv =
        "MaSV,HoTen,Q1 - CLO1 (Max: 4.0),Q2 - CLO1 (Max: 6.0)\n"
            + s1.getStudentCode()
            + ",Nguyen Van A,3.5,5.5\n";

    MvcResult uploadRes =
        mockMvc
            .perform(upload(lecturerToken, csv, "BLANK", null))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("UPLOADED"))
            .andExpect(jsonPath("$.columnMapping.studentColumn").value("MaSV"))
            .andExpect(jsonPath("$.columnMapping.items", hasSize(2)))
            .andExpect(jsonPath("$.columnMapping.items[0].column").value("Q1 - CLO1 (Max: 4.0)"))
            .andExpect(jsonPath("$.columnMapping.items[0].item").value(itemId(0)))
            .andExpect(jsonPath("$.columnMapping.items[1].column").value("Q2 - CLO1 (Max: 6.0)"))
            .andExpect(jsonPath("$.columnMapping.items[1].item").value(itemId(1)))
            .andReturn();

    String batchId = read(uploadRes, "$.id");

    // Validate thành công
    mockMvc
        .perform(postAction(lecturerToken, batchId, "validate"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("VALIDATED"))
        .andExpect(jsonPath("$.stats.errorRows").value(0))
        .andExpect(jsonPath("$.stats.scoreCount").value(2));

    // Confirm thành công
    mockMvc
        .perform(postAction(lecturerToken, batchId, "confirm"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CONFIRMED"));

    // Xem lại danh sách điểm đã nhập theo sinh viên và câu hỏi/CLO (phân trang theo sinh viên)
    mockMvc
        .perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/v1/assessments/{id}/scores", assessment.getId())
                .header("Authorization", lecturerToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content", hasSize(2)))
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.totalPages").value(1))
        .andExpect(jsonPath("$.last").value(true))
        .andExpect(jsonPath("$.content[0].studentCode").value(s1.getStudentCode()))
        .andExpect(jsonPath("$.content[0].itemCode").value("Q1"))
        .andExpect(
            jsonPath("$.content[0].cloId")
                .value(assessment.getItems().get(0).getOutcomeMappings().get(0).getCloId()))
        .andExpect(jsonPath("$.content[0].rawScore").value(3.5))
        .andExpect(jsonPath("$.content[0].maxScore").value(4.0))
        .andExpect(jsonPath("$.content[0].importBatchId").value(batchId))
        .andExpect(jsonPath("$.content[1].itemCode").value("Q2"))
        .andExpect(jsonPath("$.content[1].rawScore").value(5.5));

    mockMvc
        .perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/v1/sections/{sectionId}/assessments/{assessmentId}/scores",
                    section.getId(),
                    assessment.getId())
                .header("Authorization", lecturerToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content", hasSize(2)))
        .andExpect(jsonPath("$.totalElements").value(1));
  }

  @Test
  @DisplayName(
      "scores: phân trang theo nhóm sinh viên (không cắt đôi SV), lọc search và xuất CSV/XLSX toàn bộ")
  void scores_paginationByStudentSearchAndExport() throws Exception {
    MvcResult uploaded =
        mockMvc
            .perform(upload(lecturerToken, goodCsv(), "MISSING", defaultMapping()))
            .andExpect(status().isCreated())
            .andReturn();
    String batchId = read(uploaded, "$.id");
    mockMvc.perform(postAction(lecturerToken, batchId, "validate")).andExpect(status().isOk());
    mockMvc.perform(postAction(lecturerToken, batchId, "confirm")).andExpect(status().isOk());

    List<String> sortedCodes =
        List.of(s1.getStudentCode(), s2.getStudentCode()).stream().sorted().toList();

    // size=1 -> mỗi trang trả đủ cả Q1 và Q2 của đúng 1 sinh viên
    mockMvc
        .perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/v1/assessments/{id}/scores?page=0&size=1", assessment.getId())
                .header("Authorization", lecturerToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(2))
        .andExpect(jsonPath("$.totalPages").value(2))
        .andExpect(jsonPath("$.last").value(false))
        .andExpect(jsonPath("$.content", hasSize(2)))
        .andExpect(jsonPath("$.content[0].studentCode").value(sortedCodes.get(0)))
        .andExpect(jsonPath("$.content[1].studentCode").value(sortedCodes.get(0)));

    mockMvc
        .perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/v1/assessments/{id}/scores?page=1&size=1", assessment.getId())
                .header("Authorization", lecturerToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.last").value(true))
        .andExpect(jsonPath("$.content", hasSize(2)))
        .andExpect(jsonPath("$.content[0].studentCode").value(sortedCodes.get(1)));

    // search theo itemCode Q2 hoặc studentCode
    mockMvc
        .perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/v1/assessments/{id}/scores?search={q}",
                    assessment.getId(),
                    s2.getStudentCode())
                .header("Authorization", lecturerToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content", hasSize(2)))
        .andExpect(jsonPath("$.content[0].studentCode").value(s2.getStudentCode()));

    // Tham số page/size sai biên -> 400
    mockMvc
        .perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/v1/assessments/{id}/scores?page=-1&size=20", assessment.getId())
                .header("Authorization", lecturerToken))
        .andExpect(status().isBadRequest());
    mockMvc
        .perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/v1/assessments/{id}/scores?page=0&size=101", assessment.getId())
                .header("Authorization", lecturerToken))
        .andExpect(status().isBadRequest());

    // Xuất CSV toàn bộ bảng điểm (không bị cắt trang)
    mockMvc
        .perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/v1/assessments/{id}/scores/export", assessment.getId())
                .header("Authorization", lecturerToken))
        .andExpect(status().isOk())
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                .string(HttpHeaders.CONTENT_TYPE, containsString("text/csv")))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                .string(HttpHeaders.CONTENT_DISPOSITION, containsString("-scores.csv")))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                .string(containsString(s1.getStudentCode())))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                .string(containsString(s2.getStudentCode())));

    // Xuất XLSX qua endpoint theo section
    mockMvc
        .perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/v1/sections/{sectionId}/assessments/{assessmentId}/scores/export?format=xlsx",
                    section.getId(),
                    assessment.getId())
                .header("Authorization", lecturerToken))
        .andExpect(status().isOk())
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                .string(
                    HttpHeaders.CONTENT_TYPE,
                    containsString("application/vnd.openxmlformats-officedocument")))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                .string(HttpHeaders.CONTENT_DISPOSITION, containsString("-scores.xlsx")));
  }

  @Test
  @DisplayName(
      "scores: studentPassed trả true/false/null theo assessment_clo_results và {} khi trang rỗng")
  void scores_studentPassedReflectsPassFailInsufficientAndEmpty() throws Exception {
    // Chưa nhập điểm -> content rỗng, studentPassed = {}
    mockMvc
        .perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/v1/assessments/{id}/scores", assessment.getId())
                .header("Authorization", lecturerToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content", hasSize(0)))
        .andExpect(jsonPath("$.studentPassed").isMap())
        .andExpect(jsonPath("$.studentPassed.length()").value(0));

    MvcResult uploaded =
        mockMvc
            .perform(upload(lecturerToken, goodCsv(), "MISSING", defaultMapping()))
            .andExpect(status().isCreated())
            .andReturn();
    String batchId = read(uploaded, "$.id");
    mockMvc.perform(postAction(lecturerToken, batchId, "validate")).andExpect(status().isOk());
    mockMvc.perform(postAction(lecturerToken, batchId, "confirm")).andExpect(status().isOk());

    String cloId = assessment.getCloWeights().get(0).getCloId();
    // s1: Q1=3/4, Q2=6/6 -> đạt; s2: Q1=4/4, Q2=0/6 -> chưa đạt
    mockMvc
        .perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/v1/assessments/{id}/scores", assessment.getId())
                .header("Authorization", lecturerToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.studentPassed.length()").value(2))
        .andExpect(jsonPath("$.studentPassed['" + s1.getId() + "']").value(true))
        .andExpect(jsonPath("$.studentPassed['" + s2.getId() + "']").value(false))
        .andExpect(jsonPath("$.cloColumns", hasSize(1)))
        .andExpect(jsonPath("$.cloColumns[0].cloId").value(cloId))
        .andExpect(jsonPath("$.cloColumns[0].cloCode").value("CLO1"))
        .andExpect(jsonPath("$.studentCloAttainments.length()").value(2))
        .andExpect(
            jsonPath("$.studentCloAttainments['" + s1.getId() + "']['" + cloId + "'].status")
                .value("COMPUTED"))
        .andExpect(
            jsonPath("$.studentCloAttainments['" + s1.getId() + "']['" + cloId + "'].passed")
                .value(true))
        .andExpect(
            jsonPath("$.studentCloAttainments['" + s1.getId() + "']['" + cloId + "'].resultId")
                .isNotEmpty())
        .andExpect(
            jsonPath("$.studentCloAttainments['" + s2.getId() + "']['" + cloId + "'].passed")
                .value(false));

    // Tìm kiếm không khớp -> studentPassed = {}
    mockMvc
        .perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/v1/assessments/{id}/scores?search=KHONG_TON_TAI", assessment.getId())
                .header("Authorization", lecturerToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content", hasSize(0)))
        .andExpect(jsonPath("$.studentPassed").isMap())
        .andExpect(jsonPath("$.studentPassed.length()").value(0));

    // Phân trang size=1 -> studentPassed chỉ chứa đúng 1 SV của trang
    String firstStudentId =
        s1.getStudentCode().compareTo(s2.getStudentCode()) <= 0 ? s1.getId() : s2.getId();
    String secondStudentId =
        s1.getStudentCode().compareTo(s2.getStudentCode()) <= 0 ? s2.getId() : s1.getId();
    mockMvc
        .perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/v1/assessments/{id}/scores?page=0&size=1", assessment.getId())
                .header("Authorization", lecturerToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.studentPassed.length()").value(1))
        .andExpect(jsonPath("$.studentPassed", hasKey(firstStudentId)));
    mockMvc
        .perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/v1/assessments/{id}/scores?page=1&size=1", assessment.getId())
                .header("Authorization", lecturerToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.studentPassed.length()").value(1))
        .andExpect(jsonPath("$.studentPassed", hasKey(secondStudentId)));

    // Thiếu dữ liệu (INSUFFICIENT_DATA, passed = null) -> JSON giữ nguyên key với value null
    List<AssessmentCloResult> s2Results =
        assessmentCloResultRepository.findBySectionIdAndAssessmentIdAndStudentIdIn(
            section.getId(), assessment.getId(), List.of(s2.getId()));
    for (AssessmentCloResult r : s2Results) {
      r.setStatus(ResultStatus.INSUFFICIENT_DATA);
      r.setPassed(null);
      r.setValue(null);
    }
    assessmentCloResultRepository.saveAll(s2Results);

    mockMvc
        .perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/v1/assessments/{id}/scores?search={q}",
                    assessment.getId(),
                    s2.getStudentCode())
                .header("Authorization", lecturerToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.studentPassed.length()").value(1))
        .andExpect(jsonPath("$.studentPassed", hasKey(s2.getId())))
        .andExpect(jsonPath("$.studentPassed['" + s2.getId() + "']", nullValue()))
        .andExpect(
            jsonPath("$.studentCloAttainments['" + s2.getId() + "']['" + cloId + "'].status")
                .value("INSUFFICIENT_DATA"))
        .andExpect(
            jsonPath("$.studentCloAttainments['" + s2.getId() + "']['" + cloId + "'].value")
                .value(nullValue()))
        .andExpect(
            jsonPath("$.studentCloAttainments['" + s2.getId() + "']['" + cloId + "'].passed")
                .value(nullValue()));

    // Export CSV sau khi có dữ liệu thiếu: chứa cột CLO và hiển thị "Thiếu dữ liệu" thay vì 0%
    mockMvc
        .perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/v1/assessments/{id}/scores/export", assessment.getId())
                .header("Authorization", lecturerToken))
        .andExpect(status().isOk())
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                .string(containsString("CLO1 (%)")))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                .string(containsString("CLO1 (Kết quả)")))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                .string(containsString("Thiếu dữ liệu")));
  }
}
