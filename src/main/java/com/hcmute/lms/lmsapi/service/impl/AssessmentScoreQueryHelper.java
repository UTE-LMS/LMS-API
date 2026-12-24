package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentAttainmentSummary;
import com.hcmute.lms.lmsapi.document.AssessmentCloResult;
import com.hcmute.lms.lmsapi.document.AssessmentCloWeight;
import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.Enrollment;
import com.hcmute.lms.lmsapi.document.OutcomeMapping;
import com.hcmute.lms.lmsapi.document.Score;
import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreItemResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScorePageResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreSummaryResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.score.StudentCloAttainmentDto;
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
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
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

  private static final List<BucketSpec> SCORE_BUCKET_SPECS =
      List.of(
          new BucketSpec("0 - <40%", new BigDecimal("0.0"), new BigDecimal("0.4"), false),
          new BucketSpec("40 - <55%", new BigDecimal("0.4"), new BigDecimal("0.55"), false),
          new BucketSpec("55 - <70%", new BigDecimal("0.55"), new BigDecimal("0.7"), false),
          new BucketSpec("70 - <85%", new BigDecimal("0.7"), new BigDecimal("0.85"), false),
          new BucketSpec("85 - 100%", new BigDecimal("0.85"), new BigDecimal("1.0"), true));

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

  AssessmentScoreSummaryResponse getAssessmentScoreSummary(String id) {
    Assessment assessment = AssessmentServiceImpl.requireAssessment(assessmentRepository, id);
    return buildScoreSummary(assessment);
  }

  AssessmentScoreSummaryResponse getSectionAssessmentScoreSummary(
      String sectionId, String assessmentId) {
    Assessment assessment = requireSectionAssessment(sectionId, assessmentId);
    return buildScoreSummary(assessment);
  }

  private AssessmentScoreSummaryResponse buildScoreSummary(Assessment assessment) {
    requireSectionAssessmentScope(
        assessment, "Chỉ xem được thống kê điểm cho bài đánh giá thuộc lớp học phần");

    List<Enrollment> enrollments =
        enrollmentRepository.findBySectionIdAndStatus(
            assessment.getSectionId(), EnrollmentStatus.ENROLLED);
    Set<String> enrolledStudentIds =
        enrollments.stream()
            .map(Enrollment::getStudentId)
            .filter(sid -> sid != null && !sid.isBlank())
            .collect(Collectors.toCollection(LinkedHashSet::new));
    long enrolled = enrolledStudentIds.size();

    List<AssessmentCloResult> allResults =
        enrolledStudentIds.isEmpty()
            ? List.of()
            : assessmentCloResultRepository.findBySectionIdAndAssessmentId(
                assessment.getSectionId(), assessment.getId());

    Map<String, Clo> cloMap = loadCloMap(collectOrderedCloIds(assessment));
    List<AssessmentScorePageResponse.CloColumn> cloColumns =
        buildCloColumns(assessment, cloMap, allResults);

    AssessmentScoreSummaryResponse.PassFailSummary passFail =
        buildPassFailSummary(enrolledStudentIds, enrolled, cloColumns, allResults);

    List<Score> allScores =
        enrolledStudentIds.isEmpty()
            ? List.of()
            : scoreRepository.findBySectionIdAndAssessmentId(
                assessment.getSectionId(), assessment.getId());
    AssessmentScoreSummaryResponse.ScoreDistributionSummary distribution =
        buildScoreDistribution(assessment, enrolledStudentIds, enrolled, allScores);

    return AssessmentScoreSummaryResponse.builder()
        .assessmentId(assessment.getId())
        .sectionId(assessment.getSectionId())
        .passFail(passFail)
        .scoreDistribution(distribution)
        .build();
  }

  private AssessmentScoreSummaryResponse.PassFailSummary buildPassFailSummary(
      Set<String> enrolledStudentIds,
      long enrolled,
      List<AssessmentScorePageResponse.CloColumn> cloColumns,
      List<AssessmentCloResult> allResults) {
    Map<String, Boolean> studentPassed = resolveStudentPassed(enrolledStudentIds, allResults);
    long passed = 0;
    long failed = 0;
    long insufficientData = 0;
    for (Boolean outcome : studentPassed.values()) {
      if (Boolean.TRUE.equals(outcome)) {
        passed++;
      } else if (Boolean.FALSE.equals(outcome)) {
        failed++;
      } else {
        insufficientData++;
      }
    }
    long evaluated = passed + failed;

    Map<String, Map<String, AssessmentCloResult>> byStudentClo =
        indexResultsByStudentClo(allResults);
    List<AssessmentScoreSummaryResponse.CloPassFailSummary> byClo =
        new ArrayList<>(cloColumns.size());
    for (AssessmentScorePageResponse.CloColumn col : cloColumns) {
      byClo.add(buildCloPassFailSummary(col, enrolledStudentIds, enrolled, byStudentClo));
    }

    return AssessmentScoreSummaryResponse.PassFailSummary.builder()
        .enrolled(enrolled)
        .evaluated(evaluated)
        .passed(passed)
        .failed(failed)
        .insufficientData(insufficientData)
        .passRate(safeRatio(passed, evaluated))
        .passRateOfEnrolled(safeRatio(passed, enrolled))
        .byClo(byClo)
        .build();
  }

  private AssessmentScoreSummaryResponse.CloPassFailSummary buildCloPassFailSummary(
      AssessmentScorePageResponse.CloColumn col,
      Set<String> enrolledStudentIds,
      long enrolled,
      Map<String, Map<String, AssessmentCloResult>> byStudentClo) {
    long cloPassed = 0;
    long cloFailed = 0;
    long cloInsufficient = 0;
    for (String studentId : enrolledStudentIds) {
      Map<String, AssessmentCloResult> studentClos = byStudentClo.get(studentId);
      AssessmentCloResult result = studentClos != null ? studentClos.get(col.getCloId()) : null;
      if (result == null
          || result.getPassed() == null
          || result.getStatus() == ResultStatus.INSUFFICIENT_DATA
          || result.getStatus() == ResultStatus.NOT_APPLICABLE) {
        cloInsufficient++;
      } else if (Boolean.TRUE.equals(result.getPassed())) {
        cloPassed++;
      } else {
        cloFailed++;
      }
    }
    long cloEvaluated = cloPassed + cloFailed;
    return AssessmentScoreSummaryResponse.CloPassFailSummary.builder()
        .cloId(col.getCloId())
        .cloCode(col.getCloCode())
        .passThreshold(col.getPassThreshold())
        .evaluated(cloEvaluated)
        .passed(cloPassed)
        .failed(cloFailed)
        .insufficientData(cloInsufficient)
        .passRate(safeRatio(cloPassed, cloEvaluated))
        .passRateOfEnrolled(safeRatio(cloPassed, enrolled))
        .build();
  }

  private AssessmentScoreSummaryResponse.ScoreDistributionSummary buildScoreDistribution(
      Assessment assessment, Set<String> enrolledStudentIds, long enrolled, List<Score> allScores) {
    BigDecimal maxTotalBd = computeMaxTotalScore(assessment);
    Double maxTotalScore = maxTotalBd != null ? maxTotalBd.doubleValue() : null;

    Map<String, BigDecimal> totalByStudent = new LinkedHashMap<>();
    for (Score score : allScores) {
      String studentId = score.getStudentId();
      if (studentId == null
          || !enrolledStudentIds.contains(studentId)
          || score.getRawScore() == null) {
        continue;
      }
      BigDecimal raw = BigDecimal.valueOf(score.getRawScore());
      totalByStudent.merge(studentId, raw, BigDecimal::add);
    }

    long scoredCount = totalByStudent.size();
    long unscoredCount = Math.max(0L, enrolled - scoredCount);
    long[] bucketCounts = new long[SCORE_BUCKET_SPECS.size()];

    BigDecimal sum = BigDecimal.ZERO;
    BigDecimal min = null;
    BigDecimal max = null;
    for (BigDecimal studentTotal : totalByStudent.values()) {
      sum = sum.add(studentTotal);
      if (min == null || studentTotal.compareTo(min) < 0) {
        min = studentTotal;
      }
      if (max == null || studentTotal.compareTo(max) > 0) {
        max = studentTotal;
      }
      if (maxTotalBd != null) {
        int idx = resolveBucketIndex(studentTotal, maxTotalBd);
        bucketCounts[idx]++;
      }
    }

    List<AssessmentScoreSummaryResponse.ScoreBucket> buckets =
        new ArrayList<>(SCORE_BUCKET_SPECS.size());
    for (int i = 0; i < SCORE_BUCKET_SPECS.size(); i++) {
      BucketSpec spec = SCORE_BUCKET_SPECS.get(i);
      buckets.add(
          AssessmentScoreSummaryResponse.ScoreBucket.builder()
              .label(spec.label())
              .minRatio(spec.minRatio().doubleValue())
              .maxRatio(spec.maxRatio().doubleValue())
              .inclusiveMax(spec.inclusiveMax())
              .count(bucketCounts[i])
              .build());
    }

    return AssessmentScoreSummaryResponse.ScoreDistributionSummary.builder()
        .maxTotalScore(maxTotalScore)
        .scoredCount(scoredCount)
        .unscoredCount(unscoredCount)
        .mean(scoredCount > 0 ? sum.doubleValue() / scoredCount : null)
        .min(min != null ? min.doubleValue() : null)
        .max(max != null ? max.doubleValue() : null)
        .buckets(buckets)
        .build();
  }

  private BigDecimal computeMaxTotalScore(Assessment assessment) {
    List<AssessmentItem> items = assessment.getItems();
    if (items == null || items.isEmpty()) {
      return null;
    }
    BigDecimal total = BigDecimal.ZERO;
    for (AssessmentItem item : items) {
      if (item.getOutcomeMappings() == null) {
        continue;
      }
      for (OutcomeMapping mapping : item.getOutcomeMappings()) {
        if (mapping.getMaxScore() != null && mapping.getMaxScore() > 0) {
          total = total.add(BigDecimal.valueOf(mapping.getMaxScore()));
        }
      }
    }
    return total.compareTo(BigDecimal.ZERO) > 0 ? total : null;
  }

  private int resolveBucketIndex(BigDecimal studentTotal, BigDecimal maxTotal) {
    for (int i = 0; i < SCORE_BUCKET_SPECS.size() - 1; i++) {
      BigDecimal upperBound = maxTotal.multiply(SCORE_BUCKET_SPECS.get(i).maxRatio());
      if (studentTotal.compareTo(upperBound) < 0) {
        return i;
      }
    }
    return SCORE_BUCKET_SPECS.size() - 1;
  }

  private Double safeRatio(long numerator, long denominator) {
    return denominator > 0 ? (double) numerator / denominator : null;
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
    Map<String, Clo> cloMap = loadCloMap(collectOrderedCloIds(assessment));
    List<AssessmentScorePageResponse.ItemColumn> itemColumns = buildItemColumns(assessment, cloMap);
    if (filtered.isEmpty()) {
      List<AssessmentScorePageResponse.CloColumn> cloColumns =
          buildCloColumns(assessment, cloMap, List.of());
      return AssessmentScorePageResponse.of(
          PageResponse.of(List.of(), page, size, 0L),
          sectionCode,
          itemColumns,
          Map.of(),
          cloColumns,
          Map.of());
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

    // Truy vấn batch 1 lần cho toàn bộ sinh viên trên trang hiện tại (tránh N+1 query).
    List<AssessmentCloResult> attainmentResults =
        loadAttainmentResultsBatch(assessment, pageStudentIds);
    List<AssessmentScorePageResponse.CloColumn> cloColumns =
        buildCloColumns(assessment, cloMap, attainmentResults);
    Map<String, Boolean> studentPassed = resolveStudentPassed(pageStudentIds, attainmentResults);
    Map<String, Map<String, StudentCloAttainmentDto>> studentCloAttainments =
        buildStudentCloAttainments(pageStudentIds, cloColumns, attainmentResults);

    return AssessmentScorePageResponse.of(
        PageResponse.of(content, page, size, totalStudents),
        sectionCode,
        itemColumns,
        studentPassed,
        cloColumns,
        studentCloAttainments);
  }

  private List<AssessmentCloResult> loadAttainmentResultsBatch(
      Assessment assessment, Set<String> studentIds) {
    if (studentIds.isEmpty() || assessment.getSectionId() == null) {
      return List.of();
    }
    return assessmentCloResultRepository.findBySectionIdAndAssessmentIdAndStudentIdIn(
        assessment.getSectionId(), assessment.getId(), studentIds);
  }

  private Map<String, Boolean> resolveStudentPassed(
      Set<String> pageStudentIds, List<AssessmentCloResult> results) {
    if (pageStudentIds.isEmpty()) {
      return Map.of();
    }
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
      if (r.getPassed() == null
          || r.getStatus() == ResultStatus.INSUFFICIENT_DATA
          || r.getStatus() == ResultStatus.NOT_APPLICABLE) {
        hasInsufficient = true;
      }
    }
    target.put(studentId, hasInsufficient ? null : Boolean.TRUE);
  }

  private Map<String, Map<String, StudentCloAttainmentDto>> buildStudentCloAttainments(
      Set<String> pageStudentIds,
      List<AssessmentScorePageResponse.CloColumn> cloColumns,
      List<AssessmentCloResult> results) {
    if (results.isEmpty() || pageStudentIds.isEmpty()) {
      return Map.of();
    }
    Map<String, Map<String, AssessmentCloResult>> byStudentClo = indexResultsByStudentClo(results);
    Map<String, Map<String, StudentCloAttainmentDto>> attainments = new LinkedHashMap<>();
    for (String studentId : pageStudentIds) {
      Map<String, AssessmentCloResult> studentClos = byStudentClo.get(studentId);
      if (studentClos == null || studentClos.isEmpty()) {
        continue;
      }
      Map<String, StudentCloAttainmentDto> ordered = new LinkedHashMap<>();
      for (AssessmentScorePageResponse.CloColumn col : cloColumns) {
        AssessmentCloResult r = studentClos.get(col.getCloId());
        if (r != null) {
          ordered.put(col.getCloId(), toStudentCloAttainmentDto(r));
        }
      }
      for (Map.Entry<String, AssessmentCloResult> extra : studentClos.entrySet()) {
        ordered.putIfAbsent(extra.getKey(), toStudentCloAttainmentDto(extra.getValue()));
      }
      attainments.put(studentId, ordered);
    }
    return attainments;
  }

  private Map<String, Map<String, AssessmentCloResult>> indexResultsByStudentClo(
      List<AssessmentCloResult> results) {
    Map<String, Map<String, AssessmentCloResult>> byStudentClo = new HashMap<>();
    for (AssessmentCloResult r : results) {
      if (r.getStudentId() != null && r.getCloId() != null) {
        byStudentClo
            .computeIfAbsent(r.getStudentId(), k -> new LinkedHashMap<>())
            .put(r.getCloId(), r);
      }
    }
    return byStudentClo;
  }

  private StudentCloAttainmentDto toStudentCloAttainmentDto(AssessmentCloResult r) {
    return StudentCloAttainmentDto.builder()
        .resultId(r.getId())
        .status(r.getStatus())
        .value(r.getValue())
        .passThreshold(r.getPassThreshold())
        .passed(r.getPassed())
        .build();
  }

  private Set<String> collectOrderedCloIds(Assessment assessment) {
    Set<String> cloIds = new LinkedHashSet<>();
    if (assessment.getItems() != null) {
      for (AssessmentItem item : assessment.getItems()) {
        if (item.getOutcomeMappings() != null) {
          for (OutcomeMapping mapping : item.getOutcomeMappings()) {
            addIfNotBlank(cloIds, mapping.getCloId());
          }
        }
      }
    }
    if (assessment.getCloWeights() != null) {
      for (AssessmentCloWeight cw : assessment.getCloWeights()) {
        addIfNotBlank(cloIds, cw.getCloId());
      }
    }
    if (assessment.getAttainmentSummary() != null
        && assessment.getAttainmentSummary().getByClo() != null) {
      for (AssessmentAttainmentSummary.CloAttainment cloAttainment :
          assessment.getAttainmentSummary().getByClo()) {
        addIfNotBlank(cloIds, cloAttainment.getCloId());
      }
    }
    return cloIds;
  }

  private static void addIfNotBlank(Set<String> target, String value) {
    if (value != null && !value.isBlank()) {
      target.add(value);
    }
  }

  private Map<String, Clo> loadCloMap(Collection<String> cloIds) {
    if (cloIds == null || cloIds.isEmpty()) {
      return Map.of();
    }
    Map<String, Clo> cloMap = new HashMap<>();
    cloRepository.findAllById(cloIds).forEach(clo -> cloMap.put(clo.getId(), clo));
    return cloMap;
  }

  private List<AssessmentScorePageResponse.CloColumn> buildCloColumns(
      Assessment assessment, Map<String, Clo> cloMap, List<AssessmentCloResult> results) {
    Set<String> orderedCloIds = collectOrderedCloIds(assessment);
    if (results != null) {
      for (AssessmentCloResult r : results) {
        addIfNotBlank(orderedCloIds, r.getCloId());
      }
    }
    if (orderedCloIds.isEmpty()) {
      return List.of();
    }

    Map<String, Double> summaryThresholds = new HashMap<>();
    if (assessment.getAttainmentSummary() != null
        && assessment.getAttainmentSummary().getByClo() != null) {
      for (AssessmentAttainmentSummary.CloAttainment c :
          assessment.getAttainmentSummary().getByClo()) {
        if (c.getCloId() != null && c.getPassThreshold() != null) {
          summaryThresholds.put(c.getCloId(), c.getPassThreshold());
        }
      }
    }

    Map<String, Double> resultThresholds = new HashMap<>();
    if (results != null) {
      for (AssessmentCloResult r : results) {
        if (r.getCloId() != null && r.getPassThreshold() != null) {
          resultThresholds.putIfAbsent(r.getCloId(), r.getPassThreshold());
        }
      }
    }

    List<AssessmentScorePageResponse.CloColumn> columns = new ArrayList<>(orderedCloIds.size());
    for (String cloId : orderedCloIds) {
      Clo clo = cloMap.get(cloId);
      Double passThreshold =
          resolveCloPassThreshold(cloId, clo, summaryThresholds, resultThresholds);
      columns.add(
          AssessmentScorePageResponse.CloColumn.builder()
              .cloId(cloId)
              .cloCode(clo != null ? clo.getCode() : null)
              .passThreshold(passThreshold)
              .build());
    }
    return columns;
  }

  private Double resolveCloPassThreshold(
      String cloId,
      Clo clo,
      Map<String, Double> summaryThresholds,
      Map<String, Double> resultThresholds) {
    Double fromSummary = summaryThresholds.get(cloId);
    if (fromSummary != null) {
      return fromSummary;
    }
    Double fromResult = resultThresholds.get(cloId);
    if (fromResult != null) {
      return fromResult;
    }
    if (clo != null && clo.getMeasurement() != null) {
      return clo.getMeasurement().getDefaultPassThreshold();
    }
    return null;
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

  private List<AssessmentScorePageResponse.ItemColumn> buildItemColumns(
      Assessment assessment, Map<String, Clo> cloMap) {
    List<AssessmentItem> items = assessment.getItems();
    if (items == null || items.isEmpty()) {
      return List.of();
    }
    List<AssessmentScorePageResponse.ItemColumn> columns = new ArrayList<>();
    for (AssessmentItem item : items) {
      if (item.getOutcomeMappings() == null) {
        continue;
      }
      for (OutcomeMapping mapping : item.getOutcomeMappings()) {
        Clo clo = cloMap.get(mapping.getCloId());
        columns.add(
            AssessmentScorePageResponse.ItemColumn.builder()
                .itemId(item.getId())
                .itemCode(item.getCode())
                .cloId(mapping.getCloId())
                .cloCode(clo != null ? clo.getCode() : null)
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
    Map<String, List<AssessmentScoreItemResponse>> byStudent = groupScoresByStudent(filtered);

    Set<String> exportedStudentIds =
        byStudent.keySet().stream()
            .filter(id -> id != null && !id.isBlank())
            .collect(Collectors.toCollection(LinkedHashSet::new));
    List<AssessmentCloResult> attainmentResults =
        loadAttainmentResultsBatch(assessment, exportedStudentIds);
    Map<String, Clo> cloMap = loadCloMap(collectOrderedCloIds(assessment));
    List<AssessmentScorePageResponse.CloColumn> cloColumns =
        buildCloColumns(assessment, cloMap, attainmentResults);
    Map<String, Map<String, AssessmentCloResult>> attainmentByStudentClo =
        indexResultsByStudentClo(attainmentResults);

    StringBuilder sb = new StringBuilder();
    appendCsvExportHeader(sb, columns, cloColumns);

    for (Map.Entry<String, List<AssessmentScoreItemResponse>> entry : byStudent.entrySet()) {
      List<AssessmentScoreItemResponse> studentScores = entry.getValue();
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

      Map<String, AssessmentCloResult> studentClos =
          attainmentByStudentClo.getOrDefault(entry.getKey(), Map.of());
      for (AssessmentScorePageResponse.CloColumn cloCol : cloColumns) {
        AssessmentCloResult acr = studentClos.get(cloCol.getCloId());
        sb.append(',').append(CsvUtils.escapeCsv(formatCloPercent(acr)));
        sb.append(',').append(CsvUtils.escapeCsv(formatCloOutcome(acr)));
      }
      sb.append("\r\n");
    }

    byte[] content = sb.toString().getBytes(StandardCharsets.UTF_8);
    String fileName = CsvUtils.sanitizeFileName(assessment.getCode(), "assessment") + "-scores.csv";
    return new AssessmentScoreTemplate(fileName, content);
  }

  private void appendCsvExportHeader(
      StringBuilder sb,
      List<ScoreColumn> columns,
      List<AssessmentScorePageResponse.CloColumn> cloColumns) {
    sb.append('\uFEFF'); // UTF-8 BOM
    sb.append("MaSV,HoTen");
    for (ScoreColumn col : columns) {
      sb.append(',').append(CsvUtils.escapeCsv(col.header()));
    }
    for (AssessmentScorePageResponse.CloColumn cloCol : cloColumns) {
      String label =
          cloCol.getCloCode() != null && !cloCol.getCloCode().isBlank()
              ? cloCol.getCloCode()
              : cloCol.getCloId();
      sb.append(',').append(CsvUtils.escapeCsv(label + " (%)"));
      sb.append(',').append(CsvUtils.escapeCsv(label + " (Kết quả)"));
    }
    sb.append("\r\n");
  }

  private String formatCloPercent(AssessmentCloResult acr) {
    if (acr == null || acr.getStatus() != ResultStatus.COMPUTED || acr.getValue() == null) {
      return "-";
    }
    return BigDecimal.valueOf(acr.getValue())
            .multiply(BigDecimal.valueOf(100))
            .setScale(2, RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString()
        + "%";
  }

  private String formatCloOutcome(AssessmentCloResult acr) {
    if (acr == null || acr.getStatus() == null) {
      return "-";
    }
    return switch (acr.getStatus()) {
      case INSUFFICIENT_DATA -> "Thiếu dữ liệu";
      case NOT_APPLICABLE -> "Không áp dụng";
      case COMPUTED ->
          Boolean.TRUE.equals(acr.getPassed())
              ? "Đạt"
              : Boolean.FALSE.equals(acr.getPassed()) ? "Chưa đạt" : "-";
    };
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

  private record BucketSpec(
      String label, BigDecimal minRatio, BigDecimal maxRatio, boolean inclusiveMax) {}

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
