package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AggregateResult;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CloPiLink;
import com.hcmute.lms.lmsapi.document.Pi;
import com.hcmute.lms.lmsapi.document.Plo;
import com.hcmute.lms.lmsapi.document.StudentResult;
import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.dto.CalculationRunRequest;
import com.hcmute.lms.lmsapi.enums.AggregateScopeType;
import com.hcmute.lms.lmsapi.enums.CalculationScope;
import com.hcmute.lms.lmsapi.enums.ResultInputSourceType;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.enums.ResultStatus;
import com.hcmute.lms.lmsapi.enums.VerificationStatus;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.repository.CloPiLinkRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.PiRepository;
import com.hcmute.lms.lmsapi.repository.PloRepository;
import com.hcmute.lms.lmsapi.util.TermOrderingUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.BulkOperations;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

/** Động cơ tính toán Cấp độ 3 (PI) và Cấp độ 4 (PLO) cùng ghi lô kết quả đo lường. */
@Slf4j
@Component
@RequiredArgsConstructor
class ProgramOutcomeCalculationEngine {

  private static final int BULK_INSERT_BATCH_SIZE = 2000;

  private final CloPiLinkRepository cloPiLinkRepository;
  private final PiRepository piRepository;
  private final PloRepository ploRepository;
  private final CloRepository cloRepository;
  private final MongoTemplate mongoTemplate;

  void computeProgramLevels(
      CalculationRun run,
      CalculationRunRequest request,
      String programVersionId,
      Set<String> cohortStudentIds,
      List<StudentResult> allSectionCloResults,
      Map<String, Term> termMap,
      CourseCloCalculationEngine.CalculationAccumulator acc) {
    List<Pi> pis = piRepository.findByProgramVersionIdOrderByCodeAsc(programVersionId);
    List<StudentResult> piResults =
        computeLevel3Pi(
            run,
            request,
            programVersionId,
            pis,
            cohortStudentIds,
            allSectionCloResults,
            termMap,
            acc);
    computeLevel4Plo(run, request, programVersionId, pis, cohortStudentIds, piResults, acc);
  }

  <T> void bulkInsertInBatches(List<T> documents, Class<T> entityClass) {
    if (documents == null || documents.isEmpty()) {
      return;
    }
    for (int i = 0; i < documents.size(); i += BULK_INSERT_BATCH_SIZE) {
      int end = Math.min(i + BULK_INSERT_BATCH_SIZE, documents.size());
      mongoTemplate
          .bulkOps(BulkOperations.BulkMode.UNORDERED, entityClass)
          .insert(documents.subList(i, end))
          .execute();
    }
  }

