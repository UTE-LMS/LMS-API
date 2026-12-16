package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentCloResult;
import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.Enrollment;
import com.hcmute.lms.lmsapi.document.OutcomeMapping;
import com.hcmute.lms.lmsapi.document.Score;
import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreItemResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScorePageResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.enums.AssessmentScope;
import com.hcmute.lms.lmsapi.enums.AssessmentStatus;
import com.hcmute.lms.lmsapi.enums.EnrollmentStatus;
import com.hcmute.lms.lmsapi.enums.ResultStatus;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.repository.AssessmentCloResultRepository;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.EnrollmentRepository;
import com.hcmute.lms.lmsapi.repository.ScoreRepository;
import com.hcmute.lms.lmsapi.repository.StudentRepository;
import com.hcmute.lms.lmsapi.util.CsvUtils;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import com.hcmute.lms.lmsapi.util.PageableValidationUtils;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Helper xử lý tạo tệp mẫu CSV, truy vấn phân trang và xuất bảng điểm theo bài đánh giá. */
@Component
@RequiredArgsConstructor
class AssessmentScoreQueryHelper {

  private final AssessmentRepository assessmentRepository;
  private final AssessmentCloResultRepository assessmentCloResultRepository;
  private final CloRepository cloRepository;
  private final ScoreRepository scoreRepository;
  private final EnrollmentRepository enrollmentRepository;
  private final StudentRepository studentRepository;
  private final AssessmentItemValidator itemValidator;
  private final CourseSectionRepository sectionRepository;

  AssessmentScoreTemplate generateScoreTemplateCsv(String id) {
    Assessment assessment =
        requireSectionAssessmentScope(
            AssessmentServiceImpl.requireAssessment(assessmentRepository, id),
            "Chỉ xuất tệp CSV mẫu cho bài đánh giá của lớp học phần");
    if (assessment.getStatus() != AssessmentStatus.LOCKED
        && assessment.getStatus() != AssessmentStatus.SCORE_ENTERED) {
      throw new BusinessRuleViolationException(
          "Chỉ xuất tệp CSV mẫu khi bài đánh giá ở trạng thái LOCKED hoặc SCORE_ENTERED, hiện là "
              + assessment.getStatus());
    }
    List<AssessmentItem> items = assessment.getItems();
    if (items == null || items.isEmpty()) {
      throw new BusinessRuleViolationException(
          "Bài đánh giá chưa có câu hỏi nào để xuất tệp CSV mẫu");
    }
    List<ScoreColumn> columns = buildScoreColumns(assessment);
    if (columns.isEmpty()) {
      throw new BusinessRuleViolationException(
          "Bài đánh giá chưa có ma trận câu hỏi - CLO để xuất tệp CSV mẫu");
    }

    List<Enrollment> enrollments =
        enrollmentRepository.findBySectionIdAndStatus(
            assessment.getSectionId(), EnrollmentStatus.ENROLLED);
    Set<String> studentIds =
        enrollments.stream().map(Enrollment::getStudentId).collect(Collectors.toSet());
    List<Student> students = new ArrayList<>(studentRepository.findAllById(studentIds));
    students.sort(
        Comparator.comparing(Student::getStudentCode, Comparator.nullsLast(String::compareTo)));

    StringBuilder sb = new StringBuilder();
    appendCsvHeader(sb, columns);

    int scoreColCount = columns.size();
    for (Student student : students) {
      sb.append(
          CsvUtils.escapeCsv(student.getStudentCode() != null ? student.getStudentCode() : ""));
      sb.append(',');
      sb.append(CsvUtils.escapeCsv(student.getFullName() != null ? student.getFullName() : ""));
      for (int i = 0; i < scoreColCount; i++) {
        sb.append(',');
      }
      sb.append("\r\n");
    }

    byte[] content = sb.toString().getBytes(StandardCharsets.UTF_8);
    String fileName =
        CsvUtils.sanitizeFileName(assessment.getCode(), "assessment") + "-scores-template.csv";
    return new AssessmentScoreTemplate(fileName, content);
  }

  AssessmentScorePageResponse getAssessmentScores(String id, String search, int page, int size) {
    Assessment assessment = AssessmentServiceImpl.requireAssessment(assessmentRepository, id);
    return paginateScoresByStudent(assessment, search, page, size);
  }

  AssessmentScorePageResponse getSectionAssessmentScores(
      String sectionId, String assessmentId, String search, int page, int size) {
    Assessment assessment = requireSectionAssessment(sectionId, assessmentId);
    return paginateScoresByStudent(assessment, search, page, size);
  }

