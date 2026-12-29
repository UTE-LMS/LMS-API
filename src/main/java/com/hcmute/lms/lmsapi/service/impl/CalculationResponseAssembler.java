package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AggregateResult;
import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.Course;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Program;
import com.hcmute.lms.lmsapi.document.ProgramVersion;
import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.document.StudentResult;
import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.dto.calculation.AggregateResultResponse;
import com.hcmute.lms.lmsapi.dto.calculation.CalculationRunResponse;
import com.hcmute.lms.lmsapi.dto.calculation.ExcludedStudentResponse;
import com.hcmute.lms.lmsapi.dto.calculation.StudentResultResponse;
import com.hcmute.lms.lmsapi.enums.StudentStatus;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.CourseRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.PiRepository;
import com.hcmute.lms.lmsapi.repository.PloRepository;
import com.hcmute.lms.lmsapi.repository.ProgramRepository;
import com.hcmute.lms.lmsapi.repository.ProgramVersionRepository;
import com.hcmute.lms.lmsapi.repository.StudentRepository;
import com.hcmute.lms.lmsapi.repository.TermRepository;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Helper nạp ngữ cảnh tham chiếu theo lô và lắp ghép DTO kết quả đo lường. */
@Component
@RequiredArgsConstructor
class CalculationResponseAssembler {

  private final CourseSectionRepository courseSectionRepository;
  private final CourseRepository courseRepository;
  private final ProgramVersionRepository programVersionRepository;
  private final ProgramRepository programRepository;
  private final AssessmentRepository assessmentRepository;
  private final CloRepository cloRepository;
  private final PiRepository piRepository;
  private final PloRepository ploRepository;
  private final StudentRepository studentRepository;
  private final TermRepository termRepository;