  private List<StudentResult> computeLevel3Pi(
      CalculationRun run,
      CalculationRunRequest request,
      String programVersionId,
      List<Pi> pis,
      Set<String> cohortStudentIds,
      List<StudentResult> allSectionCloResults,
      Map<String, Term> termMap,
      CourseCloCalculationEngine.CalculationAccumulator acc) {
    // Chỉ link đã VERIFIED mới được dùng tính PI chính thức; link cũ của đề cương đã ARCHIVED vẫn
    // hợp lệ
    // cho sinh viên chưa học lại. Thiếu link cho một thế hệ thì đóng góp của môn đó bị thiếu (xem
    // Mục 5
    // của đặc tả doc/dac-ta-tinh-pi-theo-lan-hoc-gan-nhat-va-the-he-clo.md), không tự suy theo mã
    // CLO.
    List<CloPiLink> links =
        cloPiLinkRepository.findByProgramVersionId(programVersionId).stream()
            .filter(
                link ->
                    link.getVerification() != null
                        && link.getVerification().getStatus() == VerificationStatus.VERIFIED
                        && link.getWeight() != null
                        && link.getWeight() > 0)
            .toList();
    if (pis.isEmpty() || links.isEmpty() || cohortStudentIds.isEmpty()) {
      return List.of();
    }

    // Môn học của từng CLO (qua clos.courseId) để gom lần học theo (sinh viên, môn). Kết quả CLO
    // cấp 2
    // chỉ mang syllabusId/sectionId/termId, không mang courseId, nên phải tra qua cloId. CLO không
    // tra
    // được courseId thì không xác định được lần học theo môn và bị loại khỏi phép chọn LATEST.
    Map<String, String> courseIdByCloId = new HashMap<>();
    {
      Set<String> cloIds = new HashSet<>();
      for (StudentResult sr : allSectionCloResults) {
        if (sr.getSubjectId() != null) {
          cloIds.add(sr.getSubjectId());
        }
      }
      if (!cloIds.isEmpty()) {
        for (Clo clo : cloRepository.findAllById(cloIds)) {
          if (clo.getCourseId() != null && !clo.getCourseId().isBlank()) {
            courseIdByCloId.put(clo.getId(), clo.getCourseId());
          }
        }
      }
    }

    // Chọn đúng một lần học gần nhất (LATEST) cho mỗi cặp (sinh viên, môn) trong phạm vi của lần
    // chạy.
    // Một lần học được nhận diện bằng (sectionId): cùng một môn ở hai học kỳ (hoặc hai lớp) khác
    // nhau
    // là hai lần học khác nhau. Khi học lại bằng đề cương mới, syllabusId của lần học sau khác
    // trước
    // nhưng courseId vẫn là cùng một môn, nên hai thế hệ được gom đúng vào một khóa (sinh viên,
    // môn)
    // và chỉ giữ lần học mới nhất. Nếu lần học gần nhất chỉ có INSUFFICIENT_DATA thì môn đó không
    // đóng
    // góp vào PI (không fallback về lần học cũ) — xem Mục 3.3 của đặc tả.
    Map<String, AttemptGroup> attemptsByStudentAndCourse = new HashMap<>();
    for (StudentResult sr : allSectionCloResults) {
      String courseId = courseIdByCloId.get(sr.getSubjectId());
      if (courseId == null || sr.getSyllabusId() == null || sr.getSectionId() == null) {
        continue;
      }
      String attemptKey = sr.getStudentId() + ":" + sr.getSectionId();
      attemptsByStudentAndCourse
          .computeIfAbsent(
              sr.getStudentId() + ":" + courseId,
              k -> new AttemptGroup(sr.getStudentId(), courseId))
          .add(sr, attemptKey);
    }

    // Chỉ kết quả COMPUTED của đúng lần học được chọn mới được dùng tính PI. Lần học được chọn là
    // lần
    // mới nhất theo thời gian; nếu lần mới nhất đó không có kết quả COMPUTED nào thì (sinh viên,
    // môn)
    // đó không có đóng góp vào PI trong lần chạy này — tuyệt đối không fallback về lần học cũ hơn
    // (Mục 3.3 của đặc tả, AC-PI-05).
    Map<String, StudentResult> latestCloByStudentAndClo = new HashMap<>();
    // studentId -> tập syllabusId đã chọn (LATEST): dùng để lọc link áp dụng và đếm requiredCount.
    Map<String, Set<String>> chosenSyllabiByStudent = new HashMap<>();
    // studentId -> các syllabus đã có ít nhất một kết quả mà lần học mới nhất (kể cả
    // INSUFFICIENT_DATA)
    // thuộc về: dùng để requiredCount vẫn tính các link của thế hệ mới nhất khi lần đó thiếu dữ
    // liệu,
    // thay vì rơi về đếm link của thế hệ cũ đã bị thay thế (AC-PI-05).
    Map<String, Set<String>> latestSyllabiByStudent = new HashMap<>();
    for (AttemptGroup group : attemptsByStudentAndCourse.values()) {
      String latestByTimeKey = group.latestKeyByTime(termMap);
      if (latestByTimeKey == null) {
        continue;
      }
      latestSyllabiByStudent
          .computeIfAbsent(group.studentId(), k -> new HashSet<>())
          .add(group.syllabusOfAttempt(latestByTimeKey));
      // Chỉ chọn lần học mới nhất theo thời gian, và chỉ khi chính lần đó có ít nhất một COMPUTED.
      // Nếu lần mới nhất thiếu dữ liệu thì không chọn lần cũ hơn thay thế.
      String chosenKey = group.hasComputedInAttempt(latestByTimeKey) ? latestByTimeKey : null;
      if (chosenKey == null) {
        continue;
      }
      chosenSyllabiByStudent
          .computeIfAbsent(group.studentId(), k -> new HashSet<>())
          .add(group.syllabusOfAttempt(chosenKey));
      for (StudentResult sr : group.resultsOfAttempt(chosenKey)) {
        if (sr.getStatus() == ResultStatus.COMPUTED && sr.getValue() != null) {
          String key = sr.getStudentId() + ":" + sr.getSubjectId();
          StudentResult existing = latestCloByStudentAndClo.get(key);
          if (existing == null
              || isLaterAttempt(
                  sr.getTermId(),
                  sr.getSectionId(),
                  existing.getTermId(),
                  existing.getSectionId(),
                  termMap)) {
            latestCloByStudentAndClo.put(key, sr);
          }
        }
      }
    }

    // Cảnh báo độ phủ (Mục 5.1 của đặc tả): syllabus đã chọn làm lần học LATEST cho một sinh viên
    // mà
    // chưa có link VERIFIED nào trong CTĐT của sinh viên đó. Tín hiệu máy đọc được là
    // INSUFFICIENT_DATA + completeness.availableCount = 0 ở tầng PI; dòng log này là tín hiệu cho
    // vận
    // hành (chưa có trường warnings trong CalculationRunResponse nên không thêm schema trong đợt
    // này).
    {
      Set<String> linkedSyllabusIds =
          links.stream().map(CloPiLink::getSyllabusId).collect(Collectors.toSet());
      for (Map.Entry<String, Set<String>> e : chosenSyllabiByStudent.entrySet()) {
        for (String syllabusId : e.getValue()) {
          if (!linkedSyllabusIds.contains(syllabusId)) {
            log.warn(
                "PI coverage gap: run={} student={} programVersion={} syllabus={} has no VERIFIED"
                    + " CLO-PI links; its CLO contributions to PI are skipped",
                run.getId(),
                e.getKey(),
                programVersionId,
                syllabusId);
          }
        }
      }
    }

    Map<String, List<CloPiLink>> linksByPi =
        links.stream().collect(Collectors.groupingBy(CloPiLink::getPiId));
    String cohortLabel = resolveCohortLabel(request);
    AggregateScopeType scopeType =
        request.getScope() == CalculationScope.COHORT
            ? AggregateScopeType.COHORT
            : AggregateScopeType.PROGRAM;

    List<StudentResult> allPiResults = new ArrayList<>();
    for (Pi pi : pis) {
      List<CloPiLink> piLinks = linksByPi.getOrDefault(pi.getId(), List.of());
      if (piLinks.isEmpty()) {
        continue;
      }
      double threshold =
          pi.getPassThreshold() != null
              ? pi.getPassThreshold()
              : CourseCloCalculationEngine.DEFAULT_PASS_THRESHOLD;
      List<StudentResult> batchResults = new ArrayList<>();

      for (String studentId : cohortStudentIds) {
        // Link áp dụng cho sinh viên này: chỉ các link thuộc syllabus của lần học LATEST đã chọn
        // của
        // từng môn. Sinh viên chỉ học một thế hệ chỉ thấy link của thế hệ đó; sinh viên học lại
        // bằng
        // đề cương mới chỉ thấy link mới. requiredCount đếm đúng tập này (kể cả khi lần học mới
        // nhất
        // thiếu dữ liệu — khi đó dùng syllabus của lần mới nhất theo thời gian, không rơi về thế hệ
        // cũ).
        Set<String> chosen = chosenSyllabiByStudent.getOrDefault(studentId, Set.of());
        Set<String> latest = latestSyllabiByStudent.getOrDefault(studentId, Set.of());
        List<CloPiLink> applicableLinks =
            piLinks.stream()
                .filter(
                    link ->
                        chosen.contains(link.getSyllabusId())
                            || latest.contains(link.getSyllabusId()))
                .toList();
        int requiredCount = applicableLinks.size();

        double weightedSum = 0.0;
        double weightDenom = 0.0;
        List<StudentResult.ResultInput> inputs = new ArrayList<>();

        for (CloPiLink link : applicableLinks) {
          StudentResult cloRes = latestCloByStudentAndClo.get(studentId + ":" + link.getCloId());
          if (cloRes != null && cloRes.getValue() != null && link.getWeight() > 0) {
            weightedSum += link.getWeight() * cloRes.getValue();
            weightDenom += link.getWeight();
            inputs.add(
                StudentResult.ResultInput.builder()
                    .sourceType(ResultInputSourceType.STUDENT_RESULT)
                    .refId(cloRes.getId())
                    .normalizedValue(cloRes.getValue())
                    .weight(link.getWeight())
                    .build());
          }
        }

        StudentResult sr;
        if (weightDenom > 0.0) {
          double value = CourseCloCalculationEngine.clamp01(weightedSum / weightDenom);
          sr =
              StudentResult.builder()
                  .id(new ObjectId().toHexString())
                  .runId(run.getId())
                  .level(ResultLevel.PI)
                  .subjectId(pi.getId())
                  .sectionId(null)
                  .assessmentId(null)
                  .studentId(studentId)
                  .termId(request.getTermId())
                  .status(ResultStatus.COMPUTED)
                  .value(value)
                  .passThreshold(threshold)
                  .passed(value >= threshold)
                  .completeness(
                      StudentResult.Completeness.builder()
                          .requiredCount(requiredCount)
                          .availableCount(inputs.size())
                          .ratio(requiredCount > 0 ? (double) inputs.size() / requiredCount : 0.0)
                          .build())
                  .inputs(inputs)
                  .programVersionId(programVersionId)
                  .build();
        } else {
          sr =
              CourseCloCalculationEngine.insufficientResult(
                  run.getId(),
                  ResultLevel.PI,
                  pi.getId(),
                  null,
                  null,
                  studentId,
                  request.getTermId(),
                  threshold,
                  requiredCount,
                  programVersionId,
                  null);
        }
        batchResults.add(sr);
      }

      acc.studentResults.addAll(batchResults);
      allPiResults.addAll(batchResults);

      AggregateResult agg =
          CourseCloCalculationEngine.buildAggregate(
              run.getId(),
              ResultLevel.PI,
              pi.getId(),
              null,
              null,
              AggregateResult.Scope.builder()
                  .type(scopeType)
                  .refId(programVersionId)
                  .cohort(cohortLabel)
                  .termId(request.getTermId())
                  .build(),
              cohortStudentIds.size(),
              batchResults,
              threshold,
              programVersionId);
      acc.aggregateResults.add(agg);
    }
    return allPiResults;
  }

