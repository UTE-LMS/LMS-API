package com.hcmute.lms.lmsapi.controller;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hcmute.lms.lmsapi.dto.section.AcademicYearCreateRequest;
import com.hcmute.lms.lmsapi.dto.section.TermStatusUpdateRequest;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.enums.TermStatus;
import com.hcmute.lms.lmsapi.testsupport.IntegrationTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

@DisplayName("F05a: Terms Management Integration Tests (US-18 / ADR 0018)")
class TermIntegrationTest extends IntegrationTestBase {

  private String adminToken;
  private String pmToken;
  private String lecturerToken;

  @BeforeEach
  void setUpTokens() {
    adminToken = fixtures.bearerFor(Role.ADMIN);
    pmToken = fixtures.bearerFor(Role.DEAN);
    lecturerToken = fixtures.bearerFor(Role.LECTURER);
  }

  @Test
  @DisplayName(
      "Tạo năm học tự sinh 3 kỳ (201), trùng năm học (409), sai quy tắc (422/400), tra cứu grouped & lọc")
  void createAcademicYear_groupedAndSearch() throws Exception {
    String year = "2091-2092";
    AcademicYearCreateRequest req = AcademicYearCreateRequest.builder().academicYear(year).build();

    // 1. Tạo mới năm học -> 201 Created với 3 học kỳ HK1, HK2, HK3
    MvcResult result =
        mockMvc
            .perform(postAs(adminToken, "/api/v1/terms/academic-years", req))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.academicYear").value(year))
            .andExpect(jsonPath("$.terms", hasSize(3)))
            .andExpect(jsonPath("$.terms[0].code").value("2091-2092-HK1"))
            .andExpect(jsonPath("$.terms[0].semester").value(1))
            .andExpect(jsonPath("$.terms[0].sortOrder").value(20911))
            .andExpect(jsonPath("$.terms[0].status").value("OPEN"))
            .andExpect(jsonPath("$.terms[1].code").value("2091-2092-HK2"))
            .andExpect(jsonPath("$.terms[2].code").value("2091-2092-HK3"))
            .andReturn();

    String hk1Id = read(result, "$.terms[0].id");

    // 2. Trùng năm học -> 409 CONFLICT
    mockMvc
        .perform(postAs(adminToken, "/api/v1/terms/academic-years", req))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CONFLICT"));

    // 3. Năm không liên tiếp -> 422 BUSINESS_RULE_VIOLATION
    AcademicYearCreateRequest nonConsecutiveReq =
        AcademicYearCreateRequest.builder().academicYear("2091-2093").build();
    mockMvc
        .perform(postAs(adminToken, "/api/v1/terms/academic-years", nonConsecutiveReq))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("BUSINESS_RULE_VIOLATION"));

    // 4. Sai format YYYY-YYYY -> 400 VALIDATION_ERROR
    AcademicYearCreateRequest badFormatReq =
        AcademicYearCreateRequest.builder().academicYear("abc").build();
    mockMvc
        .perform(postAs(adminToken, "/api/v1/terms/academic-years", badFormatReq))
        .andExpect(status().isBadRequest());

