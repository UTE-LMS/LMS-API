package com.hcmute.lms.lmsapi.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hcmute.lms.lmsapi.document.Course;
import com.hcmute.lms.lmsapi.document.Faculty;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.document.User;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.enums.SyllabusStatus;
import com.hcmute.lms.lmsapi.testsupport.IntegrationTestBase;
import com.hcmute.lms.lmsapi.util.ImportTemplateResponses;
import com.hcmute.lms.lmsapi.util.XlsxCsvConverter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

@DisplayName("F03: Syllabus Chapters CSV/XLSX Import Integration")
class SyllabusChapterImportIntegrationTest extends IntegrationTestBase {

  private Syllabus syllabus;
  private String adminToken;
  private String deanInScopeToken;
  private String viceDeanInScopeToken;
  private String deanOutOfScopeToken;
  private String viceDeanOutOfScopeToken;
  private String viceDeanNoFacultyToken;
  private String assignedLecturerToken;
  private String unassignedLecturerToken;

  @BeforeEach
  void setUpFixtures() {
    Faculty faculty = fixtures.faculty();
    Faculty otherFaculty = fixtures.faculty();

    User assignedLecturer = fixtures.user(Role.LECTURER);

    Course course = fixtures.course();
    course.setFacultyId(faculty.getId());
    course.setAssignedLecturerIds(List.of(assignedLecturer.getId()));
    course = mongo().save(course);

    syllabus = fixtures.syllabus(course, SyllabusStatus.CONFIRMED);
    fixtures.clo(syllabus, "CLO1");
    fixtures.clo(syllabus, "CLO2");

    deanInScopeToken = fixtures.bearer(saveUserWithFaculty(Role.DEAN, faculty.getId()));
    viceDeanInScopeToken = fixtures.bearer(saveUserWithFaculty(Role.VICE_DEAN, faculty.getId()));
    deanOutOfScopeToken = fixtures.bearer(saveUserWithFaculty(Role.DEAN, otherFaculty.getId()));
    viceDeanOutOfScopeToken =
        fixtures.bearer(saveUserWithFaculty(Role.VICE_DEAN, otherFaculty.getId()));
    viceDeanNoFacultyToken = fixtures.bearerFor(Role.VICE_DEAN);

    adminToken = fixtures.bearerFor(Role.ADMIN);
    assignedLecturerToken = fixtures.bearer(assignedLecturer);
    unassignedLecturerToken = fixtures.bearerFor(Role.LECTURER);
  }

  private User saveUserWithFaculty(Role role, String facultyId) {
    User user = fixtures.user(role);
    user.setFacultyId(facultyId);
    return mongo().save(user);
  }

  private MockMultipartFile csvFile(String filename, String content) {
    return new MockMultipartFile(
        "file", filename, "text/csv", content.getBytes(StandardCharsets.UTF_8));
  }

  private MockMultipartFile xlsxFile(String filename, String csvContent) {
    byte[] xlsx = XlsxCsvConverter.fromCsv(csvContent.getBytes(StandardCharsets.UTF_8));
    return new MockMultipartFile("file", filename, ImportTemplateResponses.XLSX_MEDIA_TYPE, xlsx);
  }

  private ResultActions performImport(String token, String syllabusId, MockMultipartFile file)
      throws Exception {
    return mockMvc.perform(
        multipart("/api/v1/syllabi/{syllabusId}/chapters/import", syllabusId)
            .file(file)
            .header(HttpHeaders.AUTHORIZATION, token));
  }

  private ResultActions performGetImportTemplate(String token, String syllabusId) throws Exception {
    return mockMvc.perform(
        getAs(token, "/api/v1/syllabi/{syllabusId}/chapters/import-template", syllabusId));
  }

  @Test
  @DisplayName("Tải tệp mẫu CSV và XLSX thành công cho các vai trò hợp lệ; từ chối định dạng khác")
  void downloadImportTemplate_csvAndXlsx() throws Exception {
    MvcResult csvRes =
        performGetImportTemplate(deanInScopeToken, syllabus.getId())
            .andExpect(status().isOk())
            .andExpect(
                header()
                    .string(
                        HttpHeaders.CONTENT_DISPOSITION,
                        containsString("syllabus-chapters-template.csv")))
            .andReturn();
    assertThat(csvRes.getResponse().getContentAsString(StandardCharsets.UTF_8))
        .contains("code,title,description,cloCodes")
        .contains("CLO1;CLO2");

    performGetImportTemplate(viceDeanInScopeToken, syllabus.getId()).andExpect(status().isOk());
    performGetImportTemplate(assignedLecturerToken, syllabus.getId()).andExpect(status().isOk());

    MvcResult xlsxRes =
        mockMvc
            .perform(
                getAs(
                        adminToken,
                        "/api/v1/syllabi/{syllabusId}/chapters/import-template",
                        syllabus.getId())
                    .param("format", "xlsx"))
            .andExpect(status().isOk())
            .andExpect(
                header()
                    .string(
                        HttpHeaders.CONTENT_DISPOSITION,
                        containsString("syllabus-chapters-template.xlsx")))
            .andReturn();
    assertThat(xlsxRes.getResponse().getContentAsByteArray()).hasSizeGreaterThan(0);

    mockMvc
        .perform(
            getAs(
                    deanInScopeToken,
                    "/api/v1/syllabi/{syllabusId}/chapters/import-template",
                    syllabus.getId())
                .param("format", "xls"))
        .andExpect(status().isBadRequest());
  }