  private void computeLevel4Plo(
      CalculationRun run,
      CalculationRunRequest request,
      String programVersionId,
      List<Pi> pis,
      Set<String> cohortStudentIds,
      List<StudentResult> piResults,
      CourseCloCalculationEngine.CalculationAccumulator acc) {
    List<Plo> plos = ploRepository.findByProgramVersionIdOrderByCodeAsc(programVersionId);
    if (plos.isEmpty() || pis.isEmpty() || cohortStudentIds.isEmpty()) {
      return;
    }

    Map<String, List<Pi>> pisByPlo = pis.stream().collect(Collectors.groupingBy(Pi::getPloId));
    Map<String, StudentResult> piResByStudentAndPi = new HashMap<>();
    for (StudentResult sr : piResults) {
      if (sr.getStatus() == ResultStatus.COMPUTED) {
        piResByStudentAndPi.put(sr.getStudentId() + ":" + sr.getSubjectId(), sr);
      }
    }

    String cohortLabel = resolveCohortLabel(request);
    AggregateScopeType scopeType =
        request.getScope() == CalculationScope.COHORT
            ? AggregateScopeType.COHORT
            : AggregateScopeType.PROGRAM;

    for (Plo plo : plos) {
      List<Pi> childPis = pisByPlo.getOrDefault(plo.getId(), List.of());
      if (childPis.isEmpty()) {
        continue;
      }
      double weightSum =
          childPis.stream().mapToDouble(p -> p.getWeight() != null ? p.getWeight() : 0.0).sum();
      if (Math.abs(weightSum - 1.0) > CourseCloCalculationEngine.WEIGHT_TOLERANCE) {
        throw new BusinessRuleViolationException(
            "Tổng trọng số các PI thuộc PLO "
                + plo.getCode()
                + " phải bằng 1.0 (hiện tại: "
                + weightSum
                + ")");
      }

      double threshold =
          plo.getPassThreshold() != null
              ? plo.getPassThreshold()
              : CourseCloCalculationEngine.DEFAULT_PASS_THRESHOLD;
      List<StudentResult> batchResults = new ArrayList<>();

      for (String studentId : cohortStudentIds) {
        double weightedSum = 0.0;
        double weightDenom = 0.0;
        List<StudentResult.ResultInput> inputs = new ArrayList<>();

        for (Pi pi : childPis) {
          StudentResult piRes = piResByStudentAndPi.get(studentId + ":" + pi.getId());
          double w = pi.getWeight() != null ? pi.getWeight() : 0.0;
          if (piRes != null && piRes.getValue() != null && w > 0) {
            weightedSum += w * piRes.getValue();
            weightDenom += w;
            inputs.add(
                StudentResult.ResultInput.builder()
                    .sourceType(ResultInputSourceType.STUDENT_RESULT)
                    .refId(piRes.getId())
                    .normalizedValue(piRes.getValue())
                    .weight(w)
                    .build());
          }
        }

        StudentResult sr;
        if (weightDenom > 0.0) {
          double value = CourseCloCalculationEngine.clamp01(weightedSum / weightDenom);
          sr =
              StudentResult.builder()
                  .id(new ObjectId().toHexString())
                  .runId(run.getId())
                  .level(ResultLevel.PLO)
                  .subjectId(plo.getId())
                  .sectionId(null)
                  .assessmentId(null)
                  .studentId(studentId)
                  .termId(request.getTermId())
                  .status(ResultStatus.COMPUTED)
                  .value(value)
                  .passThreshold(threshold)
                  .passed(value >= threshold)
                  .completeness(
                      StudentResult.Completeness.builder()
                          .requiredCount(childPis.size())
                          .availableCount(inputs.size())
                          .ratio((double) inputs.size() / childPis.size())
                          .build())
                  .inputs(inputs)
                  .programVersionId(programVersionId)
                  .build();
        } else {
          sr =
              CourseCloCalculationEngine.insufficientResult(
                  run.getId(),
                  ResultLevel.PLO,
                  plo.getId(),
                  null,
                  null,
                  studentId,
                  request.getTermId(),
                  threshold,
                  childPis.size(),
                  programVersionId,
                  null);
        }
        batchResults.add(sr);
      }

      acc.studentResults.addAll(batchResults);

      AggregateResult agg =
          CourseCloCalculationEngine.buildAggregate(
              run.getId(),
              ResultLevel.PLO,
              plo.getId(),
              null,
              null,
              AggregateResult.Scope.builder()
                  .type(scopeType)
                  .refId(programVersionId)
                  .cohort(cohortLabel)
                  .termId(request.getTermId())
                  .build(),
              cohortStudentIds.size(),
              batchResults,
              threshold,
              programVersionId);
      acc.aggregateResults.add(agg);
    }
  }