  List<CalculationRunResponse> toRunResponses(
      List<CalculationRun> runs,
      Map<String, Long> studentCounts,
      Map<String, Long> aggregateCounts) {
    if (runs == null || runs.isEmpty()) {
      return List.of();
    }
    List<String> pvIds = runs.stream().map(CalculationRun::getProgramVersionId).toList();
    List<String> sectionIds =
        runs.stream()
            .map(CalculationRun::getScopeRef)
            .filter(Objects::nonNull)
            .flatMap(ref -> CalculationServiceImpl.safeList(ref.getSectionIds()).stream())
            .toList();
    List<String> termIds =
        runs.stream()
            .map(CalculationRun::getScopeRef)
            .filter(Objects::nonNull)
            .map(CalculationRun.ScopeRef::getTermId)
            .toList();
    List<String> courseIds =
        runs.stream()
            .map(CalculationRun::getScopeRef)
            .filter(Objects::nonNull)
            .flatMap(ref -> CalculationServiceImpl.safeList(ref.getCourseIds()).stream())
            .toList();

    ResultContext ctx = loadResultContext(pvIds, sectionIds, termIds, courseIds, List.of());

    return runs.stream()
        .map(
            run -> {
              ProgramVersion pv = resolveProgramVersion(ctx, run.getProgramVersionId());
              Program program = resolveProgram(ctx, pv);
              CalculationRun.ScopeRef scopeRef = run.getScopeRef();
              List<String> runSectionIds =
                  scopeRef != null
                      ? CalculationServiceImpl.safeList(scopeRef.getSectionIds())
                      : List.of();
              List<CourseSection> runSections =
                  runSectionIds.stream()
                      .map(id -> resolveSection(ctx, id))
                      .filter(Objects::nonNull)
                      .toList();
              List<String> sectionCodes =
                  runSections.stream()
                      .map(CourseSection::getCode)
                      .filter(CalculationServiceImpl::hasText)
                      .toList();

              String resolvedTermId = scopeRef != null ? scopeRef.getTermId() : null;
              if (!CalculationServiceImpl.hasText(resolvedTermId)) {
                Set<String> sectionTermIds =
                    runSections.stream()
                        .map(CourseSection::getTermId)
                        .filter(CalculationServiceImpl::hasText)
                        .collect(Collectors.toCollection(LinkedHashSet::new));
                if (sectionTermIds.size() == 1) {
                  resolvedTermId = sectionTermIds.iterator().next();
                }
              }
              Term term = resolveTerm(ctx, resolvedTermId);

              Set<String> runCourseIds =
                  scopeRef != null
                      ? CalculationServiceImpl.safeList(scopeRef.getCourseIds()).stream()
                          .filter(CalculationServiceImpl::hasText)
                          .collect(Collectors.toCollection(LinkedHashSet::new))
                      : new LinkedHashSet<>();
              if (runCourseIds.isEmpty()) {
                runSections.stream()
                    .map(CourseSection::getCourseId)
                    .filter(CalculationServiceImpl::hasText)
                    .forEach(runCourseIds::add);
              }
              Course singleCourse =
                  runCourseIds.size() == 1
                      ? resolveCourse(ctx, runCourseIds.iterator().next())
                      : null;

              return CalculationRunResponse.builder()
                  .id(run.getId())
                  .scope(run.getScope())
                  .scopeRef(toScopeRefDto(run.getScopeRef()))
                  .lockKey(run.getLockKey())
                  .programVersionId(run.getProgramVersionId())
                  .programCode(program != null ? program.getCode() : null)
                  .programName(program != null ? program.getName() : null)
                  .programVersion(pv != null ? pv.getVersion() : null)
                  .termCode(term != null ? term.getCode() : null)
                  .sectionCodes(sectionCodes)
                  .courseCode(singleCourse != null ? singleCourse.getCode() : null)
                  .courseName(singleCourse != null ? singleCourse.getName() : null)
                  .syllabusIds(run.getSyllabusIds())
                  .official(run.isOfficial())
                  .dataSnapshot(toDataSnapshotDto(run.getDataSnapshot()))
                  .eligibilitySummary(toEligibilitySummaryDto(run.getEligibilitySummary()))
                  .stale(run.isStale())
                  .staleReason(run.getStaleReason())
                  .status(run.getStatus())
                  .errorMessage(run.getErrorMessage())
                  .triggeredBy(run.getTriggeredBy())
                  .startedAt(run.getStartedAt())
                  .finishedAt(run.getFinishedAt())
                  .studentResultCount(studentCounts.getOrDefault(run.getId(), 0L))
                  .aggregateResultCount(aggregateCounts.getOrDefault(run.getId(), 0L))
                  .build();
            })
        .toList();
  }

