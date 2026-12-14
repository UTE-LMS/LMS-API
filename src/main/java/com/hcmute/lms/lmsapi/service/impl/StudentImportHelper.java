package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Faculty;
import com.hcmute.lms.lmsapi.document.Program;
import com.hcmute.lms.lmsapi.document.ProgramVersion;
import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.common.CsvImportResultResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.ProgramVersionStatus;
import com.hcmute.lms.lmsapi.enums.StudentStatus;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.repository.FacultyRepository;
import com.hcmute.lms.lmsapi.repository.ProgramRepository;
import com.hcmute.lms.lmsapi.repository.ProgramVersionRepository;
import com.hcmute.lms.lmsapi.repository.StudentRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/** Helper xử lý sinh tệp mẫu và import CSV/XLSX cho danh mục và trạng thái sinh viên. */
@Component
class StudentImportHelper {

  private static final Pattern STUDENT_CODE_PATTERN = Pattern.compile("^[A-Za-z0-9._-]{1,50}$");
  private static final int MAX_FULL_NAME_LENGTH = 150;
  private static final int MAX_COHORT_LENGTH = 50;

  private final StudentRepository studentRepository;
  private final FacultyRepository facultyRepository;
  private final ProgramVersionRepository programVersionRepository;
  private final ProgramRepository programRepository;

  @Autowired
  StudentImportHelper(
      StudentRepository studentRepository,
      FacultyRepository facultyRepository,
      ProgramVersionRepository programVersionRepository,
      ProgramRepository programRepository) {
    this.studentRepository = studentRepository;
    this.facultyRepository = facultyRepository;
    this.programVersionRepository = programVersionRepository;
    this.programRepository = programRepository;
  }

  StudentImportHelper(
      StudentRepository studentRepository,
      FacultyRepository facultyRepository,
      ProgramVersionRepository programVersionRepository) {
    this(studentRepository, facultyRepository, programVersionRepository, null);
  }

  StudentImportHelper(StudentRepository studentRepository, FacultyRepository facultyRepository) {
    this(studentRepository, facultyRepository, null, null);
  }

  @Autowired(required = false)
  private AuditService auditService;

  AssessmentScoreTemplate generateTemplateCsv() {
    String csv =
        "studentCode,fullName,cohort,facultyCode,programCode,programVersion\r\n"
            + "23110001,Nguyễn Văn An,K23,FIT,7480201,2024.v2\r\n"
            + "23110002,Trần Thị Bình,K23,FIT,,\r\n";
    return CsvBestEffortImportSupport.template("students-template.csv", csv);
  }

