package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Course;
import com.hcmute.lms.lmsapi.document.Faculty;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.syllabus.CourseImportResultResponse;
import com.hcmute.lms.lmsapi.dto.syllabus.CourseImportRowError;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ErrorCode;
import com.hcmute.lms.lmsapi.repository.CourseRepository;
import com.hcmute.lms.lmsapi.repository.FacultyRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.util.CsvUtils;
import com.hcmute.lms.lmsapi.util.ImportFiles;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/** Helper xử lý sinh tệp mẫu và import CSV/XLSX cho danh mục học phần. */
@Slf4j
@Component
@RequiredArgsConstructor
class CourseImportHelper {

  private static final Pattern COURSE_CODE_PATTERN = Pattern.compile("^[A-Za-z0-9_.-]+$");

  private final CourseRepository courseRepository;
  private final FacultyRepository facultyRepository;

  @Autowired(required = false)
  private AuditService auditService;

  static void requireActiveFaculty(FacultyRepository facultyRepository, String facultyId) {
    ObjectIdUtils.requireValid(facultyId, "facultyId");
    var faculty =
        facultyRepository
            .findById(facultyId)
            .orElseThrow(
                () ->
                    new BusinessRuleViolationException(
                        "FACULTY_NOT_FOUND", "Khoa không tồn tại: " + facultyId));
    if (!faculty.isActive()) {
      throw new BusinessRuleViolationException(
          "FACULTY_INACTIVE", "Khoa đang bị khóa: " + facultyId);
    }
  }

  AssessmentScoreTemplate generateTemplateCsv() {
    String csv =
        "code,name,credits,facultyCode\r\n"
            + "OOPR230279,Lập trình hướng đối tượng,3,FIT\r\n"
            + "INFI130110,Nhập môn ngành Công nghệ Tài chính,3,FIT\r\n";
    return CsvBestEffortImportSupport.template("courses-template.csv", csv);
  }