  List<StudentResultResponse> toStudentResultResponses(List<StudentResult> results) {
    if (results == null || results.isEmpty()) {
      return List.of();
    }
    Map<String, String> studentRefs = loadStudentRefs(results);
    Map<String, String> subjectCodes =
        loadSubjectCodes(results.stream().map(StudentResult::getSubjectId).toList());
    ResultContext ctx =
        loadResultContext(
            results.stream().map(StudentResult::getProgramVersionId).toList(),
            results.stream().map(StudentResult::getSectionId).toList(),
            results.stream().map(StudentResult::getTermId).toList(),
            List.of(),
            results.stream().map(StudentResult::getAssessmentId).toList());
    return results.stream()
        .map(
            r -> {
              ProgramVersion pv = resolveProgramVersion(ctx, r.getProgramVersionId());
              Program program = resolveProgram(ctx, pv);
              CourseSection section = resolveSection(ctx, r.getSectionId());
              Course course = resolveCourse(ctx, section != null ? section.getCourseId() : null);
              String termId =
                  CalculationServiceImpl.hasText(r.getTermId())
                      ? r.getTermId()
                      : (section != null ? section.getTermId() : null);
              Term term = resolveTerm(ctx, termId);
              Assessment assessment = resolveAssessment(ctx, r.getAssessmentId());
              return StudentResultResponse.builder()
                  .id(r.getId())
                  .runId(r.getRunId())
                  .level(r.getLevel())
                  .subjectId(r.getSubjectId())
                  .subjectCode(subjectCodes.get(r.getSubjectId()))
                  .sectionId(r.getSectionId())
                  .sectionCode(section != null ? section.getCode() : null)
                  .courseCode(course != null ? course.getCode() : null)
                  .courseName(course != null ? course.getName() : null)
                  .assessmentId(r.getAssessmentId())
                  .assessmentName(assessment != null ? assessment.getName() : null)
                  .assessmentType(assessment != null ? assessment.getType() : null)
                  .studentId(r.getStudentId())
                  .studentCode(studentRefs.get(r.getStudentId()))
                  .termId(r.getTermId())
                  .termCode(term != null ? term.getCode() : null)
                  .status(r.getStatus())
                  .value(r.getValue())
                  .passThreshold(r.getPassThreshold())
                  .passed(r.getPassed())
                  .completeness(toCompletenessDto(r.getCompleteness()))
                  .inputs(toResultInputDtos(r.getInputs()))
                  .programVersionId(r.getProgramVersionId())
                  .programCode(program != null ? program.getCode() : null)
                  .programName(program != null ? program.getName() : null)
                  .programVersion(pv != null ? pv.getVersion() : null)
                  .syllabusId(r.getSyllabusId())
                  .build();
            })
        .toList();
  }

  List<AggregateResultResponse> toAggregateResponses(List<AggregateResult> results) {
    if (results == null || results.isEmpty()) {
      return List.of();
    }
    Map<String, String> subjectCodes =
        loadSubjectCodes(results.stream().map(AggregateResult::getSubjectId).toList());
    ResultContext ctx =
        loadResultContext(
            results.stream().map(AggregateResult::getProgramVersionId).toList(),
            results.stream().map(AggregateResult::getSectionId).toList(),
            results.stream()
                .map(r -> r.getScope() != null ? r.getScope().getTermId() : null)
                .toList(),
            List.of(),
            results.stream().map(AggregateResult::getAssessmentId).toList());
    return results.stream()
        .map(r -> toAggregateResponse(r, subjectCodes.get(r.getSubjectId()), ctx))
        .toList();
  }

  private AggregateResultResponse toAggregateResponse(
      AggregateResult r, String subjectCode, ResultContext ctx) {
    int enrolled =
        r.getCounts() != null && r.getCounts().getEnrolled() != null
            ? r.getCounts().getEnrolled()
            : 0;
    int passed =
        r.getCounts() != null && r.getCounts().getPassed() != null ? r.getCounts().getPassed() : 0;
    int failed =
        r.getCounts() != null && r.getCounts().getFailed() != null ? r.getCounts().getFailed() : 0;
    int evaluated = passed + failed;
    int insufficient = Math.max(0, enrolled - evaluated);
    Double passRateOfEnrolled = enrolled > 0 ? (double) passed / enrolled : null;

    ProgramVersion pv = resolveProgramVersion(ctx, r.getProgramVersionId());
    Program program = resolveProgram(ctx, pv);
    CourseSection section = resolveSection(ctx, r.getSectionId());
    Course course = resolveCourse(ctx, section != null ? section.getCourseId() : null);
    String scopeTermId = r.getScope() != null ? r.getScope().getTermId() : null;
    String resolvedTermId =
        CalculationServiceImpl.hasText(scopeTermId)
            ? scopeTermId
            : (section != null ? section.getTermId() : null);
    Term term = resolveTerm(ctx, resolvedTermId);
    Assessment assessment = resolveAssessment(ctx, r.getAssessmentId());

    return AggregateResultResponse.builder()
        .id(r.getId())
        .runId(r.getRunId())
        .level(r.getLevel())
        .subjectId(r.getSubjectId())
        .subjectCode(subjectCode)
        .sectionId(r.getSectionId())
        .sectionCode(section != null ? section.getCode() : null)
        .courseCode(course != null ? course.getCode() : null)
        .courseName(course != null ? course.getName() : null)
        .assessmentId(r.getAssessmentId())
        .assessmentName(assessment != null ? assessment.getName() : null)
        .assessmentType(assessment != null ? assessment.getType() : null)
        .termCode(term != null ? term.getCode() : null)
        .scope(toScopeDto(r.getScope()))
        .counts(toCountsDto(r.getCounts()))
        .evaluated(evaluated)
        .insufficientData(insufficient)
        .mean(r.getMean())
        .passRate(r.getPassRate())
        .passRateOfEnrolled(passRateOfEnrolled)
        .passThreshold(r.getPassThreshold())
        .dataCompleteness(r.getDataCompleteness())
        .programVersionId(r.getProgramVersionId())
        .programCode(program != null ? program.getCode() : null)
        .programName(program != null ? program.getName() : null)
        .programVersion(pv != null ? pv.getVersion() : null)
        .build();
  }

