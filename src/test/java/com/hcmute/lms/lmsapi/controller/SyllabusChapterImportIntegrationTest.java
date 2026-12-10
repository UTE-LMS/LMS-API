package com.hcmute.lms.lmsapi.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.Course;
import com.hcmute.lms.lmsapi.document.Faculty;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.document.User;
import com.hcmute.lms.lmsapi.enums.AssessmentScope;
import com.hcmute.lms.lmsapi.enums.AssessmentStatus;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.enums.SyllabusStatus;
import com.hcmute.lms.lmsapi.testsupport.IntegrationTestBase;
import com.hcmute.lms.lmsapi.util.ImportTemplateResponses;
import com.hcmute.lms.lmsapi.util.XlsxCsvConverter;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

@DisplayName("F03: Unified Syllabus (CLOs + Chapters) Import Integration")
class SyllabusChapterImportIntegrationTest extends IntegrationTestBase {

  private Course course;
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

    course = fixtures.course();
    course.setFacultyId(faculty.getId());
    course.setAssignedLecturerIds(List.of(assignedLecturer.getId()));
    course = mongo().save(course);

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

  private MockMultipartFile csvPart(String partName, String filename, String content) {
    return new MockMultipartFile(
        partName, filename, "text/csv", content.getBytes(StandardCharsets.UTF_8));
  }

  private MockMultipartFile xlsxFile(String filename, Map<String, String> sheets) {
    Map<String, byte[]> bytesMap = new LinkedHashMap<>();
    sheets.forEach((k, v) -> bytesMap.put(k, v.getBytes(StandardCharsets.UTF_8)));
    return new MockMultipartFile(
        "file",
        filename,
        ImportTemplateResponses.XLSX_MEDIA_TYPE,
        XlsxCsvConverter.fromMultiSheetCsv(bytesMap));
  }

  private ResultActions performSyllabusImport(
      String token, String version, MockMultipartFile file, MockMultipartFile chaptersFile)
      throws Exception {
    var req = multipart("/api/v1/courses/{courseId}/syllabi/import", course.getId());
    req.file(file);
    if (chaptersFile != null) {
      req.file(chaptersFile);
    }
    return mockMvc.perform(req.param("version", version).header(HttpHeaders.AUTHORIZATION, token));
  }

  @Test
  @DisplayName("Tải template Excel 2 sheet và CSV 2 phần (clos/chapters); sai tham số -> 400")
  void downloadUnifiedTemplates() throws Exception {
    MvcResult xlsxRes =
        mockMvc
            .perform(
                getAs(
                    deanInScopeToken,
                    "/api/v1/courses/{courseId}/syllabi/import-template?format=xlsx",
                    course.getId()))
            .andExpect(status().isOk())
            .andExpect(
                header()
                    .string(
                        HttpHeaders.CONTENT_DISPOSITION, containsString("syllabus-template.xlsx")))
            .andReturn();
    assertThat(XlsxCsvConverter.getSheetNames(xlsxRes.getResponse().getContentAsByteArray()))
        .containsExactly("CLOs", "Chapters");

    MvcResult csvClosRes =
        mockMvc
            .perform(
                getAs(
                    assignedLecturerToken,
                    "/api/v1/courses/{courseId}/syllabi/import-template?format=csv&part=clos",
                    course.getId()))
            .andExpect(status().isOk())
            .andExpect(
                header()
                    .string(
                        HttpHeaders.CONTENT_DISPOSITION,
                        containsString("syllabus-clo-template.csv")))
            .andReturn();
    assertThat(csvClosRes.getResponse().getContentAsString(StandardCharsets.UTF_8))
        .contains("cloCode,cloDescription,bloomLevel,defaultPassThreshold");

    MvcResult csvChaptersRes =
        mockMvc
            .perform(
                getAs(
                    viceDeanInScopeToken,
                    "/api/v1/courses/{courseId}/syllabi/import-template?format=csv&part=chapters",
                    course.getId()))
            .andExpect(status().isOk())
            .andExpect(
                header()
                    .string(
                        HttpHeaders.CONTENT_DISPOSITION,
                        containsString("syllabus-chapters-template.csv")))
            .andReturn();
    assertThat(csvChaptersRes.getResponse().getContentAsString(StandardCharsets.UTF_8))
        .contains("code,title,description,cloCodes");

    mockMvc
        .perform(
            getAs(
                adminToken,
                "/api/v1/courses/{courseId}/syllabi/import-template?format=csv&part=invalid",
                course.getId()))
        .andExpect(status().isBadRequest());
  }

