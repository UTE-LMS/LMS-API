package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AggregateResult;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.Course;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Program;
import com.hcmute.lms.lmsapi.document.ProgramVersion;
import com.hcmute.lms.lmsapi.document.StudentResult;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.calculation.AggregateResultResponse;
import com.hcmute.lms.lmsapi.dto.calculation.CalculationRunResponse;
import com.hcmute.lms.lmsapi.dto.calculation.DashboardSummaryResponse;
import com.hcmute.lms.lmsapi.dto.calculation.ExcludedStudentResponse;
import com.hcmute.lms.lmsapi.dto.calculation.StudentResultResponse;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.enums.AccessType;
import com.hcmute.lms.lmsapi.enums.CalculationScope;
import com.hcmute.lms.lmsapi.enums.CalculationStatus;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.enums.StudentStatus;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.repository.AggregateResultRepository;
import com.hcmute.lms.lmsapi.repository.CalculationRunRepository;
import com.hcmute.lms.lmsapi.repository.CourseRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.ProgramRepository;
import com.hcmute.lms.lmsapi.repository.ProgramVersionRepository;
import com.hcmute.lms.lmsapi.repository.StudentResultRepository;
import com.hcmute.lms.lmsapi.service.ScopeAuthorizationService;
import com.hcmute.lms.lmsapi.util.MongoCountUtils;
import com.hcmute.lms.lmsapi.util.PageableValidationUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/** Helper truy vấn, lọc theo phân quyền phạm vi và phân trang các lượt tính/kết quả đo lường. */
@Component
@RequiredArgsConstructor
class CalculationQueryHelper {

  private final CalculationRunRepository calculationRunRepository;
  private final StudentResultRepository studentResultRepository;
  private final AggregateResultRepository aggregateResultRepository;
  private final CourseSectionRepository courseSectionRepository;
  private final CourseRepository courseRepository;
  private final ProgramVersionRepository programVersionRepository;
  private final ProgramRepository programRepository;
  private final ScopeAuthorizationService scopeAuthorizationService;
  private final MongoTemplate mongoTemplate;
  private final CalculationResponseAssembler responseAssembler;

  PageResponse<CalculationRunResponse> getCalculationRuns(
      String programVersionId, int page, int size) {
    PageableValidationUtils.validate(page, size);
    Pageable pageable = PageRequest.of(page, size);

    UserPrincipal principal = CalculationServiceImpl.getCurrentUserPrincipal();
    boolean isGlobal = principal == null || principal.getRoles() == null || principal.isAdmin();

    Page<CalculationRun> runPage;
    if (isGlobal) {
      runPage =
          programVersionId != null && !programVersionId.isBlank()
              ? calculationRunRepository.findByProgramVersionIdOrderByStartedAtDesc(
                  programVersionId.trim(), pageable)
              : calculationRunRepository.findAllByOrderByStartedAtDesc(pageable);
    } else {
      boolean isPm = principal.isFacultyManager();
      boolean isLecturer = Role.hasRole(principal.getRoles(), Role.LECTURER);

      if (isLecturer && !isPm) {
        // Phương án A: Giảng viên chỉ được xem lượt tính scope = SECTION có lớp mình dạy
        if (CalculationServiceImpl.hasText(programVersionId)) {
          throw new AccessDeniedException(
              "Giảng viên không có quyền lọc lượt tính toán theo phiên bản CTĐT");
        }
        List<String> mySectionIds =
            courseSectionRepository.findByLecturerIdsContaining(principal.getId()).stream()
                .map(CourseSection::getId)
                .toList();
        if (mySectionIds.isEmpty()) {
          return PageResponse.of(List.of(), page, size, 0);
        }
        Query query =
            Query.query(
                    Criteria.where("scope")
                        .is(CalculationScope.SECTION)
                        .and("scopeRef.sectionIds")
                        .in(mySectionIds))
                .with(pageable);
        long total = mongoTemplate.count(Query.of(query).limit(-1).skip(-1), CalculationRun.class);
        List<CalculationRun> runs = mongoTemplate.find(query, CalculationRun.class);
        runPage = new PageImpl<>(runs, pageable, total);
      } else if (isPm) {
        if (CalculationServiceImpl.hasText(programVersionId)) {
          if (!scopeAuthorizationService.canAccessProgramVersion(
              principal, programVersionId, AccessType.READ)) {
            throw new AccessDeniedException("Không có quyền truy cập phiên bản CTĐT này");
          }
          runPage =
              calculationRunRepository.findByProgramVersionIdOrderByStartedAtDesc(
                  programVersionId.trim(), pageable);
        } else {
          String facultyId = principal.getFacultyId();
          if (facultyId == null) {
            return PageResponse.of(List.of(), page, size, 0);
          }
          FacultyScopeIds scope = resolveFacultyScope(facultyId);
          if (scope.isEmpty()) {
            return PageResponse.of(List.of(), page, size, 0);
          }
          Query query = Query.query(scope.criteria()).with(pageable);
          long total =
              mongoTemplate.count(Query.of(query).limit(-1).skip(-1), CalculationRun.class);
          List<CalculationRun> runs = mongoTemplate.find(query, CalculationRun.class);
          runPage = new PageImpl<>(runs, pageable, total);
        }
      } else {
        return PageResponse.of(List.of(), page, size, 0);
      }
    }

    List<CalculationRun> pageRuns = runPage.getContent();
    List<String> pageRunIds = pageRuns.stream().map(CalculationRun::getId).toList();
    Map<String, Long> studentCounts = countByRunIds(StudentResult.class, pageRunIds);
    Map<String, Long> aggregateCounts = countByRunIds(AggregateResult.class, pageRunIds);

    List<CalculationRunResponse> content =
        responseAssembler.toRunResponses(pageRuns, studentCounts, aggregateCounts);
    return PageResponse.of(
        content, runPage.getNumber(), runPage.getSize(), runPage.getTotalElements());
  }