  @Test
  @DisplayName("Import chương từ CSV và upsert lại bằng XLSX giữ nguyên ID và gán CLO")
  void importChapters_csvAndXlsxUpsertFlow() throws Exception {
    String csv =
        "code,title,description,cloCodes\n"
            + "CH1,Chương 1: Tổng quan,Giới thiệu chung,CLO1\n"
            + "CH2,Chương 2: Thực hành,,\n";

    MvcResult importCsvRes =
        performImport(deanInScopeToken, syllabus.getId(), csvFile("chapters.csv", csv))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalRows").value(2))
            .andExpect(jsonPath("$.importedCount").value(2))
            .andExpect(jsonPath("$.updatedCount").value(0))
            .andExpect(jsonPath("$.warnings", hasSize(1)))
            .andExpect(jsonPath("$.chapters", hasSize(2)))
            .andReturn();

    String ch1Id = read(importCsvRes, "$.chapters[0].id");

    String xlsxUpdate =
        "code,title,description,cloCodes\n"
            + "CH1,Chương 1: Tổng quan (cập nhật),Mô tả mới,CLO1;CLO2\n"
            + "CH3,Chương 3: Đánh giá,Tổng kết,CLO2\n";

    performImport(adminToken, syllabus.getId(), xlsxFile("chapters.xlsx", xlsxUpdate))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalRows").value(2))
        .andExpect(jsonPath("$.importedCount").value(1))
        .andExpect(jsonPath("$.updatedCount").value(1))
        .andExpect(jsonPath("$.warnings", hasSize(0)))
        .andExpect(jsonPath("$.chapters", hasSize(3)))
        .andExpect(jsonPath("$.chapters[0].id").value(ch1Id))
        .andExpect(jsonPath("$.chapters[0].title").value("Chương 1: Tổng quan (cập nhật)"))
        .andExpect(jsonPath("$.chapters[0].cloIds", hasSize(2)));

    performImport(
            viceDeanInScopeToken,
            syllabus.getId(),
            csvFile(
                "ch2-update.csv",
                "code,title,description,cloCodes\nCH2,Chương 2: Thực hành (cập nhật),Mô tả 2,CLO1\n"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.updatedCount").value(1))
        .andExpect(jsonPath("$.chapters", hasSize(3)));

    performImport(
            assignedLecturerToken,
            syllabus.getId(),
            csvFile(
                "ch3-update.csv",
                "code,title,description,cloCodes\nCH3,Chương 3: Đánh giá (GV cập nhật),Tổng kết,CLO2\n"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.updatedCount").value(1))
        .andExpect(jsonPath("$.chapters", hasSize(3)));

    for (String readerToken : List.of(unassignedLecturerToken, deanOutOfScopeToken)) {
      mockMvc
          .perform(getAs(readerToken, "/api/v1/syllabi/{syllabusId}/chapters", syllabus.getId()))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$", hasSize(3)))
          .andExpect(jsonPath("$[0].clos[0].code").value("CLO1"))
          .andExpect(jsonPath("$[0].clos[1].code").value("CLO2"));
    }
  }

  @Test
  @DisplayName(
      "Phân quyền 4 vai trò: DEAN/VICE_DEAN ngoài khoa hoặc thiếu khoa và LECTURER không được phân công bị 403; POST/PUT/DELETE tạo-sửa-xóa tay bị gỡ")
  void authorizationAndRemovedManualCrudEndpoints() throws Exception {
    MockMultipartFile file = csvFile("chapters.csv", "code,title\nCH1,Chương 1\n");

    for (String unauthorizedToken :
        List.of(
            unassignedLecturerToken,
            deanOutOfScopeToken,
            viceDeanOutOfScopeToken,
            viceDeanNoFacultyToken)) {
      performImport(unauthorizedToken, syllabus.getId(), file).andExpect(status().isForbidden());
      performGetImportTemplate(unauthorizedToken, syllabus.getId())
          .andExpect(status().isForbidden());
    }

    Map<String, Object> manualReq = Map.of("code", "CH1", "title", "Chương 1");
    // Endpoint POST tạo tay đã bị gỡ; GlobalExceptionHandler bắt
    // HttpRequestMethodNotSupportedException qua Exception.class nên trả về 500.
    mockMvc
        .perform(
            postAs(
                adminToken, "/api/v1/syllabi/{syllabusId}/chapters", manualReq, syllabus.getId()))
        .andExpect(status().is5xxServerError());

    String dummyChapterId = "671dcba5f123456789abc200";
    mockMvc
        .perform(
            putAs(
                adminToken,
                "/api/v1/syllabi/{syllabusId}/chapters/{chapterId}",
                manualReq,
                syllabus.getId(),
                dummyChapterId))
        .andExpect(status().isNotFound());

    mockMvc
        .perform(
            deleteAs(
                adminToken,
                "/api/v1/syllabi/{syllabusId}/chapters/{chapterId}",
                syllabus.getId(),
                dummyChapterId))
        .andExpect(status().isNotFound());
  }

  @Test
  @DisplayName("Ca âm: từ chối .xls (400), CLO không tồn tại (422) và đề cương ARCHIVED (422)")
  void negativeImportCases() throws Exception {
    performImport(adminToken, syllabus.getId(), csvFile("chapters.xls", "code,title\nCH1,A\n"))
        .andExpect(status().isBadRequest());

    performImport(
            adminToken,
            syllabus.getId(),
            csvFile("bad-clo.csv", "code,title,cloCodes\nCH1,Chương 1,CLO99\n"))
        .andExpect(status().isUnprocessableContent());

    syllabus.setStatus(SyllabusStatus.ARCHIVED);
    mongo().save(syllabus);

    performImport(
            adminToken, syllabus.getId(), csvFile("chapters.csv", "code,title\nCH1,Chương 1\n"))
        .andExpect(status().isUnprocessableContent());
  }
}