  AssessmentScoreTemplate exportAssessmentScores(String id, String search) {
    Assessment assessment = AssessmentServiceImpl.requireAssessment(assessmentRepository, id);
    return buildScoreExportTemplate(assessment, search);
  }

  AssessmentScoreTemplate exportSectionAssessmentScores(
      String sectionId, String assessmentId, String search) {
    Assessment assessment = requireSectionAssessment(sectionId, assessmentId);
    return buildScoreExportTemplate(assessment, search);
  }

  private Assessment requireSectionAssessment(String sectionId, String assessmentId) {
    ObjectIdUtils.requireValid(sectionId, "sectionId");
    Assessment assessment =
        AssessmentServiceImpl.requireAssessment(assessmentRepository, assessmentId);
    if (!sectionId.equals(assessment.getSectionId())) {
      throw new ResourceNotFoundException(
          "Không tìm thấy bài đánh giá ["
              + assessmentId
              + "] trong lớp học phần ["
              + sectionId
              + "]");
    }
    return assessment;
  }

  private Assessment requireSectionAssessmentScope(Assessment assessment, String message) {
    if (assessment.getScope() != AssessmentScope.SECTION || assessment.getSectionId() == null) {
      throw new BusinessRuleViolationException(message);
    }
    return assessment;
  }

  private AssessmentScorePageResponse paginateScoresByStudent(
      Assessment assessment, String search, int page, int size) {
    PageableValidationUtils.validate(page, size);
    List<AssessmentScoreItemResponse> filtered =
        filterScores(loadScoresForAssessment(assessment), search);
    String sectionCode = resolveSectionCode(assessment);
    List<AssessmentScorePageResponse.ItemColumn> itemColumns = buildItemColumns(assessment);
    if (filtered.isEmpty()) {
      return AssessmentScorePageResponse.of(
          PageResponse.of(List.of(), page, size, 0L), sectionCode, itemColumns, Map.of());
    }

    Map<String, List<AssessmentScoreItemResponse>> byStudent = groupScoresByStudent(filtered);
    List<List<AssessmentScoreItemResponse>> studentGroups = new ArrayList<>(byStudent.values());
    long totalStudents = studentGroups.size();
    long from = Math.min((long) page * size, totalStudents);
    long to = Math.min(from + size, totalStudents);

    List<AssessmentScoreItemResponse> content = new ArrayList<>();
    Set<String> pageStudentIds = new LinkedHashSet<>();
    for (int i = (int) from; i < (int) to; i++) {
      List<AssessmentScoreItemResponse> group = studentGroups.get(i);
      content.addAll(group);
      for (AssessmentScoreItemResponse item : group) {
        if (item.getStudentId() != null && !item.getStudentId().isBlank()) {
          pageStudentIds.add(item.getStudentId());
        }
      }
    }
    Map<String, Boolean> studentPassed = resolveStudentPassed(assessment, pageStudentIds);
    return AssessmentScorePageResponse.of(
        PageResponse.of(content, page, size, totalStudents),
        sectionCode,
        itemColumns,
        studentPassed);
  }

  private Map<String, Boolean> resolveStudentPassed(
      Assessment assessment, Set<String> pageStudentIds) {
    if (pageStudentIds.isEmpty() || assessment.getSectionId() == null) {
      return Map.of();
    }
    List<AssessmentCloResult> results =
        assessmentCloResultRepository.findBySectionIdAndAssessmentIdAndStudentIdIn(
            assessment.getSectionId(), assessment.getId(), pageStudentIds);
    Map<String, List<AssessmentCloResult>> byStudent = new HashMap<>();
    for (AssessmentCloResult r : results) {
      if (r.getStudentId() != null) {
        byStudent.computeIfAbsent(r.getStudentId(), k -> new ArrayList<>()).add(r);
      }
    }
    Map<String, Boolean> studentPassed = new LinkedHashMap<>();
    for (String studentId : pageStudentIds) {
      putStudentPassed(studentPassed, studentId, byStudent.get(studentId));
    }
    return studentPassed;
  }

