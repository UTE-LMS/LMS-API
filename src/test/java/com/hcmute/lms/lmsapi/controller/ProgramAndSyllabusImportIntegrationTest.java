package com.hcmute.lms.lmsapi.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hcmute.lms.lmsapi.document.Course;
import com.hcmute.lms.lmsapi.document.Faculty;
import com.hcmute.lms.lmsapi.document.Program;
import com.hcmute.lms.lmsapi.document.ProgramVersion;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.document.User;
import com.hcmute.lms.lmsapi.dto.syllabus.SyllabusStatusUpdateRequest;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.enums.SyllabusStatus;
import com.hcmute.lms.lmsapi.testsupport.IntegrationTestBase;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

@DisplayName("F02 & F03: Program & Syllabus CSV Import Workflow (/import/preview -> /import)")
class ProgramAndSyllabusImportIntegrationTest extends IntegrationTestBase {

  private Program program;
  private Course course;
  private String pmToken;
  private String adminToken;
  private String lecturerToken;

  @BeforeEach
  void setUpUsersAndFixtures() {
    Faculty faculty = fixtures.faculty();
    program = fixtures.program();
    program.setFacultyId(faculty.getId());
    program = mongo().save(program);

    course = fixtures.course();
    course.setFacultyId(faculty.getId());
    course = mongo().save(course);

    User pmUser = fixtures.user(Role.DEAN);
    pmUser.setFacultyId(faculty.getId());
    pmUser = mongo().save(pmUser);
    pmToken = fixtures.bearer(pmUser);

    adminToken = fixtures.bearerFor(Role.ADMIN);
    lecturerToken = fixtures.bearerFor(Role.LECTURER);
  }