  private boolean isLaterTerm(
      String candidateTermId, String currentTermId, Map<String, Term> termMap) {
    if (candidateTermId == null) {
      return false;
    }
    if (currentTermId == null) {
      return true;
    }
    Term cand = termMap.get(candidateTermId);
    Term curr = termMap.get(currentTermId);
    if (cand != null && curr != null) {
      return TermOrderingUtils.compare(cand, curr) > 0;
    }
    return candidateTermId.compareTo(currentTermId) > 0;
  }

  /** So sánh hai lần học theo (học kỳ, sectionId) để chọn lần học mới nhất một cách ổn định. */
  private boolean isLaterAttempt(
      String candidateTermId,
      String candidateSectionId,
      String currentTermId,
      String currentSectionId,
      Map<String, Term> termMap) {
    if (isLaterTerm(candidateTermId, currentTermId, termMap)) {
      return true;
    }
    if (currentTermId != null && !currentTermId.equals(candidateTermId)) {
      return false;
    }
    // Cùng học kỳ (hoặc candidate không có termId): tie-break ổn định bằng sectionId lớn hơn.
    if (candidateSectionId == null) {
      return false;
    }
    if (currentSectionId == null) {
      return true;
    }
    return candidateSectionId.compareTo(currentSectionId) > 0;
  }

