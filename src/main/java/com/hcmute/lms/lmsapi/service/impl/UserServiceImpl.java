package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Faculty;
import com.hcmute.lms.lmsapi.document.User;
import com.hcmute.lms.lmsapi.dto.auth.CreateUserRequest;
import com.hcmute.lms.lmsapi.dto.auth.UpdateUserRequest;
import com.hcmute.lms.lmsapi.dto.auth.UpdateUserStatusRequest;
import com.hcmute.lms.lmsapi.dto.auth.UserResponse;
import com.hcmute.lms.lmsapi.dto.common.CsvImportResultResponse;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.enums.UserStatus;
import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ErrorCode;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.mapper.UserMapper;
import com.hcmute.lms.lmsapi.repository.FacultyRepository;
import com.hcmute.lms.lmsapi.repository.UserRepository;
import com.hcmute.lms.lmsapi.repository.UserRepositoryCustom;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.service.UserService;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import com.hcmute.lms.lmsapi.util.PageableValidationUtils;
import com.hcmute.lms.lmsapi.util.StringNormalizationUtils;
import com.hcmute.lms.lmsapi.validator.PasswordPolicyValidator;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.types.ObjectId;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Hiện thực dịch vụ quản lý người dùng {@link UserService} (F01 / US-02). Tuân thủ nghiêm ngặt ADR
 * 0002 và ADR 0003: - Chuẩn hóa username/email trước khi lưu. - Kiểm tra chính sách mật khẩu UTF-8
 * (8-72 bytes). - Xác thực các tham chiếu scope qua {@link ScopeValidationService}. - Áp dụng các
 * ADMIN Guards bảo vệ tài khoản quản trị viên. - Thu hồi tức thời và vĩnh viễn token khi tài khoản
 * bị khóa (LOCKED) qua {@link UserRepositoryCustom#incrementTokenVersion}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

  private final UserRepository userRepository;
  private final FacultyRepository facultyRepository;
  private final UserMapper userMapper;
  private final PasswordEncoder passwordEncoder;
  private final PasswordPolicyValidator passwordPolicyValidator;
  private final UserImportHelper userImportHelper;

  @Autowired(required = false)
  private AuditService auditService;

  static final Pattern USERNAME_PATTERN = Pattern.compile("^[a-zA-Z0-9._-]+$");
  static final Pattern EMAIL_PATTERN =
      Pattern.compile("^[a-zA-Z0-9_!#$%&'*+/=?`{|}~^.-]+@[a-zA-Z0-9.-]+$");

  @Override
  public UserResponse createUser(CreateUserRequest request) {
    log.info("Creating new user with username [{}]", request.getUsername());

    // 1. Chuẩn hóa username và email (trim, lowercase)
    String normalizedUsername = StringNormalizationUtils.normalizeUsername(request.getUsername());
    String normalizedEmail = StringNormalizationUtils.normalizeEmail(request.getEmail());

    // 2. Kiểm tra chính sách mật khẩu (8-72 bytes UTF-8)
    passwordPolicyValidator.validate(request.getPassword());

    // 3. Kiểm tra trùng lặp username hoặc email ở tầng ứng dụng
    if (userRepository.existsByUsername(normalizedUsername)) {
      throw new AppException(
          ErrorCode.CONFLICT,
          HttpStatus.CONFLICT,
          "Tên đăng nhập đã tồn tại trong hệ thống: " + normalizedUsername);
    }
    if (userRepository.existsByEmail(normalizedEmail)) {
      throw new AppException(
          ErrorCode.CONFLICT,
          HttpStatus.CONFLICT,
          "Địa chỉ email đã tồn tại trong hệ thống: " + normalizedEmail);
    }

    // 4. Xác thực Khoa trực thuộc (bắt buộc cho DEAN, VICE_DEAN, LECTURER)
    String facultyId = resolveAndValidateFacultyId(request.getFacultyId(), request.getRoles());

    // 5. Băm mật khẩu bằng BCrypt
    String passwordHash = passwordEncoder.encode(request.getPassword());

    // 6. Khởi tạo User entity
    Instant now = Instant.now();
    User user =
        User.builder()
            .username(normalizedUsername)
            .email(normalizedEmail)
            .passwordHash(passwordHash)
            .fullName(request.getFullName().trim())
            .facultyId(facultyId)
            .status(UserStatus.ACTIVE)
            .tokenVersion(0L)
            .mustChangePassword(true)
            .roles(
                request.getRoles() != null
                    ? new ArrayList<>(request.getRoles())
                    : new ArrayList<>())
            .createdAt(now)
            .updatedAt(now)
            .build();

    try {
      user = userRepository.save(user);
    } catch (DuplicateKeyException e) {
      log.warn("Database unique index conflict on user creation: {}", e.getMessage());
      throw new AppException(
          ErrorCode.CONFLICT,
          HttpStatus.CONFLICT,
          "Dữ liệu bị trùng lặp khóa duy nhất trong hệ thống (username hoặc email đã tồn tại)");
    }

    log.info("User [{}] created successfully with ID [{}]", user.getUsername(), user.getId());
    AuditLogHelper.record(
        auditService, AuditAction.CREATE, "users", user.getId(), null, user, null);
    return toResponse(user);
  }

  @Override
  public PageResponse<UserResponse> getUsers(int page, int size) {
    log.debug("Fetching users page [{}] size [{}]", page, size);

    // Kiểm tra và tạo Pageable chuẩn
    Pageable pageable = PageableValidationUtils.createPageable(page, size);

    Page<User> userPage = userRepository.findAll(pageable);
    List<User> users = userPage.getContent();
    Set<String> facultyIds =
        users.stream()
            .map(User::getFacultyId)
            .filter(id -> id != null && !id.isBlank())
            .collect(Collectors.toCollection(LinkedHashSet::new));
    Map<String, Faculty> facultyMap =
        facultyIds.isEmpty() || facultyRepository == null
            ? Map.of()
            : facultyRepository.findAllById(facultyIds).stream()
                .collect(Collectors.toMap(Faculty::getId, Function.identity(), (a, b) -> a));
    List<UserResponse> content = userMapper.toResponseList(users, facultyMap);

    return PageResponse.of(
        content, userPage.getNumber(), userPage.getSize(), userPage.getTotalElements());
  }

  @Override
  public UserResponse getUserById(String id) {
    validateObjectId(id);

    User user =
        userRepository
            .findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));

    return toResponse(user);
  }

  @Override
  public UserResponse updateUser(String id, UpdateUserRequest request, String currentUserId) {
    validateObjectId(id);
    log.info("Updating user ID [{}] by current user [{}]", id, currentUserId);

    User user =
        userRepository
            .findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));

    // 1. Chuẩn hóa email
    String normalizedEmail = StringNormalizationUtils.normalizeEmail(request.getEmail());

    // 2. Nếu thay đổi email, kiểm tra trùng lặp email với người dùng khác
    if (!normalizedEmail.equalsIgnoreCase(user.getEmail())) {
      Optional<User> existingEmailUser = userRepository.findByEmail(normalizedEmail);
      if (existingEmailUser.isPresent() && !existingEmailUser.get().getId().equals(id)) {
        throw new AppException(
            ErrorCode.CONFLICT,
            HttpStatus.CONFLICT,
            "Địa chỉ email đã tồn tại trong hệ thống: " + normalizedEmail);
      }
    }

    // 3. ADMIN Guards: Kiểm tra bảo vệ tài khoản quản trị viên tối cao
    boolean targetHasAdmin = hasAdminRole(user.getRoles());
    boolean newRolesHaveAdmin = hasAdminRole(request.getRoles());

    // Nếu người dùng mục tiêu đang có quyền ADMIN và thao tác này gỡ bỏ quyền ADMIN:
    if (targetHasAdmin && !newRolesHaveAdmin) {
      // Guard 2: Chặn ADMIN tự gỡ vai trò ADMIN của chính mình
      if (currentUserId != null && currentUserId.equals(id)) {
        log.warn("ADMIN Guard triggered: Admin [{}] attempted self-demotion", currentUserId);
        throw new BusinessRuleViolationException(
            "ADMIN_GUARD", "Quản trị viên không được phép tự gỡ bỏ vai trò ADMIN của chính mình");
      }

      // Guard 3B: Chặn thao tác gỡ vai trò ADMIN của tài khoản ADMIN ở trạng thái ACTIVE duy nhất
      // còn lại
      if (user.getStatus() == UserStatus.ACTIVE) {
        long activeAdminCount =
            userRepository.countByRolesContainingAndStatus(Role.ADMIN, UserStatus.ACTIVE);
        if (activeAdminCount <= 1) {
          log.warn("ADMIN Guard triggered: Attempted to demote the last active ADMIN [{}]", id);
          throw new BusinessRuleViolationException(
              "ADMIN_GUARD",
              "Không thể gỡ bỏ vai trò ADMIN của tài khoản ADMIN ở trạng thái ACTIVE duy nhất còn lại trong hệ thống");
        }
      }
    }

    // 4. Xác thực Khoa trực thuộc (sau ADMIN Guards để giữ đúng mã lỗi guard)
    String newFacultyId = resolveAndValidateFacultyId(request.getFacultyId(), request.getRoles());
    String previousFacultyId = user.getFacultyId();

    // 5. Cập nhật các trường cho phép (username là bất biến, không cập nhật passwordHash)
    user.setEmail(normalizedEmail);
    user.setFullName(request.getFullName().trim());
    user.setFacultyId(newFacultyId);
    user.setRoles(
        request.getRoles() != null ? new ArrayList<>(request.getRoles()) : new ArrayList<>());
    user.setUpdatedAt(Instant.now());

    try {
      user = userRepository.save(user);
    } catch (DuplicateKeyException e) {
      log.warn("Database unique index conflict on user update: {}", e.getMessage());
      throw new AppException(
          ErrorCode.CONFLICT,
          HttpStatus.CONFLICT,
          "Địa chỉ email đã tồn tại trong hệ thống: " + normalizedEmail);
    }

    // Thu hồi tức thì các JWT cũ mang phạm vi Khoa cũ khi người dùng đổi Khoa
    if (!Objects.equals(previousFacultyId, newFacultyId)) {
      userRepository.incrementTokenVersion(id);
      user = userRepository.findById(id).orElse(user);
      log.info(
          "User [{}] changed faculty [{}] -> [{}], revoked old tokens",
          id,
          previousFacultyId,
          newFacultyId);
    }

    log.info("User [{}] updated successfully", user.getId());
    AuditLogHelper.record(
        auditService, AuditAction.UPDATE, "users", user.getId(), null, user, null);
    return toResponse(user);
  }

  @Override
  public UserResponse updateStatus(
      String id, UpdateUserStatusRequest request, String currentUserId) {
    validateObjectId(id);
    log.info(
        "Updating status for user [{}] to [{}] by [{}]", id, request.getStatus(), currentUserId);

    User user =
        userRepository
            .findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));

    UserStatus newStatus = request.getStatus();

    // Xử lý khi chuyển sang trạng thái LOCKED
    if (newStatus == UserStatus.LOCKED) {
      // Guard 1: Chặn ADMIN tự khóa tài khoản của chính mình
      if (currentUserId != null && currentUserId.equals(id)) {
        log.warn("ADMIN Guard triggered: Admin [{}] attempted self-lock", currentUserId);
        throw new BusinessRuleViolationException(
            "ADMIN_GUARD", "Quản trị viên không được phép tự khóa tài khoản của chính mình");
      }

      // Guard 3A: Chặn khóa tài khoản ADMIN ở trạng thái ACTIVE duy nhất còn lại trong hệ thống
      boolean targetHasAdmin = hasAdminRole(user.getRoles());
      if (targetHasAdmin && user.getStatus() == UserStatus.ACTIVE) {
        long activeAdminCount =
            userRepository.countByRolesContainingAndStatus(Role.ADMIN, UserStatus.ACTIVE);
        if (activeAdminCount <= 1) {
          log.warn("ADMIN Guard triggered: Attempted to lock the last active ADMIN [{}]", id);
          throw new BusinessRuleViolationException(
              "ADMIN_GUARD",
              "Không thể khóa tài khoản ADMIN ở trạng thái ACTIVE duy nhất còn lại trong hệ thống");
        }
      }

      // Cập nhật trạng thái LOCKED
      user.setStatus(UserStatus.LOCKED);
      user.setUpdatedAt(Instant.now());
      user = userRepository.save(user);

      // Tăng nguyên tử tokenVersion để thu hồi toàn bộ token cũ
      userRepository.incrementTokenVersion(id);

      // Nạp lại trạng thái mới nhất từ CSDL
      user = userRepository.findById(id).orElse(user);
    } else if (newStatus == UserStatus.ACTIVE) {
      // Mở khóa tài khoản: chuyển sang ACTIVE (tokenVersion cũ vẫn giữ nguyên giá trị đã tăng,
      // không phục hồi)
      user.setStatus(UserStatus.ACTIVE);
      user.setUpdatedAt(Instant.now());
      user = userRepository.save(user);
    }

    log.info("Status of user [{}] updated to [{}] successfully", id, newStatus);
    AuditLogHelper.record(
        auditService,
        AuditAction.STATUS_CHANGE,
        "users",
        user.getId(),
        null,
        Map.of("status", newStatus),
        null);
    return toResponse(user);
  }

  private String resolveAndValidateFacultyId(String rawFacultyId, List<Role> roles) {
    String normalized = rawFacultyId == null || rawFacultyId.isBlank() ? null : rawFacultyId.trim();
    if (Role.requiresFaculty(roles) && normalized == null) {
      throw new BusinessRuleViolationException(
          "FACULTY_REQUIRED",
          "Người dùng có vai trò DEAN, VICE_DEAN hoặc LECTURER bắt buộc phải thuộc một Khoa");
    }
    if (normalized != null) {
      ObjectIdUtils.requireValid(normalized, "facultyId");
      Faculty faculty =
          facultyRepository
              .findById(normalized)
              .orElseThrow(
                  () -> new ResourceNotFoundException("Không tìm thấy Khoa: " + normalized));
      if (!faculty.isActive()) {
        throw new BusinessRuleViolationException(
            "FACULTY_INACTIVE", "Không thể gán người dùng vào Khoa đang bị khóa: " + normalized);
      }
    }
    return normalized;
  }

  private UserResponse toResponse(User user) {
    Faculty faculty =
        facultyRepository != null && user.getFacultyId() != null && !user.getFacultyId().isBlank()
            ? facultyRepository.findById(user.getFacultyId()).orElse(null)
            : null;
    return userMapper.toResponse(user, faculty);
  }

  private void validateObjectId(String id) {
    if (id == null || !ObjectId.isValid(id)) {
      throw new AppException(
          ErrorCode.VALIDATION_ERROR,
          HttpStatus.BAD_REQUEST,
          String.format("Định dạng định danh (ObjectId) '%s' không hợp lệ", id));
    }
  }

  @Override
  public AssessmentScoreTemplate generateTemplateCsv() {
    return userImportHelper.generateTemplateCsv();
  }

  @Override
  public CsvImportResultResponse importUsers(MultipartFile file) {
    return userImportHelper.importUsers(file);
  }

  private boolean hasAdminRole(List<Role> roles) {
    return roles != null && roles.contains(Role.ADMIN);
  }
}