  CalculationRunResponse getCalculationRun(String runId) {
    CalculationRun run =
        calculationRunRepository
            .findById(runId)
            .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lượt tính: " + runId));
    UserPrincipal principal = CalculationServiceImpl.getCurrentUserPrincipal();
    if (!scopeAuthorizationService.canAccessCalculationRun(principal, run)) {
      throw new AccessDeniedException("Không có quyền truy cập lượt tính toán này");
    }
    return responseAssembler
        .toRunResponses(
            List.of(run),
            Map.of(runId, studentResultRepository.countByRunId(runId)),
            Map.of(runId, aggregateResultRepository.countByRunId(runId)))
        .get(0);
  }

  PageResponse<StudentResultResponse> getStudentResults(
      String runId,
      ResultLevel level,
      String sectionId,
      String assessmentId,
      String studentId,
      String subjectId,
      Boolean passed,
      int page,
      int size) {
    PageableValidationUtils.validate(page, size);
    CalculationRun run =
        calculationRunRepository
            .findById(runId)
            .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lượt tính: " + runId));

    UserPrincipal principal = CalculationServiceImpl.getCurrentUserPrincipal();
    List<String> mySectionIds = validateResultsAccess(principal, run, level, sectionId);

    List<StudentResult> results;
    if (studentId != null && !studentId.isBlank()) {
      results =
          studentResultRepository.findByRunIdAndStudentId(runId, studentId.trim()).stream()
              .filter(r -> level == null || level == r.getLevel())
              .filter(r -> sectionId == null || sectionId.equals(r.getSectionId()))
              .filter(r -> assessmentId == null || assessmentId.equals(r.getAssessmentId()))
              .toList();
    } else if (level != null && sectionId != null && assessmentId != null) {
      results =
          studentResultRepository.findByRunIdAndLevelAndSectionIdAndAssessmentId(
              runId, level, sectionId, assessmentId);
    } else if (level != null && sectionId != null) {
      results = studentResultRepository.findByRunIdAndLevelAndSectionId(runId, level, sectionId);
    } else if (level != null) {
      results = studentResultRepository.findByRunIdAndLevel(runId, level);
    } else {
      results = studentResultRepository.findByRunId(runId);
    }

    // Lọc theo chuẩn đích danh và theo Đạt / Chưa đạt (kết quả thiếu dữ liệu không có passed)
    if (subjectId != null && !subjectId.isBlank()) {
      results = results.stream().filter(r -> subjectId.trim().equals(r.getSubjectId())).toList();
    }
    if (passed != null) {
      results = results.stream().filter(r -> passed.equals(r.getPassed())).toList();
    }

    // Nếu là Giảng viên và không lọc đích danh sectionId, giới hạn trong các lớp mình phụ trách
    if (!mySectionIds.isEmpty() && !CalculationServiceImpl.hasText(sectionId)) {
      results =
          results.stream()
              .filter(r -> r.getSectionId() != null && mySectionIds.contains(r.getSectionId()))
              .filter(r -> r.getLevel() == ResultLevel.CLO)
              .toList();
    }

    return PageResponse.slice(results, page, size, responseAssembler::toStudentResultResponses);
  }