  private void putStudentPassed(
      Map<String, Boolean> target, String studentId, List<AssessmentCloResult> studentResults) {
    if (studentResults == null || studentResults.isEmpty()) {
      target.put(studentId, null);
      return;
    }
    boolean hasInsufficient = false;
    for (AssessmentCloResult r : studentResults) {
      if (Boolean.FALSE.equals(r.getPassed())) {
        target.put(studentId, Boolean.FALSE);
        return;
      }
      if (r.getPassed() == null || r.getStatus() == ResultStatus.INSUFFICIENT_DATA) {
        hasInsufficient = true;
      }
    }
    target.put(studentId, hasInsufficient ? null : Boolean.TRUE);
  }

  private String resolveSectionCode(Assessment assessment) {
    if (assessment.getSectionId() == null || assessment.getSectionId().isBlank()) {
      return null;
    }
    return sectionRepository
        .findById(assessment.getSectionId())
        .map(com.hcmute.lms.lmsapi.document.CourseSection::getCode)
        .orElse(null);
  }

  private List<AssessmentScorePageResponse.ItemColumn> buildItemColumns(Assessment assessment) {
    List<AssessmentItem> items = assessment.getItems();
    if (items == null || items.isEmpty()) {
      return List.of();
    }
    Map<String, String> cloCodeMap = itemValidator.resolveCloCodeMap(items);
    List<AssessmentScorePageResponse.ItemColumn> columns = new ArrayList<>();
    for (AssessmentItem item : items) {
      if (item.getOutcomeMappings() == null) {
        continue;
      }
      for (OutcomeMapping mapping : item.getOutcomeMappings()) {
        columns.add(
            AssessmentScorePageResponse.ItemColumn.builder()
                .itemId(item.getId())
                .itemCode(item.getCode())
                .cloId(mapping.getCloId())
                .cloCode(cloCodeMap.get(mapping.getCloId()))
                .maxScore(mapping.getMaxScore())
                .build());
      }
    }
    return columns;
  }

  private AssessmentScoreTemplate buildScoreExportTemplate(Assessment assessment, String search) {
    requireSectionAssessmentScope(
        assessment, "Chỉ xuất được điểm cho bài đánh giá thuộc lớp học phần");
    List<AssessmentScoreItemResponse> filtered =
        filterScores(loadScoresForAssessment(assessment), search);
    List<ScoreColumn> columns = buildScoreColumns(assessment);

    StringBuilder sb = new StringBuilder();
    appendCsvHeader(sb, columns);

    Map<String, List<AssessmentScoreItemResponse>> byStudent = groupScoresByStudent(filtered);
    for (List<AssessmentScoreItemResponse> studentScores : byStudent.values()) {
      AssessmentScoreItemResponse first = studentScores.get(0);
      sb.append(CsvUtils.escapeCsv(first.getStudentCode() != null ? first.getStudentCode() : ""));
      sb.append(',');
      sb.append(CsvUtils.escapeCsv(first.getStudentName() != null ? first.getStudentName() : ""));

      Map<String, Double> scoreByCell = new HashMap<>();
      for (AssessmentScoreItemResponse s : studentScores) {
        scoreByCell.put(s.getItemId() + "#" + s.getCloId(), s.getRawScore());
      }
      for (ScoreColumn col : columns) {
        sb.append(',');
        Double raw = scoreByCell.get(col.itemId() + "#" + col.cloId());
        if (raw != null) {
          sb.append(CsvUtils.escapeCsv(formatScore(raw)));
        }
      }
      sb.append("\r\n");
    }

    byte[] content = sb.toString().getBytes(StandardCharsets.UTF_8);
    String fileName = CsvUtils.sanitizeFileName(assessment.getCode(), "assessment") + "-scores.csv";
    return new AssessmentScoreTemplate(fileName, content);
  }

  private List<AssessmentScoreItemResponse> filterScores(
      List<AssessmentScoreItemResponse> scores, String search) {
    if (search == null || search.isBlank()) {
      return scores;
    }
    String keyword = search.trim().toLowerCase(Locale.ROOT);
    return scores.stream()
        .filter(
            s ->
                containsIgnoreCase(s.getStudentCode(), keyword)
                    || containsIgnoreCase(s.getStudentName(), keyword)
                    || containsIgnoreCase(s.getItemCode(), keyword)
                    || containsIgnoreCase(s.getCloCode(), keyword))
        .toList();
  }

  private boolean containsIgnoreCase(String value, String keyword) {
    return value != null && value.toLowerCase(Locale.ROOT).contains(keyword);
  }

