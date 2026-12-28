package com.hcmute.lms.lmsapi.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreSummaryResponse;
import com.hcmute.lms.lmsapi.enums.AccessType;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.exception.GlobalExceptionHandler;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.service.AssessmentImportService;
import com.hcmute.lms.lmsapi.service.AssessmentService;
import com.hcmute.lms.lmsapi.service.ScopeAuthorizationService;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.MethodValidationPostProcessor;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

@ExtendWith(SpringExtension.class)
@WebAppConfiguration
@ContextConfiguration(classes = AssessmentScoreSummaryControllerTest.TestConfig.class)
@DisplayName("AssessmentController: GET .../scores/summary (phân quyền 403, 404, 400, 200)")
class AssessmentScoreSummaryControllerTest {

  private static final String SECTION_ID = "671dcba5f123456789abc101";
  private static final String ASSESSMENT_ID = "671dcba5f123456789abc102";

  @Autowired private WebApplicationContext context;
  @Autowired private AssessmentService assessmentService;
  @Autowired private ScopeAuthorizationService scopeAuthorizationService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    reset(assessmentService, scopeAuthorizationService);
    SecurityContextHolder.clearContext();
    mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
  }

  @AfterEach
  void tearDown() {
    SecurityContextHolder.clearContext();
  }

  @Test
  @DisplayName(
      "GET /api/v1/assessments/{id}/scores/summary: có quyền READ -> 200 OK và JSON đúng cấu trúc")
  void getAssessmentScoreSummary_authorized_returns200() throws Exception {
    authenticate(Role.LECTURER);
    when(scopeAuthorizationService.canAccessAssessment(
            any(), eq(ASSESSMENT_ID), eq(AccessType.READ)))
        .thenReturn(true);
    when(assessmentService.getAssessmentScoreSummary(ASSESSMENT_ID)).thenReturn(sampleSummary());

    mockMvc
        .perform(get("/api/v1/assessments/{id}/scores/summary", ASSESSMENT_ID))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.assessmentId").value(ASSESSMENT_ID))
        .andExpect(jsonPath("$.passFail.enrolled").value(5))
        .andExpect(jsonPath("$.passFail.passed").value(3))
        .andExpect(jsonPath("$.passFail.insufficientData").value(1))
        .andExpect(jsonPath("$.scoreDistribution.maxTotalScore").value(10.0))
        .andExpect(jsonPath("$.scoreDistribution.scoredCount").value(4));

    verify(assessmentService).getAssessmentScoreSummary(ASSESSMENT_ID);
  }

  @Test
  @DisplayName("GET /api/v1/assessments/{id}/scores/summary: ngoài phạm vi quyền -> 403 Forbidden")
  void getAssessmentScoreSummary_forbidden_returns403() throws Exception {
    authenticate(Role.LECTURER);
    when(scopeAuthorizationService.canAccessAssessment(
            any(), eq(ASSESSMENT_ID), eq(AccessType.READ)))
        .thenReturn(false);

    mockMvc
        .perform(get("/api/v1/assessments/{id}/scores/summary", ASSESSMENT_ID))
        .andExpect(status().isForbidden());

    verifyNoInteractions(assessmentService);
  }

  @Test
  @DisplayName("GET /api/v1/assessments/{id}/scores/summary: không tồn tại -> 404 Not Found")
  void getAssessmentScoreSummary_notFound_returns404() throws Exception {
    authenticate(Role.ADMIN);
    when(scopeAuthorizationService.canAccessAssessment(
            any(), eq(ASSESSMENT_ID), eq(AccessType.READ)))
        .thenReturn(true);
    when(assessmentService.getAssessmentScoreSummary(ASSESSMENT_ID))
        .thenThrow(new ResourceNotFoundException("Bài đánh giá không tồn tại"));

    mockMvc
        .perform(get("/api/v1/assessments/{id}/scores/summary", ASSESSMENT_ID))
        .andExpect(status().isNotFound());
  }

  @Test
  @DisplayName(
      "GET /api/v1/sections/{sectionId}/assessments/{assessmentId}/scores/summary: 200, 403 và 404")
  void getSectionAssessmentScoreSummary_handles200And403And404() throws Exception {
    authenticate(Role.DEAN);
    when(scopeAuthorizationService.canAccessSection(any(), eq(SECTION_ID), eq(AccessType.READ)))
        .thenReturn(true);
    when(assessmentService.getSectionAssessmentScoreSummary(SECTION_ID, ASSESSMENT_ID))
        .thenReturn(sampleSummary());

    mockMvc
        .perform(
            get(
                "/api/v1/sections/{sectionId}/assessments/{assessmentId}/scores/summary",
                SECTION_ID,
                ASSESSMENT_ID))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.sectionId").value(SECTION_ID));

    authenticate(Role.VICE_DEAN);
    when(scopeAuthorizationService.canAccessSection(any(), eq(SECTION_ID), eq(AccessType.READ)))
        .thenReturn(false);
    mockMvc
        .perform(
            get(
                "/api/v1/sections/{sectionId}/assessments/{assessmentId}/scores/summary",
                SECTION_ID,
                ASSESSMENT_ID))
        .andExpect(status().isForbidden());

    authenticate(Role.ADMIN);
    when(scopeAuthorizationService.canAccessSection(any(), eq(SECTION_ID), eq(AccessType.READ)))
        .thenReturn(true);
    when(assessmentService.getSectionAssessmentScoreSummary(SECTION_ID, ASSESSMENT_ID))
        .thenThrow(new ResourceNotFoundException("Không tìm thấy bài đánh giá trong lớp"));
    mockMvc
        .perform(
            get(
                "/api/v1/sections/{sectionId}/assessments/{assessmentId}/scores/summary",
                SECTION_ID,
                ASSESSMENT_ID))
        .andExpect(status().isNotFound());
  }

  @Test
  @DisplayName(
      "GET /api/v1/assessments/{id}/scores/summary: ID sai định dạng ObjectId -> 400 Bad Request")
  void getAssessmentScoreSummary_invalidObjectId_returns400() throws Exception {
    authenticate(Role.ADMIN);
    when(scopeAuthorizationService.canAccessAssessment(any(), eq("not-an-id"), eq(AccessType.READ)))
        .thenReturn(true);

    mockMvc
        .perform(get("/api/v1/assessments/{id}/scores/summary", "not-an-id"))
        .andExpect(status().isBadRequest());

    verifyNoInteractions(assessmentService);
  }

  private void authenticate(Role role) {
    UserPrincipal principal =
        UserPrincipal.builder()
            .id("671dcba5f123456789abc001")
            .username("test-user")
            .roles(List.of(role))
            .build();
    UsernamePasswordAuthenticationToken token =
        new UsernamePasswordAuthenticationToken(
            principal, "N/A", List.of(new SimpleGrantedAuthority("ROLE_" + role.name())));
    SecurityContextHolder.getContext().setAuthentication(token);
  }

  private AssessmentScoreSummaryResponse sampleSummary() {
    return AssessmentScoreSummaryResponse.builder()
        .assessmentId(ASSESSMENT_ID)
        .sectionId(SECTION_ID)
        .passFail(
            AssessmentScoreSummaryResponse.PassFailSummary.builder()
                .enrolled(5)
                .evaluated(4)
                .passed(3)
                .failed(1)
                .insufficientData(1)
                .passRate(0.75)
                .passRateOfEnrolled(0.6)
                .byClo(List.of())
                .build())
        .scoreDistribution(
            AssessmentScoreSummaryResponse.ScoreDistributionSummary.builder()
                .maxTotalScore(10.0)
                .scoredCount(4)
                .unscoredCount(1)
                .mean(7.25)
                .min(5.0)
                .max(9.5)
                .buckets(List.of())
                .build())
        .build();
  }

  @Configuration
  @EnableWebMvc
  @EnableMethodSecurity
  static class TestConfig {

    @Bean
    AssessmentService assessmentService() {
      return Mockito.mock(AssessmentService.class);
    }

    @Bean
    AssessmentImportService assessmentImportService() {
      return Mockito.mock(AssessmentImportService.class);
    }

    @Bean(name = "scopeAuthorizationService")
    ScopeAuthorizationService scopeAuthorizationService() {
      return Mockito.mock(ScopeAuthorizationService.class);
    }

    @Bean
    AssessmentController assessmentController(
        AssessmentService assessmentService, AssessmentImportService assessmentImportService) {
      return new AssessmentController(assessmentService, assessmentImportService);
    }

    @Bean
    GlobalExceptionHandler globalExceptionHandler() {
      return new GlobalExceptionHandler();
    }

    @Bean
    static MethodValidationPostProcessor methodValidationPostProcessor() {
      return new MethodValidationPostProcessor();
    }
  }
}