  /**
   * Gom các kết quả CLO của một cặp (sinh viên, môn) theo từng lần học (sectionId). Mỗi lần học giữ
   * termId/syllabusId mới nhất quan sát được và danh sách kết quả của chính lần học đó, đủ để chọn
   * lần học gần nhất theo thời gian (kể cả khi chỉ INSUFFICIENT_DATA) và lần học gần nhất có
   * COMPUTED.
   */
  private static final class AttemptGroup {

    private final String studentId;
    private final String courseId;
    private final Map<String, List<StudentResult>> resultsByAttempt = new HashMap<>();
    private final Map<String, StudentResult> representativeByAttempt = new HashMap<>();

    AttemptGroup(String studentId, String courseId) {
      this.studentId = studentId;
      this.courseId = courseId;
    }

    String studentId() {
      return studentId;
    }

    void add(StudentResult sr, String attemptKey) {
      resultsByAttempt.computeIfAbsent(attemptKey, k -> new ArrayList<>()).add(sr);
      StudentResult current = representativeByAttempt.get(attemptKey);
      if (current == null
          || isAttemptRepresentativeLater(sr.getTermId(), current.getTermId(), null, null)) {
        representativeByAttempt.put(attemptKey, sr);
      }
    }

    List<StudentResult> resultsOfAttempt(String attemptKey) {
      return resultsByAttempt.getOrDefault(attemptKey, List.of());
    }