  private ResultContext loadResultContext(
      Collection<String> rawPvIds,
      Collection<String> rawSectionIds,
      Collection<String> rawTermIds,
      Collection<String> rawCourseIds,
      Collection<String> rawAssessmentIds) {
    Set<String> pvIds = cleanIds(rawPvIds);
    Set<String> sectionIds = cleanIds(rawSectionIds);
    Set<String> termIds = cleanIds(rawTermIds);
    Set<String> courseIds = cleanIds(rawCourseIds);
    Set<String> assessmentIds = cleanIds(rawAssessmentIds);

    Map<String, CourseSection> sections =
        sectionIds.isEmpty()
            ? Map.of()
            : courseSectionRepository.findAllById(sectionIds).stream()
                .collect(Collectors.toMap(CourseSection::getId, Function.identity(), (a, b) -> a));
    for (CourseSection sec : sections.values()) {
      if (CalculationServiceImpl.hasText(sec.getTermId())) {
        termIds.add(sec.getTermId());
      }
      if (CalculationServiceImpl.hasText(sec.getCourseId())) {
        courseIds.add(sec.getCourseId());
      }
    }

    Map<String, ProgramVersion> pvs =
        pvIds.isEmpty()
            ? Map.of()
            : programVersionRepository.findAllById(pvIds).stream()
                .collect(Collectors.toMap(ProgramVersion::getId, Function.identity(), (a, b) -> a));
    Set<String> programIds = new LinkedHashSet<>();
    for (ProgramVersion pv : pvs.values()) {
      if (CalculationServiceImpl.hasText(pv.getProgramId())) {
        programIds.add(pv.getProgramId());
      }
    }
    Map<String, Program> programs =
        programIds.isEmpty()
            ? Map.of()
            : programRepository.findAllById(programIds).stream()
                .collect(Collectors.toMap(Program::getId, Function.identity(), (a, b) -> a));

    Map<String, Term> terms =
        termIds.isEmpty()
            ? Map.of()
            : termRepository.findAllById(termIds).stream()
                .collect(Collectors.toMap(Term::getId, Function.identity(), (a, b) -> a));
    Map<String, Course> courses =
        courseIds.isEmpty()
            ? Map.of()
            : courseRepository.findAllById(courseIds).stream()
                .collect(Collectors.toMap(Course::getId, Function.identity(), (a, b) -> a));
    Map<String, Assessment> assessments =
        assessmentIds.isEmpty()
            ? Map.of()
            : assessmentRepository.findAllById(assessmentIds).stream()
                .collect(Collectors.toMap(Assessment::getId, Function.identity(), (a, b) -> a));

    return new ResultContext(pvs, programs, sections, terms, courses, assessments);
  }