  CsvImportResultResponse importStudents(MultipartFile file, UserPrincipal principal) {
    boolean isFacultyScoped = principal != null && !principal.isAdmin();
    String actorFacultyId = resolveActorFacultyForWrite(principal);

    CsvTextParser.ParsedCsv parsed = CsvTextParser.read(file);
    CsvTextParser.requireColumns(parsed.headerIndex(), "studentCode", "fullName", "cohort");

    int totalRows = parsed.rows().size();
    int successCount = 0;
    List<CsvImportResultResponse.RowError> errors = new ArrayList<>();
    Set<String> seenCodes = new HashSet<>();
    Map<String, Faculty> facultyByCode = new HashMap<>();

    for (int i = 0; i < totalRows; i++) {
      int rowNum = i + 2;
      List<String> row = parsed.rows().get(i);
      String studentCode = CsvTextParser.cell(parsed.headerIndex(), row, "studentCode");
      String fullName = CsvTextParser.cell(parsed.headerIndex(), row, "fullName");
      String cohort = CsvTextParser.cell(parsed.headerIndex(), row, "cohort");
      String rawFacultyCode = CsvTextParser.cell(parsed.headerIndex(), row, "facultyCode");
      String rawProgramCode = CsvTextParser.cell(parsed.headerIndex(), row, "programCode");
      String rawProgramVersion = CsvTextParser.cell(parsed.headerIndex(), row, "programVersion");

      String codeError = validateStudentCodeSyntax(studentCode);
      if (codeError != null) {
        errors.add(CsvBestEffortImportSupport.rowError(rowNum, studentCode, codeError));
        continue;
      }
      if (fullName.isEmpty()) {
        errors.add(
            CsvBestEffortImportSupport.rowError(
                rowNum, studentCode, "Họ và tên (fullName) không được để trống"));
        continue;
      }
      if (fullName.length() > MAX_FULL_NAME_LENGTH) {
        errors.add(
            CsvBestEffortImportSupport.rowError(
                rowNum,
                studentCode,
                "Họ và tên (fullName) dài tối đa " + MAX_FULL_NAME_LENGTH + " ký tự"));
        continue;
      }
      if (cohort.isEmpty()) {
        errors.add(
            CsvBestEffortImportSupport.rowError(
                rowNum, studentCode, "Khóa/niên khóa (cohort) không được để trống"));
        continue;
      }
      if (cohort.length() > MAX_COHORT_LENGTH) {
        errors.add(
            CsvBestEffortImportSupport.rowError(
                rowNum,
                studentCode,
                "Khóa/niên khóa (cohort) dài tối đa " + MAX_COHORT_LENGTH + " ký tự"));
        continue;
      }

      String rowFacultyId = actorFacultyId;
      if (!rawFacultyCode.isEmpty()) {
        if (facultyRepository == null) {
          errors.add(
              CsvBestEffortImportSupport.rowError(
                  rowNum, studentCode, "Không thể tra cứu mã Khoa ở môi trường hiện tại"));
          continue;
        }
        String code = rawFacultyCode.trim().toUpperCase(Locale.ROOT);
        Faculty faculty =
            facultyByCode.computeIfAbsent(code, k -> facultyRepository.findByCode(k).orElse(null));
        if (faculty == null || !faculty.isActive()) {
          errors.add(
              CsvBestEffortImportSupport.rowError(
                  rowNum, studentCode, "Không tìm thấy Khoa đang hoạt động với mã: " + code));
          continue;
        }
        if (isFacultyScoped && !Objects.equals(faculty.getId(), actorFacultyId)) {
          errors.add(
              CsvBestEffortImportSupport.rowError(
                  rowNum,
                  studentCode,
                  "Không có quyền import sinh viên cho Khoa khác (" + code + ")"));
          continue;
        }
        rowFacultyId = faculty.getId();
      }

      String rowProgramVersionId = null;
      if (!rawProgramCode.isEmpty() || !rawProgramVersion.isEmpty()) {
        // Ghi theo ma nghiep vu nguoi dung thay tren giao dien (programCode + version),
        // he thong tu tra sang ObjectId luu trong CSDL.
        if (rawProgramCode.isEmpty() || rawProgramVersion.isEmpty()) {
          errors.add(
              CsvBestEffortImportSupport.rowError(
                  rowNum,
                  studentCode,
                  "programCode và programVersion phải khai báo cùng nhau (hoặc để trống cả hai)"));
          continue;
        }
        if (programRepository == null || programVersionRepository == null) {
          errors.add(
              CsvBestEffortImportSupport.rowError(
                  rowNum,
                  studentCode,
                  "Không thể tra cứu chương trình đào tạo ở môi trường hiện tại"));
          continue;
        }
        Optional<Program> program = programRepository.findByCode(rawProgramCode.trim());
        if (program.isEmpty()) {
          errors.add(
              CsvBestEffortImportSupport.rowError(
                  rowNum,
                  studentCode,
                  "Không tìm thấy chương trình đào tạo với mã: " + rawProgramCode.trim()));
          continue;
        }
        Optional<ProgramVersion> version =
            programVersionRepository.findByProgramIdAndVersion(
                program.get().getId(), rawProgramVersion.trim());
        if (version.isEmpty()) {
          errors.add(
              CsvBestEffortImportSupport.rowError(
                  rowNum,
                  studentCode,
                  "Không tìm thấy phiên bản ["
                      + rawProgramVersion.trim()
                      + "] của chương trình ["
                      + rawProgramCode.trim()
                      + "]"));
          continue;
        }
        rowProgramVersionId = version.get().getId();
      } else if (programVersionRepository != null) {
        // Suy từ khóa: chỉ gán khi đúng một version đang ACTIVE khớp applicableCohort.
        // Mơ hồ (0 hoặc >1) thì để null (chỉ tính tới cấp CLO) thay vì tự chọn version.
        List<ProgramVersion> matches =
            programVersionRepository.findByApplicableCohort(cohort).stream()
                .filter(pv -> pv.getStatus() == ProgramVersionStatus.ACTIVE)
                .toList();
        if (matches.size() == 1) {
          rowProgramVersionId = matches.get(0).getId();
        } else if (matches.size() > 1) {
          errors.add(
              CsvBestEffortImportSupport.rowError(
                  rowNum,
                  studentCode,
                  "Khóa ["
                      + cohort
                      + "] khớp nhiều phiên bản CTĐT đang hoạt động, "
                      + "cần khai báo programCode/programVersion tường minh"));
          continue;
        }
      }

      if (!seenCodes.add(studentCode) || studentRepository.existsByStudentCode(studentCode)) {
        errors.add(
            CsvBestEffortImportSupport.rowError(
                rowNum, studentCode, "Mã số sinh viên đã tồn tại: " + studentCode));
        continue;
      }

      Instant now = Instant.now();
      Student student =
          Student.builder()
              .facultyId(rowFacultyId)
              .studentCode(studentCode)
              .fullName(fullName)
              .cohort(cohort)
              .programVersionId(rowProgramVersionId)
              .status(StudentStatus.ACTIVE)
              .createdAt(now)
              .updatedAt(now)
              .build();
      try {
        studentRepository.save(student);
        successCount++;
      } catch (DuplicateKeyException ex) {
        errors.add(
            CsvBestEffortImportSupport.rowError(
                rowNum, studentCode, "Mã số sinh viên bị trùng trong CSDL: " + studentCode));
      }
    }

    return buildAndAuditImportResult(
        totalRows,
        successCount,
        errors,
        AuditAction.IMPORT,
        "batch",
        "Import CSV sinh viên",
        actorFacultyId);
  }

