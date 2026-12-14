package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Course;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.document.User;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.common.CsvImportResultResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.SectionStatus;
import com.hcmute.lms.lmsapi.enums.SyllabusStatus;
import com.hcmute.lms.lmsapi.enums.TermStatus;
import com.hcmute.lms.lmsapi.enums.UserStatus;
import com.hcmute.lms.lmsapi.repository.CourseRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.repository.TermRepository;
import com.hcmute.lms.lmsapi.repository.UserRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.service.ScopeAuthorizationService;
import com.hcmute.lms.lmsapi.util.StringNormalizationUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/** Helper xử lý sinh tệp mẫu và import CSV/XLSX danh sách lớp học phần. */
@Component
@RequiredArgsConstructor
class SectionImportHelper {

  private final CourseSectionRepository sectionRepository;
  private final CourseRepository courseRepository;
  private final SyllabusRepository syllabusRepository;
  private final TermRepository termRepository;
  private final UserRepository userRepository;
  private final ScopeAuthorizationService scopeAuthorizationService;

  @Autowired(required = false)
  private AuditService auditService;

  AssessmentScoreTemplate generateTemplateCsv() {
    String csv =
        "code,courseCode,syllabusVersion,termCode,lecturerUsernames\r\n"
            + "OOPR230279_01,OOPR230279,2026.1,2026-HK1,gv_an;gv_binh\r\n";
    return CsvBestEffortImportSupport.template("sections-template.csv", csv);
  }

  CsvImportResultResponse importSections(MultipartFile file, UserPrincipal principal) {
    CsvTextParser.ParsedCsv parsed = CsvTextParser.read(file);
    CsvTextParser.requireColumns(
        parsed.headerIndex(),
        "code",
        "courseCode",
        "syllabusVersion",
        "termCode",
        "lecturerUsernames");

    int totalRows = parsed.rows().size();
    int successCount = 0;
    List<CsvImportResultResponse.RowError> errors = new ArrayList<>();
    Set<String> seenCodes = new HashSet<>();
    Map<String, Course> courseCache = new HashMap<>();
    Map<String, Term> termCache = new HashMap<>();
    Map<String, User> userCache = new HashMap<>();

    for (int i = 0; i < totalRows; i++) {
      int rowNum = i + 2;
      List<String> row = parsed.rows().get(i);
      String code = CsvTextParser.cell(parsed.headerIndex(), row, "code");
      String courseCode = CsvTextParser.cell(parsed.headerIndex(), row, "courseCode");
      String syllabusVersion = CsvTextParser.cell(parsed.headerIndex(), row, "syllabusVersion");
      String termCode = CsvTextParser.cell(parsed.headerIndex(), row, "termCode");
      String rawLecturers = CsvTextParser.cell(parsed.headerIndex(), row, "lecturerUsernames");

      if (code.isEmpty()) {
        errors.add(CsvBestEffortImportSupport.rowError(rowNum, "", "Thiếu mã lớp học phần (code)"));
        continue;
      }
      if (!seenCodes.add(code) || sectionRepository.existsByCode(code)) {
        errors.add(
            CsvBestEffortImportSupport.rowError(
                rowNum, code, "Mã lớp học phần đã tồn tại: " + code));
        continue;
      }
      if (courseCode.isEmpty() || syllabusVersion.isEmpty() || termCode.isEmpty()) {
        errors.add(
            CsvBestEffortImportSupport.rowError(
                rowNum, code, "Thiếu courseCode, syllabusVersion hoặc termCode"));
        continue;
      }

      Course course =
          courseCache.computeIfAbsent(courseCode, k -> courseRepository.findByCode(k).orElse(null));
      if (course == null) {
        errors.add(
            CsvBestEffortImportSupport.rowError(
                rowNum, code, "Không tìm thấy học phần: " + courseCode));
        continue;
      }
      if (!scopeAuthorizationService.canManageCourseSections(principal, course.getId())) {
        errors.add(
            CsvBestEffortImportSupport.rowError(
                rowNum, code, "Không có quyền mở lớp cho học phần thuộc khoa khác: " + courseCode));
        continue;
      }

      Syllabus syllabus =
          syllabusRepository.findByCourseIdAndVersion(course.getId(), syllabusVersion).orElse(null);
      if (syllabus == null || syllabus.getStatus() != SyllabusStatus.CONFIRMED) {
        errors.add(
            CsvBestEffortImportSupport.rowError(
                rowNum,
                code,
                "Đề cương không tồn tại hoặc chưa CONFIRMED: "
                    + courseCode
                    + " / "
                    + syllabusVersion));
        continue;
      }

      Term term =
          termCache.computeIfAbsent(termCode, k -> termRepository.findByCode(k).orElse(null));
      if (term == null || term.getStatus() != TermStatus.OPEN) {
        errors.add(
            CsvBestEffortImportSupport.rowError(
                rowNum, code, "Học kỳ không tồn tại hoặc không ở trạng thái OPEN: " + termCode));
        continue;
      }

      List<String> lecturerIds = resolveLecturersByUsernames(rawLecturers, userCache);
      if (lecturerIds == null || lecturerIds.isEmpty()) {
        errors.add(
            CsvBestEffortImportSupport.rowError(
                rowNum, code, "Danh sách giảng viên không hợp lệ hoặc không có role LECTURER"));
        continue;
      }

      CourseSection section =
          CourseSection.builder()
              .code(code)
              .courseId(course.getId())
              .syllabusId(syllabus.getId())
              .termId(term.getId())
              .lecturerIds(lecturerIds)
              .enrolledCount(0)
              .status(SectionStatus.OPEN)
              .build();
      try {
        sectionRepository.save(section);
        successCount++;
      } catch (DuplicateKeyException ex) {
        errors.add(
            CsvBestEffortImportSupport.rowError(
                rowNum, code, "Mã lớp học phần đã tồn tại: " + code));
      }
    }

    return CsvBestEffortImportSupport.buildAndAudit(
        auditService,
        totalRows,
        successCount,
        errors,
        AuditAction.IMPORT,
        "course_sections",
        "batch",
        "Import CSV lớp học phần");
  }

  private List<String> resolveLecturersByUsernames(
      String rawLecturers, Map<String, User> userCache) {
    if (rawLecturers == null || rawLecturers.isBlank()) {
      return List.of();
    }
    Set<String> ids = new LinkedHashSet<>();
    for (String token : rawLecturers.split("[;|]")) {
      String trimmed = token.trim();
      if (trimmed.isEmpty()) {
        continue;
      }
      String username = StringNormalizationUtils.normalizeUsername(trimmed);
      User user =
          userCache.computeIfAbsent(username, k -> userRepository.findByUsername(k).orElse(null));
      if (user == null
          || user.getStatus() != UserStatus.ACTIVE
          || !SectionServiceImpl.hasLecturerRole(user)) {
        return null;
      }
      ids.add(user.getId());
    }
    return new ArrayList<>(ids);
  }
}