  PageResponse<AggregateResultResponse> getAggregateResults(
      String runId, ResultLevel level, String sectionId, int page, int size) {
    PageableValidationUtils.validate(page, size);
    CalculationRun run =
        calculationRunRepository
            .findById(runId)
            .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lượt tính: " + runId));

    UserPrincipal principal = CalculationServiceImpl.getCurrentUserPrincipal();
    List<String> mySectionIds = validateResultsAccess(principal, run, level, sectionId);

    List<AggregateResult> results;
    if (level != null) {
      results =
          aggregateResultRepository.findByRunIdAndLevel(runId, level).stream()
              .filter(r -> sectionId == null || sectionId.equals(r.getSectionId()))
              .toList();
    } else if (sectionId != null) {
      results = aggregateResultRepository.findByRunIdAndSectionId(runId, sectionId);
    } else {
      results = aggregateResultRepository.findByRunId(runId);
    }

    if (!mySectionIds.isEmpty() && !CalculationServiceImpl.hasText(sectionId)) {
      results =
          results.stream()
              .filter(r -> r.getSectionId() != null && mySectionIds.contains(r.getSectionId()))
              .filter(r -> r.getLevel() == ResultLevel.CLO)
              .toList();
    }

    return PageResponse.slice(results, page, size, responseAssembler::toAggregateResponses);
  }

  PageResponse<ExcludedStudentResponse> getExcludedStudents(
      String runId, StudentStatus status, int page, int size) {
    PageableValidationUtils.validate(page, size);
    CalculationRun run =
        calculationRunRepository
            .findById(runId)
            .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lượt tính: " + runId));

    UserPrincipal principal = CalculationServiceImpl.getCurrentUserPrincipal();
    if (!scopeAuthorizationService.canAccessCalculationRun(principal, run)) {
      throw new AccessDeniedException("Không có quyền truy cập lượt tính toán này");
    }
    boolean isGlobal = principal == null || principal.getRoles() == null || principal.isAdmin();
    boolean isPm = !isGlobal && principal.isFacultyManager();
    boolean isLecturerOnly =
        !isGlobal && !isPm && Role.hasRole(principal.getRoles(), Role.LECTURER);
    if (isLecturerOnly) {
      throw new AccessDeniedException(
          "Giảng viên không có quyền xem danh sách sinh viên bị loại ở cấp PI/PLO");
    }

    List<CalculationRun.ExcludedStudent> excluded =
        CalculationServiceImpl.safeList(run.getExcludedStudents());
    if (status != null) {
      excluded = excluded.stream().filter(e -> status == e.getStatusAtRun()).toList();
    }
    return PageResponse.slice(excluded, page, size, responseAssembler::toExcludedStudentResponses);
  }