  AssessmentScoreTemplate generateStatusTemplateCsv() {
    String csv = "studentCode,status\r\n" + "23110001,GRADUATED\r\n" + "23110002,SUSPENDED\r\n";
    return CsvBestEffortImportSupport.template("students-status-template.csv", csv);
  }

  CsvImportResultResponse importStudentStatuses(MultipartFile file, UserPrincipal principal) {
    boolean isFacultyScoped = principal != null && !principal.isAdmin();
    String actorFacultyId = resolveActorFacultyForWrite(principal);

    CsvTextParser.ParsedCsv parsed = CsvTextParser.read(file);
    CsvTextParser.requireColumns(parsed.headerIndex(), "studentCode", "status");

    int totalRows = parsed.rows().size();
    int successCount = 0;
    List<CsvImportResultResponse.RowError> errors = new ArrayList<>();
    Set<String> seenCodes = new HashSet<>();

    for (int i = 0; i < totalRows; i++) {
      int rowNum = i + 2;
      List<String> row = parsed.rows().get(i);
      String studentCode = CsvTextParser.cell(parsed.headerIndex(), row, "studentCode");
      String rawStatus = CsvTextParser.cell(parsed.headerIndex(), row, "status");

      String codeError = validateStudentCodeSyntax(studentCode);
      if (codeError != null) {
        errors.add(CsvBestEffortImportSupport.rowError(rowNum, studentCode, codeError));
        continue;
      }

      StudentStatus targetStatus = parseStudentStatus(rawStatus);
      if (targetStatus == null) {
        errors.add(
            CsvBestEffortImportSupport.rowError(
                rowNum,
                studentCode,
                "Trạng thái (status) không hợp lệ: "
                    + rawStatus
                    + " (chỉ chấp nhận: ACTIVE, SUSPENDED, GRADUATED, DROPPED_OUT)"));
        continue;
      }

      if (!seenCodes.add(studentCode)) {
        errors.add(
            CsvBestEffortImportSupport.rowError(
                rowNum, studentCode, "Mã số sinh viên bị trùng trong tệp: " + studentCode));
        continue;
      }

      Optional<Student> found = studentRepository.findByStudentCode(studentCode);
      if (found.isEmpty()) {
        errors.add(
            CsvBestEffortImportSupport.rowError(
                rowNum, studentCode, "Mã sinh viên không tồn tại trong hệ thống: " + studentCode));
        continue;
      }

      Student student = found.get();
      if (isFacultyScoped && !Objects.equals(student.getFacultyId(), actorFacultyId)) {
        errors.add(
            CsvBestEffortImportSupport.rowError(
                rowNum,
                studentCode,
                "Không có quyền cập nhật trạng thái sinh viên thuộc Khoa khác"));
        continue;
      }
      student.setStatus(targetStatus);
      student.setUpdatedAt(Instant.now());
      studentRepository.save(student);
      successCount++;
    }

    return buildAndAuditImportResult(
        totalRows,
        successCount,
        errors,
        AuditAction.STATUS_CHANGE,
        "status-import",
        "Import CSV cập nhật trạng thái sinh viên",
        actorFacultyId);
  }

  private String resolveActorFacultyForWrite(UserPrincipal principal) {
    if (principal == null || principal.isAdmin()) {
      return null;
    }
    if (!principal.isFacultyManager()) {
      throw new AccessDeniedException("Không có quyền thực hiện thao tác quản lý sinh viên");
    }
    if (principal.getFacultyId() == null || principal.getFacultyId().isBlank()) {
      throw new BusinessRuleViolationException(
          "FACULTY_REQUIRED", "Tài khoản quản lý Khoa chưa được gán vào Khoa nào");
    }
    return principal.getFacultyId();
  }

  private String validateStudentCodeSyntax(String studentCode) {
    if (studentCode.isEmpty()) {
      return "Mã số sinh viên (studentCode) không được để trống";
    }
    if (!STUDENT_CODE_PATTERN.matcher(studentCode).matches()) {
      return "Mã số sinh viên (studentCode) chỉ gồm chữ cái, số, dấu chấm, gạch ngang, gạch dưới (1-50 ký tự)";
    }
    return null;
  }

  private StudentStatus parseStudentStatus(String rawStatus) {
    if (rawStatus == null || rawStatus.isBlank()) {
      return null;
    }
    try {
      return StudentStatus.valueOf(rawStatus.trim().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException ex) {
      return null;
    }
  }

  private CsvImportResultResponse buildAndAuditImportResult(
      int totalRows,
      int successCount,
      List<CsvImportResultResponse.RowError> errors,
      AuditAction action,
      String entityId,
      String reason,
      String actorFacultyId) {
    CsvImportResultResponse result =
        CsvBestEffortImportSupport.buildResult(totalRows, successCount, errors);
    Object afterPayload = result;
    if (actorFacultyId != null) {
      afterPayload =
          Map.of(
              "facultyId", actorFacultyId,
              "totalRows", totalRows,
              "successCount", successCount,
              "failureCount", errors.size());
    }
    AuditLogHelper.record(auditService, action, "students", entityId, null, afterPayload, reason);
    return result;
  }
}
