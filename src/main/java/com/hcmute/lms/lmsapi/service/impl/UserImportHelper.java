package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Faculty;
import com.hcmute.lms.lmsapi.document.User;
import com.hcmute.lms.lmsapi.dto.common.CsvImportResultResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.enums.UserStatus;
import com.hcmute.lms.lmsapi.repository.FacultyRepository;
import com.hcmute.lms.lmsapi.repository.UserRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.util.StringNormalizationUtils;
import com.hcmute.lms.lmsapi.validator.PasswordPolicyValidator;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/** Helper xử lý sinh tệp mẫu và import CSV/XLSX danh sách tài khoản người dùng. */
@Component
@RequiredArgsConstructor
class UserImportHelper {

  private final UserRepository userRepository;
  private final FacultyRepository facultyRepository;
  private final PasswordEncoder passwordEncoder;
  private final PasswordPolicyValidator passwordPolicyValidator;

  @Autowired(required = false)
  private AuditService auditService;

  AssessmentScoreTemplate generateTemplateCsv() {
    String csv =
        "username,email,password,fullName,roles,facultyCode\r\n"
            + "dean_fit,dean_fit@hcmute.edu.vn,Password123!,Trưởng khoa CNTT,DEAN,FIT\r\n"
            + "vicedean_fit,vicedean_fit@hcmute.edu.vn,Password123!,Phó trưởng khoa CNTT,VICE_DEAN,FIT\r\n"
            + "gv_an,gv_an@hcmute.edu.vn,Password123!,Nguyễn Văn An,LECTURER,FIT\r\n";
    return CsvBestEffortImportSupport.template("users-template.csv", csv);
  }

  CsvImportResultResponse importUsers(MultipartFile file) {
    CsvTextParser.ParsedCsv parsed = CsvTextParser.read(file);
    CsvTextParser.requireColumns(
        parsed.headerIndex(), "username", "email", "password", "fullName", "roles");

    int totalRows = parsed.rows().size();
    int successCount = 0;
    List<CsvImportResultResponse.RowError> errors = new ArrayList<>();
    Set<String> seenUsernames = new HashSet<>();
    Set<String> seenEmails = new HashSet<>();
    Map<String, Faculty> facultyCache = new HashMap<>();

    for (int i = 0; i < totalRows; i++) {
      int rowNum = i + 2;
      List<String> row = parsed.rows().get(i);
      String rawUsername = CsvTextParser.cell(parsed.headerIndex(), row, "username");
      String rawEmail = CsvTextParser.cell(parsed.headerIndex(), row, "email");
      String password = CsvTextParser.cell(parsed.headerIndex(), row, "password");
      String fullName = CsvTextParser.cell(parsed.headerIndex(), row, "fullName");
      String rawRoles = CsvTextParser.cell(parsed.headerIndex(), row, "roles");
      String rawFacultyCode = CsvTextParser.cell(parsed.headerIndex(), row, "facultyCode");

      String username = StringNormalizationUtils.normalizeUsername(rawUsername);
      String email = StringNormalizationUtils.normalizeEmail(rawEmail);

      if (username == null
          || username.length() < 3
          || username.length() > 50
          || !UserServiceImpl.USERNAME_PATTERN.matcher(username).matches()) {
        errors.add(
            CsvBestEffortImportSupport.rowError(
                rowNum, rawUsername, "Tên đăng nhập phải 3-50 ký tự hợp lệ"));
        continue;
      }
      if (email == null || !UserServiceImpl.EMAIL_PATTERN.matcher(email).matches()) {
        errors.add(
            CsvBestEffortImportSupport.rowError(
                rowNum, username, "Địa chỉ email không đúng định dạng"));
        continue;
      }
      if (fullName.isEmpty()) {
        errors.add(
            CsvBestEffortImportSupport.rowError(rowNum, username, "Họ và tên không được để trống"));
        continue;
      }
      try {
        passwordPolicyValidator.validate(password);
      } catch (RuntimeException ex) {
        errors.add(CsvBestEffortImportSupport.rowError(rowNum, username, ex.getMessage()));
        continue;
      }

      List<Role> parsedRoles = parseUserRoles(rawRoles);
      if (parsedRoles == null || parsedRoles.isEmpty()) {
        errors.add(
            CsvBestEffortImportSupport.rowError(
                rowNum, username, "Danh sách roles không hợp lệ hoặc bị trống"));
        continue;
      }

      String facultyId = null;
      if (rawFacultyCode.isEmpty() && Role.requiresFaculty(parsedRoles)) {
        errors.add(
            CsvBestEffortImportSupport.rowError(
                rowNum,
                username,
                "Người dùng có vai trò DEAN, VICE_DEAN hoặc LECTURER bắt buộc phải có mã Khoa (facultyCode)"));
        continue;
      }
      if (!rawFacultyCode.isEmpty()) {
        String facultyCode = rawFacultyCode.trim().toUpperCase(Locale.ROOT);
        Faculty faculty =
            facultyCache.computeIfAbsent(
                facultyCode, k -> facultyRepository.findByCode(k).orElse(null));
        if (faculty == null || !faculty.isActive()) {
          errors.add(
              CsvBestEffortImportSupport.rowError(
                  rowNum, username, "Không tìm thấy Khoa đang hoạt động với mã: " + facultyCode));
          continue;
        }
        facultyId = faculty.getId();
      }

      if (!seenUsernames.add(username) || userRepository.existsByUsername(username)) {
        errors.add(
            CsvBestEffortImportSupport.rowError(
                rowNum, username, "Tên đăng nhập đã tồn tại: " + username));
        continue;
      }
      if (!seenEmails.add(email) || userRepository.existsByEmail(email)) {
        errors.add(
            CsvBestEffortImportSupport.rowError(rowNum, username, "Email đã tồn tại: " + email));
        continue;
      }

      Instant now = Instant.now();
      User user =
          User.builder()
              .username(username)
              .email(email)
              .passwordHash(passwordEncoder.encode(password))
              .fullName(fullName.trim())
              .facultyId(facultyId)
              .status(UserStatus.ACTIVE)
              .tokenVersion(0L)
              .mustChangePassword(true)
              .roles(parsedRoles)
              .createdAt(now)
              .updatedAt(now)
              .build();
      try {
        userRepository.save(user);
        successCount++;
      } catch (DuplicateKeyException ex) {
        errors.add(
            CsvBestEffortImportSupport.rowError(
                rowNum, username, "Tên đăng nhập hoặc email bị trùng trong CSDL"));
      }
    }

    return CsvBestEffortImportSupport.buildAndAudit(
        auditService,
        totalRows,
        successCount,
        errors,
        AuditAction.IMPORT,
        "users",
        "batch",
        "Import CSV người dùng");
  }

  private List<Role> parseUserRoles(String rawRoles) {
    if (rawRoles == null || rawRoles.isBlank()) {
      return List.of();
    }
    Set<Role> distinct = new LinkedHashSet<>();
    for (String token : rawRoles.split("[;|]")) {
      String trimmed = token.trim();
      if (trimmed.isEmpty()) {
        continue;
      }
      try {
        distinct.add(Role.valueOf(trimmed.toUpperCase(Locale.ROOT)));
      } catch (IllegalArgumentException ex) {
        return null;
      }
    }
    return new ArrayList<>(distinct);
  }
}