  DashboardSummaryResponse getDashboardSummary() {
    UserPrincipal principal = CalculationServiceImpl.getCurrentUserPrincipal();
    boolean isGlobal = principal == null || principal.getRoles() == null || principal.isAdmin();
    boolean isPm = !isGlobal && principal.isFacultyManager();
    boolean isLecturerOnly =
        !isGlobal && !isPm && Role.hasRole(principal.getRoles(), Role.LECTURER);

    long sectionCount;
    List<CalculationRun> visibleRuns;
    if (isGlobal) {
      sectionCount = courseSectionRepository.count();
      visibleRuns = calculationRunRepository.findAllByOrderByStartedAtDesc();
    } else if (isLecturerOnly) {
      List<CourseSection> mySections =
          courseSectionRepository.findByLecturerIdsContaining(principal.getId());
      sectionCount = mySections.size();
      if (mySections.isEmpty()) {
        visibleRuns = List.of();
      } else {
        List<String> mySectionIds = mySections.stream().map(CourseSection::getId).toList();
        Query query =
            Query.query(
                Criteria.where("scope")
                    .is(CalculationScope.SECTION)
                    .and("scopeRef.sectionIds")
                    .in(mySectionIds));
        query.with(
            org.springframework.data.domain.Sort.by(
                org.springframework.data.domain.Sort.Direction.DESC, "startedAt"));
        visibleRuns = mongoTemplate.find(query, CalculationRun.class);
      }
    } else if (isPm) {
      String facultyId = principal.getFacultyId();
      if (facultyId == null) {
        return DashboardSummaryResponse.builder()
            .sectionCount(0)
            .totalRuns(0)
            .successfulRuns(0)
            .failedRuns(0)
            .runningRuns(0)
            .latestSuccessfulRun(null)
            .aggregatesByClo(List.of())
            .aggregatesByPi(List.of())
            .aggregatesByPlo(List.of())
            .build();
      }
      FacultyScopeIds scope = resolveFacultyScope(facultyId);
      sectionCount = scope.sectionIds().size();
      if (scope.isEmpty()) {
        visibleRuns = List.of();
      } else {
        Query query = Query.query(scope.criteria());
        query.with(
            org.springframework.data.domain.Sort.by(
                org.springframework.data.domain.Sort.Direction.DESC, "startedAt"));
        visibleRuns = mongoTemplate.find(query, CalculationRun.class);
      }
    } else {
      return DashboardSummaryResponse.builder()
          .sectionCount(0)
          .totalRuns(0)
          .successfulRuns(0)
          .failedRuns(0)
          .runningRuns(0)
          .latestSuccessfulRun(null)
          .aggregatesByClo(List.of())
          .aggregatesByPi(List.of())
          .aggregatesByPlo(List.of())
          .build();
    }

    long successfulRuns =
        visibleRuns.stream().filter(r -> r.getStatus() == CalculationStatus.SUCCESS).count();
    long failedRuns =
        visibleRuns.stream().filter(r -> r.getStatus() == CalculationStatus.FAILED).count();
    long runningRuns =
        visibleRuns.stream()
            .filter(
                r ->
                    r.getStatus() == CalculationStatus.PENDING
                        || r.getStatus() == CalculationStatus.PROCESSING)
            .count();

    CalculationRun latest =
        visibleRuns.stream()
            .filter(r -> r.getStatus() == CalculationStatus.SUCCESS)
            .max(
                java.util.Comparator.comparing(
                    CalculationRun::getStartedAt,
                    java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder())))
            .orElse(null);

    if (latest == null) {
      return DashboardSummaryResponse.builder()
          .sectionCount(sectionCount)
          .totalRuns(visibleRuns.size())
          .successfulRuns(successfulRuns)
          .failedRuns(failedRuns)
          .runningRuns(runningRuns)
          .latestSuccessfulRun(null)
          .aggregatesByClo(List.of())
          .aggregatesByPi(List.of())
          .aggregatesByPlo(List.of())
          .build();
    }

    CalculationRunResponse latestResponse =
        responseAssembler
            .toRunResponses(
                List.of(latest),
                Map.of(latest.getId(), studentResultRepository.countByRunId(latest.getId())),
                Map.of(latest.getId(), aggregateResultRepository.countByRunId(latest.getId())))
            .get(0);

    List<AggregateResult> allAggregates = aggregateResultRepository.findByRunId(latest.getId());
    List<AggregateResultResponse> cloAggregates =
        responseAssembler.toAggregateResponses(
            filterAggregatesByLevel(allAggregates, ResultLevel.CLO, principal));
    List<AggregateResultResponse> piAggregates =
        responseAssembler.toAggregateResponses(
            filterAggregatesByLevel(allAggregates, ResultLevel.PI, principal));
    List<AggregateResultResponse> ploAggregates =
        responseAssembler.toAggregateResponses(
            filterAggregatesByLevel(allAggregates, ResultLevel.PLO, principal));