  @Test
  @DisplayName(
      "Import CTĐT (.xlsx 2 sheet) & Import Đề cương & Import CLO-PI bởi DEAN/ADMIN -> xác nhận -> chỉ đọc GET")
  void fullImportConfirmAndReadOnlyFlow() throws Exception {
    // 1. Tải template CTĐT (.xlsx 2 sheet; LECTURER bị 403; ADMIN và DEAN được phép)
    mockMvc
        .perform(getAs(lecturerToken, "/api/v1/program-versions/import-template"))
        .andExpect(status().isForbidden());

    mockMvc
        .perform(getAs(adminToken, "/api/v1/program-versions/import-template"))
        .andExpect(status().isOk());

    mockMvc
        .perform(getAs(pmToken, "/api/v1/program-versions/import-template?format=xlsx"))
        .andExpect(status().isOk())
        .andExpect(
            header()
                .string(
                    HttpHeaders.CONTENT_DISPOSITION,
                    org.hamcrest.Matchers.containsString("program-version-template.xlsx")));

    // 2. Preview (stateless, không ghi DB) & Import CTĐT CSV (LECTURER bị 403; ADMIN/PM được phép)
    String programCsv =
        "ploCode,ploName,ploPassThreshold,piCode,piName,piWeight,piPassThreshold\n"
            + "PLO1,Kiến thức nền tảng,0.6,PI1.1,Phân tích yêu cầu,1.0,0.5\n";

    MockMultipartFile programFile =
        new MockMultipartFile(
            "file", "ctdt.csv", "text/csv", programCsv.getBytes(StandardCharsets.UTF_8));

    assertProgramImportForbidden(lecturerToken, programFile);

    mockMvc
        .perform(
            multipart("/api/v1/program-versions/import/preview")
                .file(programFile)
                .param("programId", program.getId())
                .param("version", "2026.1")
                .header(HttpHeaders.AUTHORIZATION, pmToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.programVersionId").isEmpty())
        .andExpect(jsonPath("$.ploCount").value(1))
        .andExpect(jsonPath("$.piCount").value(1))
        .andExpect(jsonPath("$.courseCount").value(0));
    assertThat(
            mongo()
                .find(
                    Query.query(Criteria.where("programId").is(new ObjectId(program.getId()))),
                    ProgramVersion.class))
        .isEmpty();

    MvcResult pvImportRes =
        mockMvc
            .perform(
                multipart("/api/v1/program-versions/import")
                    .file(programFile)
                    .param("programId", program.getId())
                    .param("version", "2026.1")
                    .header(HttpHeaders.AUTHORIZATION, pmToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ACTIVE"))
            .andExpect(jsonPath("$.ploCount").value(1))
            .andExpect(jsonPath("$.piCount").value(1))
            .andExpect(jsonPath("$.courseCount").value(0))
            .andReturn();

    String programVersionId =
        JsonPath.read(pvImportRes.getResponse().getContentAsString(), "$.programVersionId");

    // Import đè lại vào phiên bản ACTIVE vẫn hợp lệ để chỉnh sửa bằng CSV
    mockMvc
        .perform(
            multipart("/api/v1/program-versions/import")
                .file(programFile)
                .param("programId", program.getId())
                .param("version", "2026.1")
                .header(HttpHeaders.AUTHORIZATION, pmToken))
        .andExpect(status().isOk());

    // 3. Phân quyền khóa/đổi trạng thái CTĐT — LECTURER bị 403
    mockMvc
        .perform(putAs(lecturerToken, "/api/v1/program-versions/{id}/lock", null, programVersionId))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(
            putAs(
                lecturerToken,
                "/api/v1/program-versions/{id}/status",
                java.util.Map.of("status", "ARCHIVED"),
                programVersionId))
        .andExpect(status().isForbidden());

    // Phiên bản đang ACTIVE vẫn cho phép import đè (chỉ ARCHIVED mới bị khóa 422)
    mockMvc
        .perform(
            multipart("/api/v1/program-versions/import")
                .file(programFile)
                .param("programId", program.getId())
                .param("version", "2026.1")
                .header(HttpHeaders.AUTHORIZATION, pmToken))
        .andExpect(status().isOk());

    // Import khung học phần riêng vào phiên bản CTĐT (ADR 0030: file CTĐT không còn courseCodes)
    MockMultipartFile pvCoursesFile =
        new MockMultipartFile(
            "file",
            "program-courses.csv",
            "text/csv",
            ("courseCode,semester,credits,type,category,previousCourseCodes,prerequisiteCourseCodes\n"
                    + course.getCode()
                    + ",1,3,COMPULSORY,MAJOR_FOUNDATION,,\n")
                .getBytes(StandardCharsets.UTF_8));
    mockMvc
        .perform(
            multipart("/api/v1/program-versions/{id}/courses/import", programVersionId)
                .file(pvCoursesFile)
                .header(HttpHeaders.AUTHORIZATION, pmToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.importedCount").value(1));

    // 4. Đọc dữ liệu đã import qua GET API
    mockMvc
        .perform(getAs(lecturerToken, "/api/v1/program-versions/{id}/plos", programVersionId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(1)));
    mockMvc
        .perform(getAs(lecturerToken, "/api/v1/program-versions/{id}/pis", programVersionId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(1)))
        .andExpect(jsonPath("$[0].courseIds", hasSize(0)));
    mockMvc
        .perform(getAs(lecturerToken, "/api/v1/program-versions/{id}/courses", programVersionId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content", hasSize(1)))
        .andExpect(jsonPath("$.totalElements").value(1));

    // 5. Tải template Đề cương (CSV 2 phần + XLSX 2 sheet)
    mockMvc
        .perform(
            getAs(pmToken, "/api/v1/courses/{courseId}/syllabi/import-template", course.getId()))
        .andExpect(status().isOk())
        .andExpect(
            header()
                .string(
                    HttpHeaders.CONTENT_DISPOSITION,
                    org.hamcrest.Matchers.containsString("syllabus-clo-template.csv")));

    mockMvc
        .perform(
            getAs(
                pmToken,
                "/api/v1/courses/{courseId}/syllabi/import-template?format=csv&part=chapters",
                course.getId()))
        .andExpect(status().isOk())
        .andExpect(
            header()
                .string(
                    HttpHeaders.CONTENT_DISPOSITION,
                    org.hamcrest.Matchers.containsString("syllabus-chapters-template.csv")));

    mockMvc
        .perform(
            getAs(
                pmToken,
                "/api/v1/courses/{courseId}/syllabi/import-template?format=xlsx",
                course.getId()))
        .andExpect(status().isOk())
        .andExpect(
            header()
                .string(
                    HttpHeaders.CONTENT_DISPOSITION,
                    org.hamcrest.Matchers.containsString("syllabus-template.xlsx")));

    // 6. Import Đề cương CSV (2 tệp: file + chaptersFile) — LECTURER ngoài danh sách biên soạn bị
    // 403
    String syllabusCsv =
        "cloCode,cloDescription,bloomLevel,defaultPassThreshold\n"
            + "CLO1,Phân tích bài toán,3,0.5\n";
    String chaptersCsv =
        "code,title,description,cloCodes\n" + "CH1,Chương 1: Tổng quan,Giới thiệu,CLO1\n";

    MockMultipartFile syllabusFile =
        new MockMultipartFile(
            "file", "de-cuong.csv", "text/csv", syllabusCsv.getBytes(StandardCharsets.UTF_8));
    MockMultipartFile chaptersFile =
        new MockMultipartFile(
            "chaptersFile", "chuong.csv", "text/csv", chaptersCsv.getBytes(StandardCharsets.UTF_8));

    mockMvc
        .perform(
            multipart("/api/v1/courses/{courseId}/syllabi/import", course.getId())
                .file(syllabusFile)
                .file(chaptersFile)
                .param("version", "2026.1")
                .header(HttpHeaders.AUTHORIZATION, lecturerToken))
        .andExpect(status().isForbidden());

    mockMvc
        .perform(
            multipart("/api/v1/courses/{courseId}/syllabi/import/preview", course.getId())
                .file(syllabusFile)
                .file(chaptersFile)
                .param("version", "2026.1")
                .header(HttpHeaders.AUTHORIZATION, pmToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.syllabusId").isEmpty())
        .andExpect(jsonPath("$.cloCount").value(1))
        .andExpect(jsonPath("$.chapterCount").value(1));
    assertThat(
            mongo()
                .find(
                    Query.query(Criteria.where("courseId").is(new ObjectId(course.getId()))),
                    Syllabus.class))
        .isEmpty();

    MvcResult sylImportRes =
        mockMvc
            .perform(
                multipart("/api/v1/courses/{courseId}/syllabi/import", course.getId())
                    .file(syllabusFile)
                    .file(chaptersFile)
                    .param("version", "2026.1")
                    .header(HttpHeaders.AUTHORIZATION, pmToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("CONFIRMED"))
            .andExpect(jsonPath("$.cloCount").value(1))
            .andExpect(jsonPath("$.chapterCount").value(1))
            .andExpect(jsonPath("$.chapters[0].code").value("CH1"))
            .andExpect(jsonPath("$.linkCount").value(0))
            .andReturn();

    String syllabusId =
        JsonPath.read(sylImportRes.getResponse().getContentAsString(), "$.syllabusId");

    // 7. Import liên kết CLO-PI cho Phiên bản CTĐT từ template điền sẵn cloCode
    mockMvc
        .perform(
            getAs(
                pmToken,
                "/api/v1/syllabi/{id}/clo-pi-links/import-template?programVersionId="
                    + programVersionId,
                syllabusId))
        .andExpect(status().isOk())
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                .string(org.hamcrest.Matchers.containsString("CLO1")));

    MockMultipartFile linkFile =
        new MockMultipartFile(
            "file",
            "clo-pi-links.csv",
            "text/csv",
            "cloCode,piCode,linkWeight\nCLO1,PI1.1,1.0\n".getBytes(StandardCharsets.UTF_8));

    mockMvc
        .perform(
            multipart("/api/v1/syllabi/{id}/clo-pi-links/import", syllabusId)
                .file(linkFile)
                .param("programVersionId", programVersionId)
                .header(HttpHeaders.AUTHORIZATION, pmToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.linkCount").value(1));

    // Sau khi import liên kết CLO-PI, pis.courseIds tự động được điền học phần tương ứng (ADR 0030)
    mockMvc
        .perform(getAs(lecturerToken, "/api/v1/program-versions/{id}/pis", programVersionId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].courseIds[0]").value(course.getId()));

    // 8. Đọc CLO, liên kết CLO-PI, ma trận và duyệt CONFIRMED
    mockMvc
        .perform(getAs(lecturerToken, "/api/v1/syllabi/{id}/clos", syllabusId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(1)));

    mockMvc
        .perform(
            getAs(
                lecturerToken,
                "/api/v1/syllabi/{id}/clo-pi-links?programVersionId=" + programVersionId,
                syllabusId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(1)))
        .andExpect(jsonPath("$[0].piCode").value("PI1.1"));

    mockMvc
        .perform(getAs(lecturerToken, "/api/v1/syllabi/{id}", syllabusId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.courseCode").value(course.getCode()))
        .andExpect(jsonPath("$.courseName").value(course.getName()));

    mockMvc
        .perform(
            getAs(
                lecturerToken,
                "/api/v1/syllabi/{id}/clo-pi-matrix?programVersionId=" + programVersionId,
                syllabusId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.clos", hasSize(1)))
        .andExpect(jsonPath("$.pis", hasSize(1)));

    mockMvc
        .perform(
            putAs(
                pmToken,
                "/api/v1/syllabi/{id}/status",
                SyllabusStatusUpdateRequest.builder().status(SyllabusStatus.CONFIRMED).build(),
                syllabusId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CONFIRMED"));
  }

  @Test
  @DisplayName(
      "Import PLO/PI kèm trình độ năng lực & category + Import khung học phần theo học kỳ/tiên quyết")
  void importEnrichedPloPiAndProgramCoursesCurriculum() throws Exception {
    Course prereqCourse = fixtures.course();
    Course prevCourse = fixtures.course();

    // 1. Import PLO/PI có ploCapabilityLevel, ploCategory, piCapabilityLevel
    String enrichedProgramCsv =
        "ploCode,ploName,ploPassThreshold,ploCapabilityLevel,ploCategory,piCode,piName,piWeight,piPassThreshold,piCapabilityLevel\n"
            + "PLO1,Kiến thức nền tảng,0.6,4,SPECIALIZED,PI1.1,Phân tích hệ thống,1.0,0.6,4\n";
    MockMultipartFile programFile =
        new MockMultipartFile(
            "file",
            "ctdt-enriched.csv",
            "text/csv",
            enrichedProgramCsv.getBytes(StandardCharsets.UTF_8));

    MvcResult pvRes =
        mockMvc
            .perform(
                multipart("/api/v1/program-versions/import")
                    .file(programFile)
                    .param("programId", program.getId())
                    .param("version", "2026.2")
                    .param("totalCredits", "126")
                    .param("durationYears", "4.0")
                    .param("applicableCohort", "K2024")
                    .header(HttpHeaders.AUTHORIZATION, pmToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalCredits").value(126))
            .andExpect(jsonPath("$.durationYears").value(4.0))
            .andExpect(jsonPath("$.applicableCohort").value("K2024"))
            .andExpect(jsonPath("$.plos[0].capabilityLevelRaw").value(4))
            .andExpect(jsonPath("$.plos[0].category").value("SPECIALIZED"))
            .andExpect(jsonPath("$.pis[0].capabilityLevelRaw").value(4))
            .andReturn();

    String pvId = JsonPath.read(pvRes.getResponse().getContentAsString(), "$.programVersionId");

    // 2. Tải template khung học phần (LECTURER bị 403; ADMIN được phép)
    mockMvc
        .perform(
            getAs(lecturerToken, "/api/v1/program-versions/{id}/courses/import-template", pvId))
        .andExpect(status().isForbidden());

    mockMvc
        .perform(getAs(pmToken, "/api/v1/program-versions/{id}/courses/import-template", pvId))
        .andExpect(status().isOk())
        .andExpect(
            header()
                .string(
                    HttpHeaders.CONTENT_DISPOSITION,
                    org.hamcrest.Matchers.containsString("program-courses-template.csv")));

    // 3. Import khung học phần theo học kỳ, môn học trước & tiên quyết
    String coursesCsv =
        "courseCode,semester,credits,type,category,previousCourseCodes,prerequisiteCourseCodes\n"
            + prevCourse.getCode()
            + ",1,3,COMPULSORY,FOUNDATION,,\n"
            + prereqCourse.getCode()
            + ",2,3,COMPULSORY,MAJOR_FOUNDATION,,\n"
            + course.getCode()
            + ",4,4,ELECTIVE,SPECIALIZED,"
            + prevCourse.getCode()
            + ","
            + prereqCourse.getCode()
            + "\n";
    MockMultipartFile coursesFile =
        new MockMultipartFile(
            "file", "program-courses.csv", "text/csv", coursesCsv.getBytes(StandardCharsets.UTF_8));

    // LECTURER bị 403
    assertCourseImportForbidden(lecturerToken, pvId, coursesFile);

    mockMvc
        .perform(
            multipart("/api/v1/program-versions/{id}/courses/import", pvId)
                .file(coursesFile)
                .header(HttpHeaders.AUTHORIZATION, pmToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.importedCount").value(3))
        .andExpect(jsonPath("$.updatedCount").value(0))
        .andExpect(jsonPath("$.courses", hasSize(3)));

    // Kiểm tra chi tiết học phần đã cập nhật semester, type, category, previous, prerequisite
    mockMvc
        .perform(
            getAs(
                lecturerToken,
                "/api/v1/program-versions/{pvId}/courses/{courseId}",
                pvId,
                course.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.semester").value(4))
        .andExpect(jsonPath("$.credits").value(4))
        .andExpect(jsonPath("$.type").value("ELECTIVE"))
        .andExpect(jsonPath("$.category").value("SPECIALIZED"))
        .andExpect(jsonPath("$.previousCourseIds[0]").value(prevCourse.getId()))
        .andExpect(jsonPath("$.prerequisiteCourseIds[0]").value(prereqCourse.getId()));
  }

  private void assertProgramImportForbidden(String token, MockMultipartFile file) throws Exception {
    mockMvc
        .perform(
            multipart("/api/v1/program-versions/import")
                .file(file)
                .param("programId", program.getId())
                .param("version", "2026.1")
                .header(HttpHeaders.AUTHORIZATION, token))
        .andExpect(status().isForbidden());
  }

  private void assertCourseImportForbidden(String token, String pvId, MockMultipartFile file)
      throws Exception {
    mockMvc
        .perform(
            multipart("/api/v1/program-versions/{id}/courses/import", pvId)
                .file(file)
                .header(HttpHeaders.AUTHORIZATION, token))
        .andExpect(status().isForbidden());
  }
}
