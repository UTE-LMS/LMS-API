package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AggregateResult;
import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.User;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsMatrixResponse;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsQueryRequest;
import com.hcmute.lms.lmsapi.dto.analytics.MatrixHeader;
import com.hcmute.lms.lmsapi.dto.analytics.MatrixMetricCell;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.enums.AnalyticsDimension;
import com.hcmute.lms.lmsapi.enums.ResultLevel;
import com.hcmute.lms.lmsapi.repository.AggregateResultRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.UserRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Chiến lược tổng hợp chiều 6: Kết quả giảng dạy theo giảng viên ({@code COURSE_LECTURER}). */
@Component
@RequiredArgsConstructor
public class CourseLecturerAnalyticsBuilder implements AnalyticsDimensionBuilder {

  private final AggregateResultRepository aggregateResultRepository;
  private final CourseSectionRepository courseSectionRepository;
  private final UserRepository userRepository;
  private final AnalyticsScopeResolver scopeResolver;
  private final AnalyticsMatrixSupport matrixSupport;

  @Override
  public AnalyticsDimension dimension() {
    return AnalyticsDimension.COURSE_LECTURER;
  }

  @Override
  public AnalyticsMatrixResponse build(
      AnalyticsQueryRequest request, CalculationRun run, UserPrincipal principal) {
    String courseId = matrixSupport.resolveCourseId(request);
    if (courseId == null || courseId.isBlank()) {
      throw new IllegalArgumentException(
          "Học phần (courseId) là bắt buộc đối với chiều COURSE_LECTURER");
    }

    boolean isOfficial = run != null && run.isOfficial();
    boolean isStale = run != null && run.isStale();
    String runId = run != null ? run.getId() : null;

    List<CourseSection> sections;
    if (request.getSectionIds() != null && !request.getSectionIds().isEmpty()) {
      sections = courseSectionRepository.findAllById(request.getSectionIds());
    } else {
      sections = courseSectionRepository.findByCourseId(courseId.trim());
      if (request.getTermIds() != null && !request.getTermIds().isEmpty()) {
        sections =
            sections.stream().filter(s -> request.getTermIds().contains(s.getTermId())).toList();
      }
    }

    AnalyticsScopeResolver.RoleFlags roles = scopeResolver.resolveRoleFlags(principal);
    boolean isLecturerOnly =
        roles.isLecturer() && !roles.isPm() && !roles.isQa() && !roles.isAdmin();

    Set<String> uniqueLecturerIds =
        sections.stream()
            .map(CourseSection::getLecturerIds)
            .filter(Objects::nonNull)
            .flatMap(List::stream)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());

    List<String> targetLecturerIds;
    if (isLecturerOnly) {
      targetLecturerIds = List.of(principal.getId());
    } else if (request.getLecturerId() != null && !request.getLecturerId().isBlank()) {
      targetLecturerIds = List.of(request.getLecturerId().trim());
    } else if (request.getLecturerIds() != null && !request.getLecturerIds().isEmpty()) {
      targetLecturerIds =
          request.getLecturerIds().stream().filter(uniqueLecturerIds::contains).toList();
    } else {
      targetLecturerIds = new ArrayList<>(uniqueLecturerIds);
    }

    List<User> lecturers =
        targetLecturerIds.isEmpty() ? List.of() : userRepository.findAllById(targetLecturerIds);
    lecturers = new ArrayList<>(lecturers);
    lecturers.sort(
        Comparator.comparing(User::getUsername, Comparator.nullsLast(String::compareTo)));

    List<MatrixHeader> columns =
        lecturers.stream()
            .map(
                u ->
                    MatrixHeader.builder()
                        .id(u.getId())
                        .code(u.getUsername())
                        .name(u.getFullName() != null ? u.getFullName() : u.getUsername())
                        .build())
            .toList();

    List<MatrixHeader> rows = matrixSupport.toCloHeaders(matrixSupport.findClosForCourse(courseId));

    List<List<MatrixMetricCell>> matrix = new ArrayList<>();
    if (runId != null) {
      List<AggregateResult> aggregates =
          aggregateResultRepository.findByRunIdAndLevel(runId, ResultLevel.CLO);

      for (MatrixHeader row : rows) {
        List<MatrixMetricCell> rowCells = new ArrayList<>();
        for (MatrixHeader col : columns) {
          String lecturerId = col.getId();
          List<String> assignedSectionIds =
              sections.stream()
                  .filter(
                      s -> s.getLecturerIds() != null && s.getLecturerIds().contains(lecturerId))
                  .map(CourseSection::getId)
                  .toList();

          List<AggregateResult> matched =
              aggregates.stream()
                  .filter(
                      a ->
                          Objects.equals(a.getSubjectId(), row.getId())
                              && assignedSectionIds.contains(a.getSectionId()))
                  .toList();

          rowCells.add(matrixSupport.combineAggregates(matched, isOfficial, isStale));
        }
        matrix.add(rowCells);
      }
    } else {
      matrix = matrixSupport.fillEmptyMatrix(rows.size(), columns.size(), isOfficial, isStale);
    }

    return AnalyticsMatrixResponse.builder()
        .dimension(AnalyticsDimension.COURSE_LECTURER)
        .level(ResultLevel.CLO)
        .runId(runId)
        .isOfficial(isOfficial)
        .isStale(isStale)
        .columns(columns)
        .rows(rows)
        .matrix(matrix)
        .build();
  }
}