    String syllabusOfAttempt(String attemptKey) {
      StudentResult rep = representativeByAttempt.get(attemptKey);
      return rep != null ? rep.getSyllabusId() : null;
    }

    /**
     * Khóa lần học mới nhất theo thời gian, bất kể trạng thái kết quả; null nếu không có lần học
     * nào.
     */
    String latestKeyByTime(Map<String, Term> termMap) {
      String bestKey = null;
      StudentResult best = null;
      for (Map.Entry<String, StudentResult> e : representativeByAttempt.entrySet()) {
        StudentResult cand = e.getValue();
        if (best == null
            || isAttemptLater(cand, best, termMap)
            || (isSameAttemptTime(cand, best, termMap)
                && cand.getSectionId() != null
                && best.getSectionId() != null
                && cand.getSectionId().compareTo(best.getSectionId()) > 0)) {
          best = cand;
          bestKey = e.getKey();
        }
      }
      return bestKey;
    }

    /** True nếu lần học này có ít nhất một kết quả COMPUTED. */
    boolean hasComputedInAttempt(String attemptKey) {
      return resultsByAttempt.getOrDefault(attemptKey, List.of()).stream()
          .anyMatch(r -> r.getStatus() == ResultStatus.COMPUTED);
    }

    /**
     * Khóa lần học mới nhất có ít nhất một kết quả COMPUTED; null nếu không có lần học nào như vậy.
     */
    String latestKeyWithComputed(Map<String, Term> termMap) {
      String bestKey = null;
      StudentResult best = null;
      for (Map.Entry<String, List<StudentResult>> e : resultsByAttempt.entrySet()) {
        boolean hasComputed =
            e.getValue().stream().anyMatch(r -> r.getStatus() == ResultStatus.COMPUTED);
        if (!hasComputed) {
          continue;
        }
        StudentResult cand = representativeByAttempt.get(e.getKey());
        if (best == null
            || isAttemptLater(cand, best, termMap)
            || (isSameAttemptTime(cand, best, termMap)
                && cand.getSectionId() != null
                && best.getSectionId() != null
                && cand.getSectionId().compareTo(best.getSectionId()) > 0)) {
          best = cand;
          bestKey = e.getKey();
        }
      }
      return bestKey;
    }

    private boolean isAttemptLater(
        StudentResult cand, StudentResult best, Map<String, Term> termMap) {
      return isLaterByTerm(cand.getTermId(), best.getTermId(), termMap);
    }

    private boolean isSameAttemptTime(StudentResult a, StudentResult b, Map<String, Term> termMap) {
      if (a.getTermId() == null || b.getTermId() == null) {
        return a.getTermId() == null && b.getTermId() == null;
      }
      Term ta = termMap.get(a.getTermId());
      Term tb = termMap.get(b.getTermId());
      if (ta != null && tb != null) {
        return TermOrderingUtils.compare(ta, tb) == 0;
      }
      return a.getTermId().equals(b.getTermId());
    }

    private boolean isAttemptRepresentativeLater(
        String candidateTermId, String currentTermId, Void unused1, Void unused2) {
      if (candidateTermId == null) {
        return false;
      }
      if (currentTermId == null) {
        return true;
      }
      return candidateTermId.compareTo(currentTermId) > 0;
    }

    private boolean isLaterByTerm(
        String candidateTermId, String currentTermId, Map<String, Term> termMap) {
      if (candidateTermId == null) {
        return false;
      }
      if (currentTermId == null) {
        return true;
      }
      Term cand = termMap.get(candidateTermId);
      Term curr = termMap.get(currentTermId);
      if (cand != null && curr != null) {
        return TermOrderingUtils.compare(cand, curr) > 0;
      }
      return candidateTermId.compareTo(currentTermId) > 0;
    }
  }

  private String resolveCohortLabel(CalculationRunRequest request) {
    List<String> cohorts = CalculationServiceImpl.safeList(request.getCohorts());
    return cohorts.isEmpty() ? null : String.join(",", cohorts);
  }
}
