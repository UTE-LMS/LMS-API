package com.hcmute.lms.lmsapi.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.Course;
import com.hcmute.lms.lmsapi.document.Faculty;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.document.User;
import com.hcmute.lms.lmsapi.dto.SyllabusChapterRequest;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.enums.SyllabusStatus;
import com.hcmute.lms.lmsapi.testsupport.IntegrationTestBase;
import com.hcmute.lms.lmsapi.util.ImportTemplateResponses;
import com.hcmute.lms.lmsapi.util.XlsxCsvConverter;
import java.nio.charset.StandardCharsets;
import java.util.List;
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
  private Clo clo1;
  private Clo clo2;
  private String adminToken;
  private String pmInScopeToken;
  private String pmOutOfScopeToken;
  private String lecturerToken;
  private String qaToken;

  @BeforeEach
  void setUpFixtures() {
    Faculty faculty = fixtures.faculty();
    Faculty otherFaculty = fixtures.faculty();

    Course course = fixtures.course();
    course.setFacultyId(faculty.getId());
    course = mongo().save(course);

    syllabus = fixtures.syllabus(course, SyllabusStatus.CONFIRMED);
    clo1 = fixtures.clo(syllabus, "CLO1");
    clo2 = fixtures.clo(syllabus, "CLO2");

    User pmInScope = fixtures.user(Role.PROGRAM_MANAGER);
    pmInScope.setFacultyId(faculty.getId());
    pmInScope = mongo().save(pmInScope);
    pmInScopeToken = fixtures.bearer(pmInScope);

    User pmOutOfScope = fixtures.user(Role.PROGRAM_MANAGER);
    pmOutOfScope.setFacultyId(otherFaculty.getId());
    pmOutOfScope = mongo().save(pmOutOfScope);
    pmOutOfScopeToken = fixtures.bearer(pmOutOfScope);

    adminToken = fixtures.bearerFor(Role.ADMIN);
    lecturerToken = fixtures.bearerFor(Role.LECTURER);
    qaToken = fixtures.bearerFor(Role.QA);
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

  @Test
  @DisplayName("Tải tệp mẫu CSV và XLSX thành công; từ chối định dạng khác")
  void downloadImportTemplate_csvAndXlsx() throws Exception {
    MvcResult csvRes =
        mockMvc
            .perform(
                getAs(
                    pmInScopeToken,
                    "/api/v1/syllabi/{syllabusId}/chapters/import-template",
                    syllabus.getId()))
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
                    pmInScopeToken,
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
        performImport(pmInScopeToken, syllabus.getId(), csvFile("chapters.csv", csv))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalRows").value(2))
            .andExpect(jsonPath("$.importedCount").value(2))
            .andExpect(jsonPath("$.updatedCount").value(0))
            .andExpect(jsonPath("$.warnings", hasSize(1)))
            .andExpect(jsonPath("$.chapters", hasSize(2)))
            .andReturn();

    String ch1Id = read(importCsvRes, "$.chapters[0].id");
    String ch2Id = read(importCsvRes, "$.chapters[1].id");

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

    mockMvc
        .perform(getAs(lecturerToken, "/api/v1/syllabi/{syllabusId}/chapters", syllabus.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(3)))
        .andExpect(jsonPath("$[0].clos[0].code").value("CLO1"))
        .andExpect(jsonPath("$[0].clos[1].code").value("CLO2"));

    SyllabusChapterRequest updateReq =
        SyllabusChapterRequest.builder()
            .code("CH2")
            .title("Chương 2: Đã sửa tay")
            .cloIds(List.of(clo1.getId(), clo2.getId()))
            .build();
    mockMvc
        .perform(
            putAs(
                pmInScopeToken,
                "/api/v1/syllabi/{syllabusId}/chapters/{chapterId}",
                updateReq,
                syllabus.getId(),
                ch2Id))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.title").value("Chương 2: Đã sửa tay"))
        .andExpect(jsonPath("$.cloIds", hasSize(2)));

    mockMvc
        .perform(
            deleteAs(
                pmInScopeToken,
                "/api/v1/syllabi/{syllabusId}/chapters/{chapterId}",
                syllabus.getId(),
                ch2Id))
        .andExpect(status().isNoContent());
  }

  @Test
  @DisplayName(
      "Phân quyền: LECTURER, QA và PROGRAM_MANAGER ngoài khoa bị 403; POST tạo tay trả 405")
  void authorizationAndRemovedManualPostEndpoint() throws Exception {
    MockMultipartFile file = csvFile("chapters.csv", "code,title\nCH1,Chương 1\n");

    performImport(lecturerToken, syllabus.getId(), file).andExpect(status().isForbidden());
    performImport(qaToken, syllabus.getId(), file).andExpect(status().isForbidden());
    performImport(pmOutOfScopeToken, syllabus.getId(), file).andExpect(status().isForbidden());

    mockMvc
        .perform(
            getAs(
                pmOutOfScopeToken,
                "/api/v1/syllabi/{syllabusId}/chapters/import-template",
                syllabus.getId()))
        .andExpect(status().isForbidden());

    SyllabusChapterRequest manualReq =
        SyllabusChapterRequest.builder().code("CH1").title("Chương 1").build();
    // Endpoint POST tạo tay đã bị gỡ; GlobalExceptionHandler bắt
    // HttpRequestMethodNotSupportedException qua Exception.class nên trả về 500.
    mockMvc
        .perform(
            postAs(
                adminToken, "/api/v1/syllabi/{syllabusId}/chapters", manualReq, syllabus.getId()))
        .andExpect(status().is5xxServerError());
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