  private static Set<String> cleanIds(Collection<String> rawIds) {
    Set<String> cleaned = new LinkedHashSet<>();
    if (rawIds != null) {
      for (String id : rawIds) {
        if (CalculationServiceImpl.hasText(id)) {
          cleaned.add(id);
        }
      }
    }
    return cleaned;
  }

  private ProgramVersion resolveProgramVersion(ResultContext ctx, String pvId) {
    return CalculationServiceImpl.hasText(pvId) ? ctx.programVersions().get(pvId) : null;
  }

  private Program resolveProgram(ResultContext ctx, ProgramVersion pv) {
    return pv != null && CalculationServiceImpl.hasText(pv.getProgramId())
        ? ctx.programs().get(pv.getProgramId())
        : null;
  }

  private CourseSection resolveSection(ResultContext ctx, String sectionId) {
    return CalculationServiceImpl.hasText(sectionId) ? ctx.sections().get(sectionId) : null;
  }

  private Term resolveTerm(ResultContext ctx, String termId) {
    return CalculationServiceImpl.hasText(termId) ? ctx.terms().get(termId) : null;
  }

  private Course resolveCourse(ResultContext ctx, String courseId) {
    return CalculationServiceImpl.hasText(courseId) ? ctx.courses().get(courseId) : null;
  }

  private Assessment resolveAssessment(ResultContext ctx, String assessmentId) {
    return CalculationServiceImpl.hasText(assessmentId)
        ? ctx.assessments().get(assessmentId)
        : null;
  }

  private record ResultContext(
      Map<String, ProgramVersion> programVersions,
      Map<String, Program> programs,
      Map<String, CourseSection> sections,
      Map<String, Term> terms,
      Map<String, Course> courses,
      Map<String, Assessment> assessments) {}

  private Map<String, String> loadStudentRefs(List<StudentResult> results) {
    List<String> ids = results.stream().map(StudentResult::getStudentId).distinct().toList();
    return studentRepository.findAllById(ids).stream()
        .collect(Collectors.toMap(Student::getId, Student::getStudentCode, (a, b) -> a));
  }

  private Map<String, String> loadSubjectCodes(Collection<String> subjectIds) {
    Set<String> unique = new LinkedHashSet<>(subjectIds);
    Map<String, String> codes = new HashMap<>();
    cloRepository.findAllById(unique).forEach(c -> codes.put(c.getId(), c.getCode()));
    piRepository.findAllById(unique).forEach(p -> codes.put(p.getId(), p.getCode()));
    ploRepository.findAllById(unique).forEach(p -> codes.put(p.getId(), p.getCode()));
    return codes;
  }

  private CalculationRunResponse.ScopeRefDto toScopeRefDto(CalculationRun.ScopeRef src) {
    if (src == null) {
      return null;
    }
    return CalculationRunResponse.ScopeRefDto.builder()
        .sectionIds(src.getSectionIds() != null ? List.copyOf(src.getSectionIds()) : List.of())
        .courseIds(src.getCourseIds() != null ? List.copyOf(src.getCourseIds()) : List.of())
        .cohorts(src.getCohorts() != null ? List.copyOf(src.getCohorts()) : List.of())
        .termId(src.getTermId())
        .build();
  }

  private CalculationRunResponse.DataSnapshotDto toDataSnapshotDto(
      CalculationRun.DataSnapshot src) {
    if (src == null) {
      return null;
    }
    return CalculationRunResponse.DataSnapshotDto.builder()
        .scoreChecksum(src.getScoreChecksum())
        .totalScores(src.getTotalScores())
        .lastScoreUpdatedAt(src.getLastScoreUpdatedAt())
        .build();
  }

