package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.Faculty;
import com.hcmute.lms.lmsapi.document.User;
import com.hcmute.lms.lmsapi.dto.auth.CreateUserRequest;
import com.hcmute.lms.lmsapi.dto.auth.UpdateUserRequest;
import com.hcmute.lms.lmsapi.dto.auth.UpdateUserStatusRequest;
import com.hcmute.lms.lmsapi.dto.auth.UserResponse;
import com.hcmute.lms.lmsapi.dto.common.CsvImportResultResponse;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.enums.UserStatus;
import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ErrorCode;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.mapper.UserMapper;
import com.hcmute.lms.lmsapi.repository.FacultyRepository;
import com.hcmute.lms.lmsapi.repository.UserRepository;
import com.hcmute.lms.lmsapi.validator.PasswordPolicyValidator;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
@DisplayName("UserServiceImpl Unit Tests (F01 / US-02)")
class UserServiceImplTest {

  @Mock private UserRepository userRepository;

  @Mock private FacultyRepository facultyRepository;

  @Mock private UserMapper userMapper;

  @Mock private PasswordEncoder passwordEncoder;

  @Spy private PasswordPolicyValidator passwordPolicyValidator = new PasswordPolicyValidator();

  private UserServiceImpl userService;

  private static final String ADMIN_ID = "671dcba5f123456789abcd01";
  private static final String TARGET_USER_ID = "671dcba5f123456789abcd02";
  private static final String OTHER_ADMIN_ID = "671dcba5f123456789abcd03";
  private static final String FACULTY_ID = "671dcba5f123456789abcd10";
  private static final String OTHER_FACULTY_ID = "671dcba5f123456789abcd11";

  private Faculty sampleFaculty;
  private User sampleTargetUser;
  private UserResponse sampleUserResponse;

  @BeforeEach
  void setUp() {
    UserImportHelper userImportHelper =
        new UserImportHelper(
            userRepository, facultyRepository, passwordEncoder, passwordPolicyValidator);
    userService =
        new UserServiceImpl(
            userRepository,
            facultyRepository,
            userMapper,
            passwordEncoder,
            passwordPolicyValidator,
            userImportHelper);

    sampleFaculty =
        Faculty.builder().id(FACULTY_ID).code("FIT").name("Khoa CNTT").isActive(true).build();

    sampleTargetUser =
        User.builder()
            .id(TARGET_USER_ID)
            .username("target_user")
            .email("target@hcmute.edu.vn")
            .fullName("Target User")
            .facultyId(FACULTY_ID)
            .status(UserStatus.ACTIVE)
            .tokenVersion(0L)
            .roles(List.of(Role.LECTURER))
            .createdAt(Instant.now())
            .updatedAt(Instant.now())
            .build();

    sampleUserResponse =
        UserResponse.builder()
            .id(TARGET_USER_ID)
            .username("target_user")
            .email("target@hcmute.edu.vn")
            .fullName("Target User")
            .status(UserStatus.ACTIVE)
            .build();
  }

  @Nested
  @DisplayName("Create User Tests (POST /api/v1/users)")
  class CreateUserTests {

    @Test
    @DisplayName("Should successfully create user when all validations pass")
    void shouldCreateUserSuccessfully() {
      CreateUserRequest request =
          CreateUserRequest.builder()
              .username("NEW_USER ")
              .email(" NEW_USER@HCMUTE.EDU.VN ")
              .password("ValidPassword123!")
              .fullName("New User")
              .facultyId(FACULTY_ID)
              .roles(List.of(Role.LECTURER))
              .build();

      when(userRepository.existsByUsername("new_user")).thenReturn(false);
      when(userRepository.existsByEmail("new_user@hcmute.edu.vn")).thenReturn(false);
      when(facultyRepository.findById(FACULTY_ID)).thenReturn(Optional.of(sampleFaculty));
      when(passwordEncoder.encode("ValidPassword123!")).thenReturn("hashed_password");

      when(userRepository.save(any(User.class)))
          .thenAnswer(
              invocation -> {
                User saved = invocation.getArgument(0);
                saved.setId(TARGET_USER_ID);
                return saved;
              });

      when(userMapper.toResponse(any(User.class), any())).thenReturn(sampleUserResponse);

      UserResponse response = userService.createUser(request);

      assertThat(response).isNotNull();
      ArgumentCaptor<User> savedCaptor = ArgumentCaptor.forClass(User.class);
      verify(passwordEncoder).encode("ValidPassword123!");
      verify(userRepository).save(savedCaptor.capture());
      assertThat(savedCaptor.getValue().getFacultyId()).isEqualTo(FACULTY_ID);
    }

