package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AggregateResult;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.CloPiLink;
import com.hcmute.lms.lmsapi.document.Pi;
import com.hcmute.lms.lmsapi.document.Plo;
import com.hcmute.lms.lmsapi.document.StudentResult;
import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.enums.AggregateScopeType;
import com.hcmute.lms.lmsapi.enums.CalculationScope;
import com.hcmute.lms.lmsapi.enums.ResultInputSourceType;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.enums.ResultStatus;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.bson.types.ObjectId;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** Động cơ tính toán thuần cho Cấp độ 3 (PI), điều phối cùng {@link PloCalculationEngine}. */
@Slf4j
@Component
class ProgramOutcomeCalculationEngine {

  private final PloCalculationEngine ploCalculationEngine;

  @Autowired
  ProgramOutcomeCalculationEngine(PloCalculationEngine ploCalculationEngine) {
    this.ploCalculationEngine = ploCalculationEngine;
  }

  ProgramOutcomeCalculationEngine() {
    this(new PloCalculationEngine());
  }

  void computeProgramLevels(
      CalculationRun run,
      CalculationScope scope,
      String termId,
      String cohortLabel,
      String programVersionId,
      List<Pi> pis,
      List<Plo> plos,
      List<CloPiLink> links,
      Map<String, String> courseIdByCloId,
      Set<String> cohortStudentIds,
      List<StudentResult> allSectionCloResults,
      Map<String, Term> termMap,
      CourseCloCalculationEngine.CalculationAccumulator acc) {
    List<StudentResult> piResults =
        computeLevel3Pi(
            run,
            scope,
            termId,
            cohortLabel,
            programVersionId,
            pis,
            links,
            courseIdByCloId,
            cohortStudentIds,
            allSectionCloResults,
            termMap,
            acc);
    ploCalculationEngine.computeLevel4Plo(
        run,
        scope,
        termId,
        cohortLabel,
        programVersionId,
        pis,
        plos,
        cohortStudentIds,
        piResults,
        acc);
  }

  private List<StudentResult> computeLevel3Pi(
      CalculationRun run,
      CalculationScope scope,
      String termId,
      String cohortLabel,
      String programVersionId,
      List<Pi> pis,
      List<CloPiLink> links,
      Map<String, String> courseIdByCloId,
      Set<String> cohortStudentIds,
      List<StudentResult> allSectionCloResults,
      Map<String, Term> termMap,
      CourseCloCalculationEngine.CalculationAccumulator acc) {
    // Link cũ của đề cương đã ARCHIVED vẫn hợp lệ cho sinh viên chưa học lại.
    // Thiếu link cho một thế hệ thì đóng góp của môn đó bị thiếu (xem Mục 5
    // của đặc tả doc/dac-ta-tinh-pi-theo-lan-hoc-gan-nhat-va-the-he-clo.md), không tự suy theo mã
    // CLO.
    if (pis.isEmpty() || links.isEmpty() || cohortStudentIds.isEmpty()) {
      return List.of();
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
    Map<String, LatestAttemptSelector.AttemptGroup> attemptsByStudentAndCourse = new HashMap<>();
    for (StudentResult sr : allSectionCloResults) {
      String courseId = courseIdByCloId.get(sr.getSubjectId());
      if (courseId == null || sr.getSyllabusId() == null || sr.getSectionId() == null) {
        continue;
      }
      String attemptKey = sr.getStudentId() + ":" + sr.getSectionId();
      attemptsByStudentAndCourse
          .computeIfAbsent(
              sr.getStudentId() + ":" + courseId,
              k -> new LatestAttemptSelector.AttemptGroup(sr.getStudentId()))
          .add(sr, attemptKey);
    }

    Map<String, StudentResult> latestCloByStudentAndClo = new HashMap<>();
    Map<String, Set<String>> chosenSyllabiByStudent = new HashMap<>();
    Map<String, Set<String>> latestSyllabiByStudent = new HashMap<>();
    for (LatestAttemptSelector.AttemptGroup group : attemptsByStudentAndCourse.values()) {
      String latestByTimeKey = group.latestKeyByTime(termMap);
      if (latestByTimeKey == null) {
        continue;
      }
      latestSyllabiByStudent
          .computeIfAbsent(group.studentId(), k -> new HashSet<>())
          .add(group.syllabusOfAttempt(latestByTimeKey));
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
              || LatestAttemptSelector.isLaterAttempt(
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
    AggregateScopeType scopeType =
        scope == CalculationScope.COHORT ? AggregateScopeType.COHORT : AggregateScopeType.PROGRAM;

    List<StudentResult> allPiResults = new ArrayList<>();
    for (Pi pi : pis) {
      List<CloPiLink> piLinks = linksByPi.getOrDefault(pi.getId(), List.of());
      if (piLinks.isEmpty()) {
        continue;
      }
      double threshold =
          PloCalculationEngine.requireValidThreshold("PI", pi.getCode(), pi.getPassThreshold());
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
                  .termId(termId)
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
                  termId,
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
                  .termId(termId)
                  .build(),
              cohortStudentIds.size(),
              batchResults,
              threshold,
              programVersionId);
      acc.aggregateResults.add(agg);
    }
    return allPiResults;
  }
}