    return DashboardSummaryResponse.builder()
        .sectionCount(sectionCount)
        .totalRuns(visibleRuns.size())
        .successfulRuns(successfulRuns)
        .failedRuns(failedRuns)
        .runningRuns(runningRuns)
        .latestSuccessfulRun(latestResponse)
        .aggregatesByClo(cloAggregates)
        .aggregatesByPi(piAggregates)
        .aggregatesByPlo(ploAggregates)
        .build();
  }

  private List<AggregateResult> filterAggregatesByLevel(
      List<AggregateResult> all, ResultLevel level, UserPrincipal principal) {
    boolean isGlobal = principal == null || principal.getRoles() == null || principal.isAdmin();
    boolean isPm = !isGlobal && principal.isFacultyManager();
    boolean isLecturerOnly =
        !isGlobal && !isPm && Role.hasRole(principal.getRoles(), Role.LECTURER);
    if (isLecturerOnly) {
      if (level == ResultLevel.PI || level == ResultLevel.PLO) {
        return List.of();
      }
      List<String> mySectionIds =
          courseSectionRepository.findByLecturerIdsContaining(principal.getId()).stream()
              .map(CourseSection::getId)
              .toList();
      return all.stream()
          .filter(r -> r.getLevel() == level)
          .filter(r -> r.getSectionId() != null && mySectionIds.contains(r.getSectionId()))
          .toList();
    }
    return all.stream().filter(r -> r.getLevel() == level).toList();
  }

  private record FacultyScopeIds(List<String> programVersionIds, List<String> sectionIds) {

    boolean isEmpty() {
      return programVersionIds.isEmpty() && sectionIds.isEmpty();
    }

    Criteria criteria() {
      List<Criteria> orCriteria = new ArrayList<>();
      if (!programVersionIds.isEmpty()) {
        orCriteria.add(Criteria.where("programVersionId").in(programVersionIds));
      }
      if (!sectionIds.isEmpty()) {
        orCriteria.add(
            Criteria.where("scope")
                .is(CalculationScope.SECTION)
                .and("scopeRef.sectionIds")
                .in(sectionIds));
      }
      return new Criteria().orOperator(orCriteria.toArray(new Criteria[0]));
    }
  }

  private FacultyScopeIds resolveFacultyScope(String facultyId) {
    List<String> programIds =
        programRepository.findByFacultyId(facultyId).stream().map(Program::getId).toList();
    List<String> pvIds =
        programIds.isEmpty()
            ? List.of()
            : programVersionRepository.findByProgramIdIn(programIds).stream()
                .map(ProgramVersion::getId)
                .toList();
    List<String> courseIds =
        courseRepository.findByFacultyId(facultyId).stream().map(Course::getId).toList();
    List<String> sectionIds =
        courseIds.isEmpty()
            ? List.of()
            : courseSectionRepository.findByCourseIdIn(courseIds).stream()
                .map(CourseSection::getId)
                .toList();
    return new FacultyScopeIds(pvIds, sectionIds);
  }

  private Map<String, Long> countByRunIds(Class<?> documentClass, List<String> runIds) {
    return MongoCountUtils.countByObjectIdField(mongoTemplate, documentClass, "runId", runIds);
  }

  private List<String> validateResultsAccess(
      UserPrincipal principal, CalculationRun run, ResultLevel level, String sectionId) {
    if (!scopeAuthorizationService.canAccessCalculationRun(principal, run)) {
      throw new AccessDeniedException("Không có quyền truy cập kết quả của lượt tính toán này");
    }

    boolean isGlobal = principal == null || principal.getRoles() == null || principal.isAdmin();

    if (isGlobal) {
      return List.of();
    }

    boolean isPm = principal.isFacultyManager();
    boolean isLecturer = Role.hasRole(principal.getRoles(), Role.LECTURER);
    if (isLecturer && !isPm) {
      if (run.getScope() != CalculationScope.SECTION) {
        throw new AccessDeniedException(
            "Giảng viên không có quyền xem kết quả của lượt tính cấp CTĐT");
      }
      if (level == ResultLevel.PI || level == ResultLevel.PLO) {
        throw new AccessDeniedException("Giảng viên không có quyền xem kết quả cấp PI/PLO");
      }
      List<String> mySectionIds =
          courseSectionRepository.findByLecturerIdsContaining(principal.getId()).stream()
              .map(CourseSection::getId)
              .toList();
      if (CalculationServiceImpl.hasText(sectionId) && !mySectionIds.contains(sectionId.trim())) {
        throw new AccessDeniedException("Giảng viên không phụ trách lớp học phần: " + sectionId);
      }
      return mySectionIds;
    } else if (isPm) {
      if (CalculationServiceImpl.hasText(sectionId)
          && !scopeAuthorizationService.canAccessSection(principal, sectionId, AccessType.READ)) {
        throw new AccessDeniedException("Không có quyền truy cập lớp học phần: " + sectionId);
      }
    }
    return List.of();
  }
}