  @Test
  @DisplayName(
      "Import gộp Excel 2 sheet -> re-import CSV 2 tệp giữ ID chương -> chặn xóa chương đang gắn bài đánh giá")
  void unifiedImport_xlsxThenCsvReimportAndAssessmentGuard() throws Exception {
    MockMultipartFile xlsx =
        xlsxFile(
            "syllabus.xlsx",
            Map.of(
                "CLOs",
                "cloCode,cloDescription,bloomLevel,defaultPassThreshold\n"
                    + "CLO1,Khái niệm,2,0.6\n"
                    + "CLO2,Thực hành,3,0.6\n",
                "Chapters",
                "code,title,description,cloCodes\n"
                    + "CH1,Chương 1,Tổng quan,CLO1\n"
                    + "CH2,Chương 2,Ứng dụng,CLO1;CLO2\n"));

    MvcResult firstRes =
        performSyllabusImport(deanInScopeToken, "2026.1", xlsx, null)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.cloCount").value(2))
            .andExpect(jsonPath("$.chapterCount").value(2))
            .andExpect(jsonPath("$.chapters", hasSize(2)))
            .andReturn();

    String syllabusId = read(firstRes, "$.syllabusId");
    String ch1Id = read(firstRes, "$.chapters[0].id");

    // Re-import bằng 2 tệp CSV: giữ CH1, bỏ CH2 (chưa gắn assessment), thêm CH3
    MockMultipartFile closCsv =
        csvPart(
            "file",
            "clos.csv",
            "cloCode,cloDescription,bloomLevel,defaultPassThreshold\n"
                + "CLO1,Khái niệm cập nhật,2,0.6\n"
                + "CLO2,Thực hành cập nhật,4,0.7\n");
    MockMultipartFile chaptersCsv =
        csvPart(
            "chaptersFile",
            "chapters.csv",
            "code,title,description,cloCodes\n"
                + "CH1,Chương 1 mới,Mô tả mới,CLO1\n"
                + "CH3,Chương 3,Mở rộng,CLO2\n");

    performSyllabusImport(assignedLecturerToken, "2026.1", closCsv, chaptersCsv)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.chapterCount").value(2))
        .andExpect(jsonPath("$.chapters[0].id").value(ch1Id))
        .andExpect(jsonPath("$.chapters[0].title").value("Chương 1 mới"))
        .andExpect(jsonPath("$.chapters[1].code").value("CH3"));

    for (String readerToken : List.of(unassignedLecturerToken, deanOutOfScopeToken)) {
      mockMvc
          .perform(getAs(readerToken, "/api/v1/syllabi/{syllabusId}/chapters", syllabusId))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$", hasSize(2)))
          .andExpect(jsonPath("$[0].clos[0].code").value("CLO1"))
          .andExpect(jsonPath("$[1].clos[0].code").value("CLO2"));
    }

    // Gắn CH1 vào 1 bài đánh giá rồi re-import bỏ CH1 -> 422
    mongo()
        .save(
            Assessment.builder()
                .syllabusId(syllabusId)
                .code("GK1")
                .name("Giữa kỳ")
                .scope(AssessmentScope.SYLLABUS_TEMPLATE)
                .status(AssessmentStatus.DRAFT)
                .chapterIds(List.of(ch1Id))
                .build());

    MockMultipartFile dropCh1Chapters =
        csvPart(
            "chaptersFile",
            "chapters-drop.csv",
            "code,title,description,cloCodes\nCH3,Chương 3,Mở rộng,CLO1;CLO2\n");
    performSyllabusImport(adminToken, "2026.1", closCsv, dropCh1Chapters)
        .andExpect(status().isUnprocessableContent());
  }