  private Map<String, List<AssessmentScoreItemResponse>> groupScoresByStudent(
      List<AssessmentScoreItemResponse> scores) {
    Map<String, List<AssessmentScoreItemResponse>> byStudent = new LinkedHashMap<>();
    for (AssessmentScoreItemResponse item : scores) {
      String key = item.getStudentId() != null ? item.getStudentId() : "";
      byStudent.computeIfAbsent(key, k -> new ArrayList<>()).add(item);
    }
    return byStudent;
  }

  private List<ScoreColumn> buildScoreColumns(Assessment assessment) {
    List<AssessmentItem> items = assessment.getItems();
    if (items == null || items.isEmpty()) {
      return List.of();
    }
    Map<String, String> cloCodeMap = itemValidator.resolveCloCodeMap(items);
    List<ScoreColumn> columns = new ArrayList<>();
    for (AssessmentItem item : items) {
      if (item.getOutcomeMappings() == null) {
        continue;
      }
      for (OutcomeMapping mapping : item.getOutcomeMappings()) {
        String cloCode = cloCodeMap.getOrDefault(mapping.getCloId(), mapping.getCloId());
        String colHeader =
            item.getCode() + " - " + cloCode + " (Max: " + formatScore(mapping.getMaxScore()) + ")";
        columns.add(new ScoreColumn(item.getId(), mapping.getCloId(), colHeader));
      }
    }
    return columns;
  }

  private void appendCsvHeader(StringBuilder sb, List<ScoreColumn> columns) {
    sb.append('\uFEFF'); // UTF-8 BOM
    sb.append("MaSV,HoTen");
    for (ScoreColumn col : columns) {
      sb.append(',').append(CsvUtils.escapeCsv(col.header()));
    }
    sb.append("\r\n");
  }

  private record ScoreColumn(String itemId, String cloId, String header) {}

  private List<AssessmentScoreItemResponse> loadScoresForAssessment(Assessment assessment) {
    requireSectionAssessmentScope(
        assessment, "Chỉ xem được điểm cho bài đánh giá thuộc lớp học phần");
    List<Score> scores =
        scoreRepository.findBySectionIdAndAssessmentId(
            assessment.getSectionId(), assessment.getId());
    if (scores.isEmpty()) {
      return List.of();
    }

    Set<String> studentIds = scores.stream().map(Score::getStudentId).collect(Collectors.toSet());
    Map<String, Student> studentMap = new HashMap<>();
    studentRepository.findAllById(studentIds).forEach(s -> studentMap.put(s.getId(), s));

    Set<String> cloIds = scores.stream().map(Score::getCloId).collect(Collectors.toSet());
    Map<String, String> cloCodeMap = new HashMap<>();
    cloRepository.findAllById(cloIds).forEach(c -> cloCodeMap.put(c.getId(), c.getCode()));

    Map<String, AssessmentItem> itemMap = new HashMap<>();
    if (assessment.getItems() != null) {
      for (AssessmentItem item : assessment.getItems()) {
        itemMap.put(item.getId(), item);
      }
    }

    return scores.stream()
        .map(
            score -> {
              Student student = studentMap.get(score.getStudentId());
              AssessmentItem item = itemMap.get(score.getItemId());
              return AssessmentScoreItemResponse.builder()
                  .id(score.getId())
                  .sectionId(score.getSectionId())
                  .assessmentId(score.getAssessmentId())
                  .studentId(score.getStudentId())
                  .studentCode(student != null ? student.getStudentCode() : null)
                  .studentName(student != null ? student.getFullName() : null)
                  .itemId(score.getItemId())
                  .itemCode(item != null ? item.getCode() : null)
                  .bloomLevel(item != null ? item.getBloomLevel() : null)
                  .cloId(score.getCloId())
                  .cloCode(cloCodeMap.get(score.getCloId()))
                  .rawScore(score.getRawScore())
                  .maxScore(score.getMaxScore())
                  .importBatchId(score.getImportBatchId())
                  .sourceRow(score.getSourceRow())
                  .updatedAt(score.getUpdatedAt())
                  .build();
            })
        .sorted(
            Comparator.comparing(
                    AssessmentScoreItemResponse::getStudentCode,
                    Comparator.nullsLast(String::compareTo))
                .thenComparing(
                    AssessmentScoreItemResponse::getItemCode,
                    Comparator.nullsLast(String::compareTo))
                .thenComparing(
                    AssessmentScoreItemResponse::getCloCode,
                    Comparator.nullsLast(String::compareTo)))
        .toList();
  }

  private String formatScore(Double score) {
    if (score == null) {
      return "0";
    }
    return BigDecimal.valueOf(score).stripTrailingZeros().toPlainString();
  }
}