  CourseImportResultResponse importCourses(
      MultipartFile file, String facultyId, boolean allowRowFacultyCode) {
    String cleanFacultyId = (facultyId != null && !facultyId.isBlank()) ? facultyId.trim() : null;
    if (cleanFacultyId != null) {
      requireActiveFaculty(facultyRepository, cleanFacultyId);
    }
    if (file == null || file.isEmpty()) {
      throw new AppException(
          ErrorCode.VALIDATION_ERROR, HttpStatus.BAD_REQUEST, "Tệp CSV không được để trống");
    }

    String originalFilename = file.getOriginalFilename();
    if (originalFilename == null
        || !(originalFilename.toLowerCase(Locale.ROOT).endsWith(".csv")
            || ImportFiles.isXlsx(originalFilename))) {
      throw new AppException(
          ErrorCode.VALIDATION_ERROR,
          HttpStatus.BAD_REQUEST,
          "Định dạng tệp không hợp lệ, hệ thống chỉ chấp nhận tệp định dạng .csv hoặc .xlsx");
    }

    List<List<String>> records;
    try {
      // .xlsx được đổi sang CSV trước (ADR 0015)
      records = CsvUtils.parse(new ByteArrayInputStream(ImportFiles.toCsvBytes(file)));
    } catch (IllegalArgumentException ex) {
      throw new AppException(ErrorCode.VALIDATION_ERROR, HttpStatus.BAD_REQUEST, ex.getMessage());
    } catch (IOException ex) {
      log.error("Lỗi khi đọc tệp CSV tải lên", ex);
      throw new AppException(
          ErrorCode.VALIDATION_ERROR,
          HttpStatus.BAD_REQUEST,
          "Không thể đọc dữ liệu từ tệp CSV tải lên");
    }

    if (records.isEmpty()) {
      throw new AppException(
          ErrorCode.VALIDATION_ERROR, HttpStatus.BAD_REQUEST, "Tệp CSV không có dữ liệu để import");
    }

    List<String> header = records.get(0);
    int codeCol = -1;
    int nameCol = -1;
    int creditsCol = -1;
    int facultyCodeCol = -1;

    for (int i = 0; i < header.size(); i++) {
      String col = header.get(i).trim().toLowerCase(Locale.ROOT);
      if ("code".equals(col) || "mã học phần".equals(col) || "mã môn".equals(col)) {
        codeCol = i;
      } else if ("name".equals(col) || "tên học phần".equals(col) || "tên môn".equals(col)) {
        nameCol = i;
      } else if ("credits".equals(col) || "số tín chỉ".equals(col) || "tín chỉ".equals(col)) {
        creditsCol = i;
      } else if ("facultycode".equals(col) || "mã khoa".equals(col)) {
        facultyCodeCol = i;
      }
    }

    if (codeCol == -1 || nameCol == -1 || creditsCol == -1) {
      throw new AppException(
          ErrorCode.VALIDATION_ERROR,
          HttpStatus.BAD_REQUEST,
          "Tệp CSV thiếu các cột bắt buộc: code, name, credits");
    }

    if (records.size() == 1) {
      throw new AppException(
          ErrorCode.VALIDATION_ERROR,
          HttpStatus.BAD_REQUEST,
          "Tệp CSV không có dữ liệu học phần để import");
    }

    int totalRows = records.size() - 1;
    int successCount = 0;
    List<CourseImportRowError> errors = new ArrayList<>();
    Set<String> seenCodesInFile = new HashSet<>();
    Map<String, Faculty> facultyCache = new HashMap<>();

    for (int i = 1; i < records.size(); i++) {
      int rowNumber = i + 1; // Dòng 1 là header, nên dữ liệu bắt đầu từ dòng 2
      List<String> row = records.get(i);

      int requiredMaxCol = Math.max(codeCol, Math.max(nameCol, creditsCol));
      if (row.size() <= requiredMaxCol) {
        errors.add(
            CourseImportRowError.builder()
                .row(rowNumber)
                .code(row.size() > codeCol ? row.get(codeCol).trim() : null)
                .message("Dòng dữ liệu thiếu cột thông tin bắt buộc")
                .build());
        continue;
      }

      String code = row.get(codeCol).trim();
      String name = row.get(nameCol).trim();
      String creditsStr = row.get(creditsCol).trim();

      // Validate mã học phần
      if (code.isBlank()) {
        errors.add(
            CourseImportRowError.builder()
                .row(rowNumber)
                .code("")
                .message("Mã học phần không được để trống")
                .build());
        continue;
      }

      if (code.length() > 64) {
        errors.add(
            CourseImportRowError.builder()
                .row(rowNumber)
                .code(code)
                .message("Mã học phần tối đa 64 ký tự")
                .build());
        continue;
      }

      if (!COURSE_CODE_PATTERN.matcher(code).matches()) {
        errors.add(
            CourseImportRowError.builder()
                .row(rowNumber)
                .code(code)
                .message(
                    "Mã học phần chỉ được chứa chữ cái, chữ số, dấu gạch dưới, gạch ngang và dấu chấm")
                .build());
        continue;
      }

      // Validate tên học phần
      if (name.isBlank()) {
        errors.add(
            CourseImportRowError.builder()
                .row(rowNumber)
                .code(code)
                .message("Tên học phần không được để trống")
                .build());
        continue;
      }

      if (name.length() > 255) {
        errors.add(
            CourseImportRowError.builder()
                .row(rowNumber)
                .code(code)
                .message("Tên học phần tối đa 255 ký tự")
                .build());
        continue;
      }

      // Validate số tín chỉ
      Integer credits;
      try {
        credits = Integer.parseInt(creditsStr);
        if (credits < 0) {
          errors.add(
              CourseImportRowError.builder()
                  .row(rowNumber)
                  .code(code)
                  .message("Số tín chỉ phải không âm")
                  .build());
          continue;
        }
      } catch (NumberFormatException ex) {
        errors.add(
            CourseImportRowError.builder()
                .row(rowNumber)
                .code(code)
                .message("Số tín chỉ không hợp lệ, phải là số nguyên")
                .build());
        continue;
      }

      // Kiểm tra trùng lặp trong tệp CSV
      if (seenCodesInFile.contains(code)) {
        errors.add(
            CourseImportRowError.builder()
                .row(rowNumber)
                .code(code)
                .message("Mã học phần bị trùng lặp trong tệp CSV: " + code)
                .build());
        continue;
      }

      // Kiểm tra trùng lặp với CSDL
      if (courseRepository.existsByCode(code)) {
        errors.add(
            CourseImportRowError.builder()
                .row(rowNumber)
                .code(code)
                .message("Mã học phần đã tồn tại trong hệ thống: " + code)
                .build());
        continue;
      }

      // Xác định Khoa cho học phần: PM luôn ép theo Khoa của PM; ADMIN ưu tiên facultyCode trên
      // dòng CSV (nếu có), sau đó fallback về facultyId truyền vào trên API
      String rowFacultyId = cleanFacultyId;
      if (allowRowFacultyCode
          && facultyCodeCol != -1
          && row.size() > facultyCodeCol
          && !row.get(facultyCodeCol).trim().isEmpty()) {
        String facultyCode = row.get(facultyCodeCol).trim().toUpperCase(Locale.ROOT);
        Faculty faculty =
            facultyCache.computeIfAbsent(
                facultyCode, k -> facultyRepository.findByCode(k).orElse(null));
        if (faculty == null) {
          errors.add(
              CourseImportRowError.builder()
                  .row(rowNumber)
                  .code(code)
                  .message("Không tìm thấy Khoa với mã: " + facultyCode)
                  .build());
          continue;
        }
        if (!faculty.isActive()) {
          errors.add(
              CourseImportRowError.builder()
                  .row(rowNumber)
                  .code(code)
                  .message("Khoa đang bị khóa, không thể gán học phần: " + facultyCode)
                  .build());
          continue;
        }
        rowFacultyId = faculty.getId();
      }

      // Thêm vào danh sách đã gặp và lưu CSDL (Best effort)
      seenCodesInFile.add(code);
      Course course =
          Course.builder()
              .facultyId(rowFacultyId)
              .code(code)
              .name(name)
              .credits(credits)
              .isActive(true)
              .build();
      try {
        courseRepository.save(course);
        successCount++;
      } catch (DuplicateKeyException ex) {
        errors.add(
            CourseImportRowError.builder()
                .row(rowNumber)
                .code(code)
                .message("Mã học phần đã tồn tại trong hệ thống: " + code)
                .build());
      }
    }

    log.info(
        "Import courses completed: total={}, success={}, failure={}",
        totalRows,
        successCount,
        errors.size());

    CourseImportResultResponse result =
        CourseImportResultResponse.builder()
            .totalRows(totalRows)
            .successCount(successCount)
            .failureCount(errors.size())
            .totalErrorCount(errors.size())
            .errorsTruncated(com.hcmute.lms.lmsapi.util.ImportErrorLimitUtils.isTruncated(errors))
            .errors(com.hcmute.lms.lmsapi.util.ImportErrorLimitUtils.truncate(errors))
            .build();
    AuditLogHelper.record(
        auditService, AuditAction.IMPORT, "courses", "batch", null, result, "Import CSV học phần");
    return result;
  }
}