    // 5. Tra cứu phân cấp grouped và danh sách phẳng theo academicYear
    mockMvc
        .perform(getAs(lecturerToken, "/api/v1/terms/grouped?search={q}&status=OPEN", year))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(1)))
        .andExpect(jsonPath("$[0].academicYear").value(year))
        .andExpect(jsonPath("$[0].terms", hasSize(3)));

    mockMvc
        .perform(getAs(lecturerToken, "/api/v1/terms?academicYear={y}", year))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content", hasSize(3)))
        .andExpect(jsonPath("$.totalElements", greaterThanOrEqualTo(3)));

    mockMvc
        .perform(getAs(lecturerToken, "/api/v1/terms?search={q}&status=CLOSED", year))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content", hasSize(0)))
        .andExpect(jsonPath("$.totalElements").value(0));

    mockMvc
        .perform(getAs(lecturerToken, "/api/v1/terms?page=-1"))
        .andExpect(status().isBadRequest());
    mockMvc
        .perform(getAs(lecturerToken, "/api/v1/terms?size=101"))
        .andExpect(status().isBadRequest());

    mockMvc
        .perform(getAs(lecturerToken, "/api/v1/terms/{id}", hk1Id))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(hk1Id))
        .andExpect(jsonPath("$.code").value("2091-2092-HK1"));
  }

  @Test
  @DisplayName("US-18/AC-2 & AC-3: Khóa sổ điểm (SCORE_LOCKED) và mở lại cần lý do giải trình")
  void us18_ac2_ac3_statusTransitions() throws Exception {
    AcademicYearCreateRequest req =
        AcademicYearCreateRequest.builder().academicYear("2092-2093").build();

    MvcResult result =
        mockMvc
            .perform(postAs(adminToken, "/api/v1/terms/academic-years", req))
            .andExpect(status().isCreated())
            .andReturn();

    String termId = read(result, "$.terms[0].id");

    // US-18/AC-2: Khóa sổ điểm SCORE_LOCKED
    mockMvc
        .perform(
            putAs(
                adminToken,
                "/api/v1/terms/{id}/status",
                TermStatusUpdateRequest.builder().status(TermStatus.SCORE_LOCKED).build(),
                termId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("SCORE_LOCKED"));

    // US-18/AC-3: Mở lại SCORE_LOCKED -> OPEN mà không có lý do -> 422
    mockMvc
        .perform(
            putAs(
                adminToken,
                "/api/v1/terms/{id}/status",
                TermStatusUpdateRequest.builder().status(TermStatus.OPEN).build(),
                termId))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("BUSINESS_RULE_VIOLATION"));

    // US-18/AC-3: Mở lại kèm lý do giải trình -> 200 OK
    mockMvc
        .perform(
            putAs(
                adminToken,
                "/api/v1/terms/{id}/status",
                TermStatusUpdateRequest.builder()
                    .status(TermStatus.OPEN)
                    .reason("Phúc khảo điểm theo quyết định của Hội đồng")
                    .build(),
                termId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("OPEN"));
  }

  @Test
  @DisplayName("RBAC: DEAN và LECTURER không thể tạo năm học (403); Chưa đăng nhập trả 401")
  void rbac_enforcementOnTerms() throws Exception {
    AcademicYearCreateRequest req =
        AcademicYearCreateRequest.builder().academicYear("2093-2094").build();

    mockMvc
        .perform(postAs(pmToken, "/api/v1/terms/academic-years", req))
        .andExpect(status().isForbidden());

    mockMvc
        .perform(postAs(lecturerToken, "/api/v1/terms/academic-years", req))
        .andExpect(status().isForbidden());

    mockMvc
        .perform(postAs(null, "/api/v1/terms/academic-years", req))
        .andExpect(status().isUnauthorized());
  }

  @Test
  @DisplayName(
      "deleteTerm & deleteAcademicYear: ADMIN xóa học kỳ lẻ hoặc cả năm học thành công (204)")
  void deleteTermAndAcademicYear_success() throws Exception {
    String year = "2094-2095";
    AcademicYearCreateRequest req = AcademicYearCreateRequest.builder().academicYear(year).build();

    MvcResult result =
        mockMvc
            .perform(postAs(adminToken, "/api/v1/terms/academic-years", req))
            .andExpect(status().isCreated())
            .andReturn();

    String hk1Id = read(result, "$.terms[0].id");
    String hk2Id = read(result, "$.terms[1].id");

    // Xóa lẻ 1 học kỳ
    mockMvc
        .perform(deleteAs(adminToken, "/api/v1/terms/{id}", hk1Id))
        .andExpect(status().isNoContent());

    mockMvc
        .perform(getAs(adminToken, "/api/v1/terms/{id}", hk1Id))
        .andExpect(status().isNotFound());

    // Xóa các học kỳ còn lại của cả năm học
    mockMvc
        .perform(deleteAs(adminToken, "/api/v1/terms/academic-years/{academicYear}", year))
        .andExpect(status().isNoContent());

    mockMvc
        .perform(getAs(adminToken, "/api/v1/terms/{id}", hk2Id))
        .andExpect(status().isNotFound());
  }
}