  private CalculationRunResponse.EligibilitySummaryDto toEligibilitySummaryDto(
      CalculationRun.EligibilitySummary src) {
    if (src == null) {
      return null;
    }
    int totalExcluded =
        src.getExcludedActiveCount()
            + src.getExcludedSuspendedCount()
            + src.getExcludedDroppedOutCount();
    return CalculationRunResponse.EligibilitySummaryDto.builder()
        .eligibleGraduatedCount(src.getEligibleGraduatedCount())
        .excludedActiveCount(src.getExcludedActiveCount())
        .excludedSuspendedCount(src.getExcludedSuspendedCount())
        .excludedDroppedOutCount(src.getExcludedDroppedOutCount())
        .totalExcludedCount(totalExcluded)
        .build();
  }

  List<ExcludedStudentResponse> toExcludedStudentResponses(
      List<CalculationRun.ExcludedStudent> excluded) {
    if (excluded == null || excluded.isEmpty()) {
      return List.of();
    }
    Set<String> studentIds =
        excluded.stream()
            .map(CalculationRun.ExcludedStudent::getStudentId)
            .filter(CalculationServiceImpl::hasText)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    Map<String, Student> studentsById =
        studentIds.isEmpty()
            ? Map.of()
            : studentRepository.findAllById(studentIds).stream()
                .collect(Collectors.toMap(Student::getId, Function.identity(), (a, b) -> a));
    return excluded.stream()
        .map(
            item -> {
              Student student = studentsById.get(item.getStudentId());
              return ExcludedStudentResponse.builder()
                  .studentId(item.getStudentId())
                  .studentCode(student != null ? student.getStudentCode() : null)
                  .fullName(student != null ? student.getFullName() : null)
                  .cohort(student != null ? student.getCohort() : null)
                  .programVersionId(item.getProgramVersionId())
                  .statusAtRun(item.getStatusAtRun())
                  .reason(formatExclusionReason(item.getStatusAtRun()))
                  .build();
            })
        .toList();
  }

  private static String formatExclusionReason(StudentStatus status) {
    if (status == null) {
      return "Chưa ở trạng thái đã tốt nghiệp (GRADUATED)";
    }
    return switch (status) {
      case ACTIVE -> "Sinh viên đang học (ACTIVE), chưa tốt nghiệp";
      case SUSPENDED -> "Sinh viên đang bảo lưu / tạm dừng (SUSPENDED), chưa tốt nghiệp";
      case DROPPED_OUT -> "Sinh viên đã thôi học (DROPPED_OUT), không tốt nghiệp";
      case GRADUATED -> "Đã tốt nghiệp (GRADUATED)";
    };
  }

  private StudentResultResponse.CompletenessDto toCompletenessDto(StudentResult.Completeness src) {
    if (src == null) {
      return null;
    }
    return StudentResultResponse.CompletenessDto.builder()
        .requiredCount(src.getRequiredCount())
        .availableCount(src.getAvailableCount())
        .ratio(src.getRatio())
        .build();
  }

  private List<StudentResultResponse.ResultInputDto> toResultInputDtos(
      List<StudentResult.ResultInput> inputs) {
    if (inputs == null) {
      return null;
    }
    return inputs.stream()
        .map(
            i ->
                StudentResultResponse.ResultInputDto.builder()
                    .sourceType(i.getSourceType())
                    .refId(i.getRefId())
                    .normalizedValue(i.getNormalizedValue())
                    .weight(i.getWeight())
                    .build())
        .toList();
  }

  private AggregateResultResponse.ScopeDto toScopeDto(AggregateResult.Scope src) {
    if (src == null) {
      return null;
    }
    return AggregateResultResponse.ScopeDto.builder()
        .type(src.getType())
        .refId(src.getRefId())
        .cohort(src.getCohort())
        .termId(src.getTermId())
        .build();
  }

  private AggregateResultResponse.CountsDto toCountsDto(AggregateResult.Counts src) {
    if (src == null) {
      return null;
    }
    return AggregateResultResponse.CountsDto.builder()
        .enrolled(src.getEnrolled())
        .passed(src.getPassed())
        .failed(src.getFailed())
        .build();
  }
}