    @Test
    @DisplayName("Should allow creating ADMIN user without facultyId")
    void shouldAllowCreatingAdminWithoutFaculty() {
      CreateUserRequest request =
          CreateUserRequest.builder()
              .username("admin_no_faculty")
              .email("admin_nf@hcmute.edu.vn")
              .password("ValidPassword123!")
              .fullName("Admin User")
              .roles(List.of(Role.ADMIN))
              .build();

      when(userRepository.existsByUsername("admin_no_faculty")).thenReturn(false);
      when(userRepository.existsByEmail("admin_nf@hcmute.edu.vn")).thenReturn(false);
      when(passwordEncoder.encode("ValidPassword123!")).thenReturn("hashed_password");
      when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
      when(userMapper.toResponse(any(User.class), any())).thenReturn(sampleUserResponse);

      userService.createUser(request);

      ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
      verify(userRepository).save(captor.capture());
      assertThat(captor.getValue().getFacultyId()).isNull();
    }

    @Test
    @DisplayName("Should reject DEAN/VICE_DEAN/LECTURER creation when facultyId is missing")
    void shouldRejectFacultyScopedRoleWithoutFacultyId() {
      for (Role role : List.of(Role.DEAN, Role.VICE_DEAN, Role.LECTURER)) {
        String uname = "u_" + role.name().toLowerCase();
        CreateUserRequest request =
            CreateUserRequest.builder()
                .username(uname)
                .email(uname + "@hcmute.edu.vn")
                .password("ValidPassword123!")
                .fullName("User " + role)
                .roles(List.of(role))
                .build();

        when(userRepository.existsByUsername(uname)).thenReturn(false);
        when(userRepository.existsByEmail(uname + "@hcmute.edu.vn")).thenReturn(false);

        assertThatThrownBy(() -> userService.createUser(request))
            .isInstanceOf(BusinessRuleViolationException.class)
            .hasMessageContaining("FACULTY_REQUIRED");
      }
      verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should reject creation when facultyId is invalid, missing, or inactive")
    void shouldRejectInvalidMissingOrInactiveFaculty() {
      CreateUserRequest invalidIdReq =
          CreateUserRequest.builder()
              .username("bad_fac_id")
              .email("bad_fac_id@hcmute.edu.vn")
              .password("ValidPassword123!")
              .fullName("Bad Faculty")
              .facultyId("not-an-objectid")
              .roles(List.of(Role.LECTURER))
              .build();
      when(userRepository.existsByUsername("bad_fac_id")).thenReturn(false);
      when(userRepository.existsByEmail("bad_fac_id@hcmute.edu.vn")).thenReturn(false);
      assertThatThrownBy(() -> userService.createUser(invalidIdReq))
          .isInstanceOf(AppException.class)
          .satisfies(
              ex ->
                  assertThat(((AppException) ex).getErrorCode())
                      .isEqualTo(ErrorCode.VALIDATION_ERROR));

      CreateUserRequest missingFacReq =
          CreateUserRequest.builder()
              .username("miss_fac")
              .email("miss_fac@hcmute.edu.vn")
              .password("ValidPassword123!")
              .fullName("Missing Faculty")
              .facultyId(OTHER_FACULTY_ID)
              .roles(List.of(Role.DEAN))
              .build();
      when(userRepository.existsByUsername("miss_fac")).thenReturn(false);
      when(userRepository.existsByEmail("miss_fac@hcmute.edu.vn")).thenReturn(false);
      when(facultyRepository.findById(OTHER_FACULTY_ID)).thenReturn(Optional.empty());
      assertThatThrownBy(() -> userService.createUser(missingFacReq))
          .isInstanceOf(ResourceNotFoundException.class);

      Faculty inactive =
          Faculty.builder().id(OTHER_FACULTY_ID).code("OLD").name("Old").isActive(false).build();
      when(facultyRepository.findById(OTHER_FACULTY_ID)).thenReturn(Optional.of(inactive));
      assertThatThrownBy(() -> userService.createUser(missingFacReq))
          .isInstanceOf(BusinessRuleViolationException.class)
          .hasMessageContaining("FACULTY_INACTIVE");
    }

    @Test
    @DisplayName("Should reject user creation when username already exists (HTTP 409 CONFLICT)")
    void shouldRejectDuplicateUsername() {
      CreateUserRequest request =
          CreateUserRequest.builder()
              .username("existing_user")
              .email("user@hcmute.edu.vn")
              .password("Password123!")
              .fullName("User")
              .roles(List.of(Role.DEAN))
              .build();

      when(userRepository.existsByUsername("existing_user")).thenReturn(true);

      assertThatThrownBy(() -> userService.createUser(request))
          .isInstanceOf(AppException.class)
          .satisfies(
              ex -> assertThat(((AppException) ex).getErrorCode()).isEqualTo(ErrorCode.CONFLICT));

      verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should reject user creation when email already exists (HTTP 409 CONFLICT)")
    void shouldRejectDuplicateEmail() {
      CreateUserRequest request =
          CreateUserRequest.builder()
              .username("new_user")
              .email("existing@hcmute.edu.vn")
              .password("Password123!")
              .fullName("User")
              .roles(List.of(Role.DEAN))
              .build();

      when(userRepository.existsByUsername("new_user")).thenReturn(false);
      when(userRepository.existsByEmail("existing@hcmute.edu.vn")).thenReturn(true);

      assertThatThrownBy(() -> userService.createUser(request))
          .isInstanceOf(AppException.class)
          .satisfies(
              ex -> assertThat(((AppException) ex).getErrorCode()).isEqualTo(ErrorCode.CONFLICT));

      verify(userRepository, never()).save(any());
    }
  }

  @Nested
  @DisplayName("Get Users & User Detail Tests (GET /api/v1/users)")
  class GetUsersTests {

    @Test
    @DisplayName("getUsers should return PageResponse with valid envelope and batch faculty lookup")
    void shouldReturnPageResponse() {
      String facultyId = "671dcba5f123456789abcd99";
      sampleTargetUser.setFacultyId(facultyId);
      Faculty fit = Faculty.builder().id(facultyId).code("FIT").name("Khoa CNTT").build();
      Page<User> page = new PageImpl<>(List.of(sampleTargetUser));
      when(userRepository.findAll(any(Pageable.class))).thenReturn(page);
      when(facultyRepository.findAllById(any())).thenReturn(List.of(fit));
      when(userMapper.toResponseList(any(), anyMap())).thenReturn(List.of(sampleUserResponse));

      PageResponse<UserResponse> response = userService.getUsers(0, 20);

      assertThat(response).isNotNull();
      assertThat(response.getContent()).hasSize(1);
      assertThat(response.getTotalElements()).isEqualTo(1);
      assertThat(response.getPage()).isZero();
      assertThat(response.isLast()).isTrue();
      verify(facultyRepository).findAllById(any());
    }

    @Test
    @DisplayName("getUserById should return UserResponse for valid ID")
    void shouldReturnUserById() {
      when(userRepository.findById(TARGET_USER_ID)).thenReturn(Optional.of(sampleTargetUser));
      when(userMapper.toResponse(eq(sampleTargetUser), any())).thenReturn(sampleUserResponse);

      UserResponse response = userService.getUserById(TARGET_USER_ID);

      assertThat(response).isNotNull();
      assertThat(response.getId()).isEqualTo(TARGET_USER_ID);
    }

    @Test
    @DisplayName("getUserById should throw AppException for malformed ObjectId (400)")
    void shouldThrowForMalformedObjectId() {
      assertThatThrownBy(() -> userService.getUserById("invalid-hex-id"))
          .isInstanceOf(AppException.class)
          .satisfies(
              ex ->
                  assertThat(((AppException) ex).getErrorCode())
                      .isEqualTo(ErrorCode.VALIDATION_ERROR));
    }

    @Test
    @DisplayName("getUserById should throw ResourceNotFoundException when user absent (404)")
    void shouldThrowNotFoundWhenUserAbsent() {
      when(userRepository.findById(TARGET_USER_ID)).thenReturn(Optional.empty());

      assertThatThrownBy(() -> userService.getUserById(TARGET_USER_ID))
          .isInstanceOf(ResourceNotFoundException.class);
    }
  }

  @Nested
  @DisplayName("ADMIN Guards & Update User Tests (PUT /api/v1/users/{id})")
  class UpdateUserTests {

    @Test
    @DisplayName("Should successfully update email, fullName, and roles while preserving username")
    void shouldUpdateUserSuccessfully() {
      UpdateUserRequest request =
          UpdateUserRequest.builder()
              .email("updated@hcmute.edu.vn")
              .fullName("Updated Name")
              .facultyId(FACULTY_ID)
              .roles(List.of(Role.LECTURER))
              .build();

      when(userRepository.findById(TARGET_USER_ID)).thenReturn(Optional.of(sampleTargetUser));
      when(userRepository.findByEmail("updated@hcmute.edu.vn")).thenReturn(Optional.empty());
      when(facultyRepository.findById(FACULTY_ID)).thenReturn(Optional.of(sampleFaculty));
      when(userRepository.save(any(User.class))).thenReturn(sampleTargetUser);
      when(userMapper.toResponse(eq(sampleTargetUser), any())).thenReturn(sampleUserResponse);

      UserResponse response = userService.updateUser(TARGET_USER_ID, request, ADMIN_ID);

      assertThat(response).isNotNull();
      assertThat(sampleTargetUser.getUsername()).isEqualTo("target_user"); // immutable
      verify(userRepository).save(sampleTargetUser);
      verify(userRepository, never()).incrementTokenVersion(anyString());
    }

    @Test
    @DisplayName("Should revoke tokens when user facultyId changes during update")
    void shouldRevokeTokensWhenFacultyChanges() {
      Faculty otherFaculty =
          Faculty.builder()
              .id(OTHER_FACULTY_ID)
              .code("FE")
              .name("Khoa Kinh tế")
              .isActive(true)
              .build();
      UpdateUserRequest request =
          UpdateUserRequest.builder()
              .email("target@hcmute.edu.vn")
              .fullName("Target User")
              .facultyId(OTHER_FACULTY_ID)
              .roles(List.of(Role.LECTURER))
              .build();

      when(userRepository.findById(TARGET_USER_ID)).thenReturn(Optional.of(sampleTargetUser));
      when(facultyRepository.findById(OTHER_FACULTY_ID)).thenReturn(Optional.of(otherFaculty));
      when(userRepository.save(any(User.class))).thenReturn(sampleTargetUser);
      when(userMapper.toResponse(eq(sampleTargetUser), eq(otherFaculty)))
          .thenReturn(sampleUserResponse);

      userService.updateUser(TARGET_USER_ID, request, ADMIN_ID);

      assertThat(sampleTargetUser.getFacultyId()).isEqualTo(OTHER_FACULTY_ID);
      verify(userRepository).incrementTokenVersion(TARGET_USER_ID);
    }

    @Test
    @DisplayName("Should reject update when DEAN/VICE_DEAN/LECTURER has missing facultyId")
    void shouldRejectUpdateWithoutFacultyForFacultyScopedRole() {
      UpdateUserRequest request =
          UpdateUserRequest.builder()
              .email("target@hcmute.edu.vn")
              .fullName("Target User")
              .roles(List.of(Role.VICE_DEAN))
              .build();

      when(userRepository.findById(TARGET_USER_ID)).thenReturn(Optional.of(sampleTargetUser));

      assertThatThrownBy(() -> userService.updateUser(TARGET_USER_ID, request, ADMIN_ID))
          .isInstanceOf(BusinessRuleViolationException.class)
          .hasMessageContaining("FACULTY_REQUIRED");
      verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Guard 2: Should reject ADMIN self-demotion (HTTP 422)")
    void shouldRejectAdminSelfDemotion() {
      User adminUser =
          User.builder()
              .id(ADMIN_ID)
              .username("admin")
              .email("admin@hcmute.edu.vn")
              .roles(List.of(Role.ADMIN))
              .status(UserStatus.ACTIVE)
              .build();

      UpdateUserRequest demotionRequest =
          UpdateUserRequest.builder()
              .email("admin@hcmute.edu.vn")
              .fullName("Admin User")
              .roles(List.of(Role.LECTURER)) // no ADMIN
              .build();

      when(userRepository.findById(ADMIN_ID)).thenReturn(Optional.of(adminUser));

      assertThatThrownBy(() -> userService.updateUser(ADMIN_ID, demotionRequest, ADMIN_ID))
          .isInstanceOf(BusinessRuleViolationException.class)
          .hasMessageContaining("ADMIN_GUARD")
          .hasMessageContaining("tự gỡ bỏ vai trò ADMIN của chính mình");

      verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Guard 3B: Should reject demoting the last active ADMIN in system (HTTP 422)")
    void shouldRejectDemotingLastActiveAdmin() {
      User lastAdmin =
          User.builder()
              .id(OTHER_ADMIN_ID)
              .username("last_admin")
              .email("last_admin@hcmute.edu.vn")
              .roles(List.of(Role.ADMIN))
              .status(UserStatus.ACTIVE)
              .build();

      UpdateUserRequest demotionRequest =
          UpdateUserRequest.builder()
              .email("last_admin@hcmute.edu.vn")
              .fullName("Last Admin")
              .roles(List.of(Role.LECTURER)) // no ADMIN
              .build();

      when(userRepository.findById(OTHER_ADMIN_ID)).thenReturn(Optional.of(lastAdmin));
      when(userRepository.countByRolesContainingAndStatus(Role.ADMIN, UserStatus.ACTIVE))
          .thenReturn(1L);

      assertThatThrownBy(() -> userService.updateUser(OTHER_ADMIN_ID, demotionRequest, ADMIN_ID))
          .isInstanceOf(BusinessRuleViolationException.class)
          .hasMessageContaining("ADMIN_GUARD")
          .hasMessageContaining("duy nhất còn lại trong hệ thống");

      verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should allow demoting an ADMIN if more than 1 active ADMINs exist")
    void shouldAllowDemotingAdminWhenMultipleAdminsExist() {
      User admin2 =
          User.builder()
              .id(OTHER_ADMIN_ID)
              .username("admin2")
              .email("admin2@hcmute.edu.vn")
              .roles(new ArrayList<>(List.of(Role.ADMIN)))
              .status(UserStatus.ACTIVE)
              .build();

      UpdateUserRequest demotionRequest =
          UpdateUserRequest.builder()
              .email("admin2@hcmute.edu.vn")
              .fullName("Admin Two")
              .facultyId(FACULTY_ID)
              .roles(List.of(Role.LECTURER))
              .build();

      when(userRepository.findById(OTHER_ADMIN_ID)).thenReturn(Optional.of(admin2));
      when(userRepository.countByRolesContainingAndStatus(Role.ADMIN, UserStatus.ACTIVE))
          .thenReturn(2L);
      when(facultyRepository.findById(FACULTY_ID)).thenReturn(Optional.of(sampleFaculty));
      when(userRepository.save(any(User.class))).thenReturn(admin2);
      when(userMapper.toResponse(eq(admin2), any())).thenReturn(sampleUserResponse);

      UserResponse response = userService.updateUser(OTHER_ADMIN_ID, demotionRequest, ADMIN_ID);

      assertThat(response).isNotNull();
      verify(userRepository).save(admin2);
    }
  }

  @Nested
  @DisplayName("Status Update & Lock Revocation Tests (PUT /api/v1/users/{id}/status)")
  class StatusUpdateTests {

    @Test
    @DisplayName("Guard 1: Should reject ADMIN self-lock (HTTP 422)")
    void shouldRejectAdminSelfLock() {
      User adminUser =
          User.builder()
              .id(ADMIN_ID)
              .username("admin")
              .roles(List.of(Role.ADMIN))
              .status(UserStatus.ACTIVE)
              .build();

      UpdateUserStatusRequest lockRequest =
          UpdateUserStatusRequest.builder().status(UserStatus.LOCKED).build();

      when(userRepository.findById(ADMIN_ID)).thenReturn(Optional.of(adminUser));

      assertThatThrownBy(() -> userService.updateStatus(ADMIN_ID, lockRequest, ADMIN_ID))
          .isInstanceOf(BusinessRuleViolationException.class)
          .hasMessageContaining("ADMIN_GUARD")
          .hasMessageContaining("tự khóa tài khoản của chính mình");

      verify(userRepository, never()).incrementTokenVersion(anyString());
    }

    @Test
    @DisplayName("Guard 3A: Should reject locking the last active ADMIN in system (HTTP 422)")
    void shouldRejectLockingLastActiveAdmin() {
      User lastAdmin =
          User.builder()
              .id(OTHER_ADMIN_ID)
              .username("last_admin")
              .roles(List.of(Role.ADMIN))
              .status(UserStatus.ACTIVE)
              .build();

      UpdateUserStatusRequest lockRequest =
          UpdateUserStatusRequest.builder().status(UserStatus.LOCKED).build();

      when(userRepository.findById(OTHER_ADMIN_ID)).thenReturn(Optional.of(lastAdmin));
      when(userRepository.countByRolesContainingAndStatus(Role.ADMIN, UserStatus.ACTIVE))
          .thenReturn(1L);

      assertThatThrownBy(() -> userService.updateStatus(OTHER_ADMIN_ID, lockRequest, ADMIN_ID))
          .isInstanceOf(BusinessRuleViolationException.class)
          .hasMessageContaining("ADMIN_GUARD")
          .hasMessageContaining("duy nhất còn lại trong hệ thống");

      verify(userRepository, never()).incrementTokenVersion(anyString());
    }

    @Test
    @DisplayName("Should lock non-admin user and call incrementTokenVersion to revoke tokens")
    void shouldLockUserAndIncrementTokenVersion() {
      UpdateUserStatusRequest lockRequest =
          UpdateUserStatusRequest.builder().status(UserStatus.LOCKED).build();

      when(userRepository.findById(TARGET_USER_ID)).thenReturn(Optional.of(sampleTargetUser));
      when(userRepository.save(any(User.class))).thenReturn(sampleTargetUser);
      when(userRepository.incrementTokenVersion(TARGET_USER_ID)).thenReturn(1L);
      when(userMapper.toResponse(any(User.class), any())).thenReturn(sampleUserResponse);

      UserResponse response = userService.updateStatus(TARGET_USER_ID, lockRequest, ADMIN_ID);

      assertThat(response).isNotNull();
      assertThat(sampleTargetUser.getStatus()).isEqualTo(UserStatus.LOCKED);
      verify(userRepository).incrementTokenVersion(TARGET_USER_ID);
    }

    @Test
    @DisplayName("Should unlock user to ACTIVE without resetting or decrementing tokenVersion")
    void shouldUnlockUserToActive() {
      sampleTargetUser.setStatus(UserStatus.LOCKED);
      sampleTargetUser.setTokenVersion(3L);

      UpdateUserStatusRequest unlockRequest =
          UpdateUserStatusRequest.builder().status(UserStatus.ACTIVE).build();

      when(userRepository.findById(TARGET_USER_ID)).thenReturn(Optional.of(sampleTargetUser));
      when(userRepository.save(any(User.class))).thenReturn(sampleTargetUser);
      when(userMapper.toResponse(any(User.class), any())).thenReturn(sampleUserResponse);

      UserResponse response = userService.updateStatus(TARGET_USER_ID, unlockRequest, ADMIN_ID);

      assertThat(response).isNotNull();
      assertThat(sampleTargetUser.getStatus()).isEqualTo(UserStatus.ACTIVE);
      assertThat(sampleTargetUser.getTokenVersion()).isEqualTo(3L); // tokenVersion remains 3L
      verify(userRepository, never()).incrementTokenVersion(anyString());
    }
  }

  @Nested
  @DisplayName("Import Users Tests (GET /import-template, POST /import)")
  class ImportUsersTests {

    @Test
    @DisplayName("generateTemplateCsv should omit status column")
    void shouldGenerateTemplateWithoutStatusColumn() {
      AssessmentScoreTemplate template = userService.generateTemplateCsv();

      assertThat(template.fileName()).isEqualTo("users-template.csv");
      String content = new String(template.content(), StandardCharsets.UTF_8);
      assertThat(content)
          .startsWith("\uFEFFusername,email,password,fullName,roles,facultyCode\r\n");
      assertThat(content).doesNotContain("status");
      assertThat(content).doesNotContain("ACTIVE");
    }

    @Test
    @DisplayName("importUsers without status column should save users as ACTIVE")
    void shouldImportUsersWithDefaultActiveStatus() {
      Faculty fit =
          Faculty.builder().id("671dcba5f123456789abcd10").code("FIT").isActive(true).build();
      when(facultyRepository.findByCode("FIT")).thenReturn(Optional.of(fit));

      List<User> saved =
          importValidUsers(
              "username,email,password,fullName,roles,facultyCode\n"
                  + "pm_fit,pm_fit@hcmute.edu.vn,Password123!,PM FIT,DEAN,FIT\n"
                  + "sys_admin,sys_admin@hcmute.edu.vn,Password123!,Sys Admin,ADMIN,\n");

      assertThat(saved)
          .allSatisfy(
              u -> {
                assertThat(u.getStatus()).isEqualTo(UserStatus.ACTIVE);
                assertThat(u.isMustChangePassword()).isTrue();
                assertThat(u.getTokenVersion()).isZero();
              });
      assertThat(saved.get(0).getFacultyId()).isEqualTo(fit.getId());
      assertThat(saved.get(1).getFacultyId()).isNull();
    }

    @Test
    @DisplayName("importUsers should reject DEAN/VICE_DEAN/LECTURER rows without facultyCode")
    void shouldRejectImportRowsMissingFacultyCodeForScopedRoles() {
      String csv =
          "username,email,password,fullName,roles,facultyCode\n"
              + "dean_no_fac,dean_nf@hcmute.edu.vn,Password123!,Dean No Fac,DEAN,\n"
              + "lec_no_fac,lec_nf@hcmute.edu.vn,Password123!,Lec No Fac,LECTURER,\n";
      MockMultipartFile file =
          new MockMultipartFile(
              "file",
              "users-missing-faculty.csv",
              "text/csv",
              csv.getBytes(StandardCharsets.UTF_8));

      CsvImportResultResponse result = userService.importUsers(file);

      assertThat(result.getTotalRows()).isEqualTo(2);
      assertThat(result.getSuccessCount()).isZero();
      assertThat(result.getFailureCount()).isEqualTo(2);
      assertThat(result.getErrors())
          .allSatisfy(err -> assertThat(err.getMessage()).contains("facultyCode"));
      verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("importUsers should ignore legacy status column and always create ACTIVE users")
    void shouldIgnoreLegacyStatusColumnAndForceActive() {
      Faculty fit =
          Faculty.builder().id("671dcba5f123456789abcd10").code("FIT").isActive(true).build();
      when(facultyRepository.findByCode("FIT")).thenReturn(Optional.of(fit));

      List<User> saved =
          importValidUsers(
              "username,email,password,fullName,roles,facultyCode,status\n"
                  + "user_locked,locked@hcmute.edu.vn,Password123!,User Locked,LECTURER,FIT,LOCKED\n"
                  + "user_invalid,invalid@hcmute.edu.vn,Password123!,User Invalid,VICE_DEAN,FIT,INVALID_STATUS\n");

      assertThat(saved).extracting(User::getStatus).containsOnly(UserStatus.ACTIVE);
    }

    private List<User> importValidUsers(String csv) {
      when(userRepository.existsByUsername(anyString())).thenReturn(false);
      when(userRepository.existsByEmail(anyString())).thenReturn(false);
      when(passwordEncoder.encode(anyString())).thenReturn("hashed_pw");
      when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

      MockMultipartFile file =
          new MockMultipartFile(
              "file", "users.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
      CsvImportResultResponse result = userService.importUsers(file);

      assertThat(result.getTotalRows()).isEqualTo(2);
      assertThat(result.getSuccessCount()).isEqualTo(2);
      assertThat(result.getFailureCount()).isZero();

      ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
      verify(userRepository, times(2)).save(captor.capture());
      return captor.getAllValues();
    }
  }
}