  @Test
  @DisplayName(
      "Phân quyền 4 vai trò và xác nhận đã gỡ 2 endpoint import chương lẻ (/chapters/import*)")
  void authorizationAndRemovedStandaloneChapterImportEndpoints() throws Exception {
    MockMultipartFile closCsv =
        csvPart("file", "clos.csv", "cloCode,bloomLevel,defaultPassThreshold\nCLO1,2,0.6\n");
    MockMultipartFile chaptersCsv =
        csvPart("chaptersFile", "chapters.csv", "code,title,cloCodes\nCH1,Chương 1,CLO1\n");

    for (String unauthorized :
        List.of(
            unassignedLecturerToken,
            deanOutOfScopeToken,
            viceDeanOutOfScopeToken,
            viceDeanNoFacultyToken)) {
      performSyllabusImport(unauthorized, "2026.9", closCsv, chaptersCsv)
          .andExpect(status().isForbidden());
      mockMvc
          .perform(
              getAs(
                  unauthorized,
                  "/api/v1/courses/{courseId}/syllabi/import-template",
                  course.getId()))
          .andExpect(status().isForbidden());
    }

    Syllabus existing = mongo().save(fixtures.syllabus(course, SyllabusStatus.CONFIRMED));
    mockMvc
        .perform(
            getAs(
                adminToken,
                "/api/v1/syllabi/{syllabusId}/chapters/import-template",
                existing.getId()))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(
            multipart("/api/v1/syllabi/{syllabusId}/chapters/import", existing.getId())
                .file(csvPart("file", "chapters.csv", "code,title,cloCodes\nCH1,Ch 1,CLO1\n"))
                .header(HttpHeaders.AUTHORIZATION, adminToken))
        .andExpect(status().isNotFound());
  }

  @Test
  @DisplayName(
      "Ca âm: .xls (400), Excel 1 sheet (422), CSV thiếu chaptersFile (422), thiếu gán CLO 2 chiều (422)")
  void negativeUnifiedImportCases() throws Exception {
    MockMultipartFile legacyXls = csvPart("file", "syllabus.xls", "a,b\n");
    performSyllabusImport(adminToken, "2026.1", legacyXls, null).andExpect(status().isBadRequest());

    MockMultipartFile oneSheetXlsx =
        xlsxFile(
            "one-sheet.xlsx",
            Map.of("CLOs", "cloCode,bloomLevel,defaultPassThreshold\nCLO1,2,0.6\n"));
    performSyllabusImport(adminToken, "2026.1", oneSheetXlsx, null)
        .andExpect(status().isUnprocessableContent());

    MockMultipartFile closCsv =
        csvPart(
            "file",
            "clos.csv",
            "cloCode,bloomLevel,defaultPassThreshold\nCLO1,2,0.6\nCLO2,3,0.6\n");
    performSyllabusImport(adminToken, "2026.1", closCsv, null)
        .andExpect(status().isUnprocessableContent());

    MockMultipartFile chapterMissingClo =
        csvPart("chaptersFile", "chapters.csv", "code,title,cloCodes\nCH1,Chương 1,\n");
    performSyllabusImport(adminToken, "2026.1", closCsv, chapterMissingClo)
        .andExpect(status().isUnprocessableContent());

    MockMultipartFile unassignedClo2 =
        csvPart("chaptersFile", "chapters.csv", "code,title,cloCodes\nCH1,Chương 1,CLO1\n");
    performSyllabusImport(adminToken, "2026.1", closCsv, unassignedClo2)
        .andExpect(status().isUnprocessableContent());
  }
}
