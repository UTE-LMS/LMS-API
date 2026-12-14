package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsQueryRequest;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.enums.AccessType;
import com.hcmute.lms.lmsapi.enums.AnalyticsDimension;
import com.hcmute.lms.lmsapi.enums.CalculationScope;
import com.hcmute.lms.lmsapi.enums.CalculationStatus;
import com.hcmute.lms.lmsapi.enums.CurriculumClassificationType;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.repository.CalculationRunRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.ProgramCourseRepository;
import com.hcmute.lms.lmsapi.service.ScopeAuthorizationService;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/** Helper xác thực phân quyền phạm vi và chọn lượt tính toán nguồn (SUCCESS) cho Analytics. */
@Component
@RequiredArgsConstructor
public class AnalyticsScopeResolver {

  private final CalculationRunRepository calculationRunRepository;
  private final CourseSectionRepository courseSectionRepository;
  private final ProgramCourseRepository programCourseRepository;
  private final ScopeAuthorizationService scopeAuthorizationService;

  public record RoleFlags(
      boolean isAdmin,
      boolean isQa,
      boolean hasGlobalReadAccess,
      boolean isPm,
      boolean isLecturer) {}

  public RoleFlags resolveRoleFlags(UserPrincipal principal) {
    if (principal == null) {
      throw new AccessDeniedException("Người dùng chưa được xác thực");
    }
    List<Role> roles = principal.getRoles() != null ? principal.getRoles() : List.of();
    boolean isAdmin = Role.hasRole(roles, Role.ADMIN);
    boolean isPm = Role.hasFacultyManager(roles);
    boolean isLecturer = Role.hasRole(roles, Role.LECTURER);
    return new RoleFlags(isAdmin, false, isAdmin, isPm, isLecturer);
  }

  public void verifyScope(AnalyticsQueryRequest request, UserPrincipal principal) {
    RoleFlags roles = resolveRoleFlags(principal);
    if (roles.hasGlobalReadAccess()) {
      return;
    }

    boolean isQa = roles.isQa();
    boolean isLecturer = roles.isLecturer();
    boolean isPm = roles.isPm();

    boolean hasProgramVersion =
        request.getProgramVersionId() != null && !request.getProgramVersionId().isBlank();
    boolean hasCourse = request.getCourseId() != null && !request.getCourseId().isBlank();
    boolean hasSections = request.getSectionIds() != null && !request.getSectionIds().isEmpty();

    // Ràng buộc cho PROGRAM_MANAGER: Không cho phép truy vấn toàn hệ thống khi bỏ trống tham số
    if (isPm && !isQa) {
      if (!hasProgramVersion && !hasCourse) {
        throw new AccessDeniedException(
            "Quản lý CTĐT phải chỉ định phiên bản CTĐT hoặc học phần thuộc phạm vi quản lý");
      }
      if (request.getDimension() == AnalyticsDimension.ASSESSMENT_COMPONENT) {
        boolean validCourse =
            hasCourse
                && scopeAuthorizationService.canAccessCourse(
                    principal, request.getCourseId(), AccessType.READ);
        boolean validPv =
            hasProgramVersion
                && scopeAuthorizationService.canAccessProgramVersion(
                    principal, request.getProgramVersionId(), AccessType.READ);
        if (!validCourse && !validPv) {
          throw new AccessDeniedException(
              "Quản lý CTĐT phải chỉ định phiên bản CTĐT hoặc học phần thuộc phạm vi quản lý khi xem phân rã thành phần đánh giá");
        }
      }
    }

    // Ràng buộc cho LECTURER: Không cho phép truy cập báo cáo ngoài phạm vi phân công giảng dạy
    if (isLecturer && !isPm && !isQa) {
      if (request.getDimension() == AnalyticsDimension.COHORT) {
        throw new AccessDeniedException(
            "Giảng viên không có quyền truy cập báo cáo chuẩn đầu ra theo khóa");
      }

      if (request.getDimension() == AnalyticsDimension.TIME_TERM) {
        if (!hasCourse && !hasSections) {
          throw new AccessDeniedException(
              "Giảng viên phải chỉ định học phần hoặc lớp học phần phụ trách khi xem xu hướng thời gian");
        }
      }

      if (request.getDimension() == AnalyticsDimension.ASSESSMENT_COMPONENT) {
        if (!hasCourse || !isLecturerTaughtCourse(principal, request.getCourseId())) {
          throw new AccessDeniedException(
              "Giảng viên phải chỉ định học phần phụ trách khi xem phân rã thành phần đánh giá");
        }
      }

      if (request.getDimension() == AnalyticsDimension.CURRICULUM_CLASSIFICATION) {
        if (request.getClassificationType() == null
            || request.getClassificationType() == CurriculumClassificationType.PLO_CATEGORY) {
          throw new AccessDeniedException(
              "Giảng viên không có quyền truy cập báo cáo phân loại PLO");
        }
        if (!hasCourse) {
          throw new AccessDeniedException(
              "Giảng viên chỉ được xem phân loại chương trình trong phạm vi học phần phụ trách");
        }
      }

      if (request.getDimension() == AnalyticsDimension.COURSE_LECTURER) {
        if (!hasCourse && !hasSections) {
          throw new AccessDeniedException(
              "Giảng viên phải chỉ định học phần hoặc lớp học phần phụ trách khi xem hiệu quả giảng dạy");
        }
        if (hasCourse && !isLecturerTaughtCourse(principal, request.getCourseId())) {
          throw new AccessDeniedException(
              "Giảng viên không phụ trách học phần: " + request.getCourseId());
        }
        if (request.getLecturerId() != null && !request.getLecturerId().equals(principal.getId())) {
          throw new AccessDeniedException(
              "Giảng viên chỉ được xem hiệu quả giảng dạy của chính mình");
        }
        if (request.getLecturerIds() != null && !request.getLecturerIds().isEmpty()) {
          for (String lId : request.getLecturerIds()) {
            if (!principal.getId().equals(lId)) {
              throw new AccessDeniedException(
                  "Giảng viên chỉ được xem hiệu quả giảng dạy của chính mình");
            }
          }
        }
      }

      if (request.getDimension() == AnalyticsDimension.STUDENT) {
        if (!hasCourse && !hasSections) {
          throw new AccessDeniedException(
              "Giảng viên phải chỉ định học phần hoặc lớp học phần phụ trách khi xem kết quả theo sinh viên");
        }
        if (hasCourse && !isLecturerTaughtCourse(principal, request.getCourseId())) {
          throw new AccessDeniedException(
              "Giảng viên không phụ trách học phần: " + request.getCourseId());
        }
      }
    }

    // Kiểm tra quyền theo sectionIds nếu có
    if (hasSections) {
      for (String secId : request.getSectionIds()) {
        if (!scopeAuthorizationService.canAccessSection(principal, secId, AccessType.READ)) {
          throw new AccessDeniedException("Không có quyền truy cập lớp học phần: " + secId);
        }
      }
    }

    // Kiểm tra quyền theo courseId nếu có
    if (hasCourse) {
      boolean canAccessCourse =
          scopeAuthorizationService.canAccessCourse(
              principal, request.getCourseId(), AccessType.READ);
      if (!canAccessCourse) {
        // Cho phép Giảng viên nếu phụ trách ít nhất một lớp học phần trong môn học này
        boolean teachesSectionInCourse = isLecturerTaughtCourse(principal, request.getCourseId());
        if (!teachesSectionInCourse) {
          throw new AccessDeniedException(
              "Không có quyền truy cập học phần: " + request.getCourseId());
        }
      }
    }

    // Kiểm tra quyền theo programVersionId nếu có
    if (hasProgramVersion) {
      if (!scopeAuthorizationService.canAccessProgramVersion(
          principal, request.getProgramVersionId(), AccessType.READ)) {
        throw new AccessDeniedException(
            "Không có quyền truy cập phiên bản CTĐT: " + request.getProgramVersionId());
      }
    }
  }

  public CalculationRun resolveCalculationRun(
      AnalyticsQueryRequest request, UserPrincipal principal) {
    if (request.getRunId() != null && !request.getRunId().isBlank()) {
      CalculationRun run =
          calculationRunRepository
              .findById(request.getRunId())
              .orElseThrow(
                  () ->
                      new BusinessRuleViolationException(
                          "Không tìm thấy lượt tính toán: " + request.getRunId()));
      if (run.getStatus() != CalculationStatus.SUCCESS) {
        throw new BusinessRuleViolationException(
            "Chỉ được tổng hợp dữ liệu từ lượt tính có trạng thái SUCCESS");
      }
      validateRunAuthorization(run, principal, request);
      return run;
    }

    // Nếu không chỉ định runId, tự động tìm lượt tính SUCCESS gần nhất theo scope
    if (request.getProgramVersionId() != null && !request.getProgramVersionId().isBlank()) {
      List<CalculationRun> runs =
          calculationRunRepository.findByProgramVersionIdOrderByStartedAtDesc(
              request.getProgramVersionId());
      List<CalculationRun> accessibleSuccessRuns =
          runs.stream()
              .filter(r -> r.getStatus() == CalculationStatus.SUCCESS)
              .filter(r -> scopeAuthorizationService.canAccessCalculationRun(principal, r))
              .toList();
      if (!accessibleSuccessRuns.isEmpty()) {
        return selectBestRunForRequest(accessibleSuccessRuns, request);
      }
    }

    // Tìm kiếm trong toàn bộ các lượt tính SUCCESS mới nhất mà người dùng có quyền
    List<CalculationRun> allRuns = calculationRunRepository.findAllByOrderByStartedAtDesc();
    return allRuns.stream()
        .filter(r -> r.getStatus() == CalculationStatus.SUCCESS)
        .filter(r -> scopeAuthorizationService.canAccessCalculationRun(principal, r))
        .findFirst()
        .orElse(null);
  }

  private CalculationRun selectBestRunForRequest(
      List<CalculationRun> runs, AnalyticsQueryRequest request) {
    boolean isCohortLevelAnalytics =
        request.getDimension() == AnalyticsDimension.COHORT
            || (request.getDimension() == AnalyticsDimension.CURRICULUM_CLASSIFICATION
                && request.getClassificationType() == CurriculumClassificationType.PLO_CATEGORY);
    if (!isCohortLevelAnalytics) {
      return runs.get(0);
    }

    List<String> requestedCohorts =
        request.getCohorts() == null
            ? List.of()
            : request.getCohorts().stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();

    return runs.stream()
        .filter(
            r ->
                (r.getScope() == CalculationScope.PROGRAM
                        || r.getScope() == CalculationScope.COHORT)
                    && coversRequestedCohorts(r, requestedCohorts))
        .findFirst()
        .or(
            () ->
                runs.stream().filter(r -> coversRequestedCohorts(r, requestedCohorts)).findFirst())
        .orElse(runs.get(0));
  }

  private boolean coversRequestedCohorts(CalculationRun run, List<String> requestedCohorts) {
    if (requestedCohorts.isEmpty()) {
      return true;
    }
    if (run.getScopeRef() == null
        || run.getScopeRef().getCohorts() == null
        || run.getScopeRef().getCohorts().isEmpty()) {
      return true;
    }
    Set<String> runCohorts =
        run.getScopeRef().getCohorts().stream()
            .filter(Objects::nonNull)
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .collect(Collectors.toSet());
    return runCohorts.isEmpty() || runCohorts.containsAll(requestedCohorts);
  }

  private boolean isLecturerTaughtCourse(UserPrincipal principal, String courseId) {
    if (courseId == null || courseId.isBlank()) {
      return false;
    }
    if (scopeAuthorizationService.canAccessCourse(principal, courseId, AccessType.READ)) {
      return true;
    }
    return courseSectionRepository.findByCourseId(courseId.trim()).stream()
        .anyMatch(
            s -> scopeAuthorizationService.canAccessLoadedSection(principal, s, AccessType.READ));
  }

  private void validateRunAuthorization(
      CalculationRun run, UserPrincipal principal, AnalyticsQueryRequest request) {
    RoleFlags roles = resolveRoleFlags(principal);
    if (roles.hasGlobalReadAccess()) {
      return;
    }

    boolean isQa = roles.isQa();
    boolean isPm = roles.isPm();
    boolean isLecturer = roles.isLecturer();

    if (isPm && !isQa) {
      boolean authorized = false;
      String pvId = run.getProgramVersionId();
      if (pvId != null && !pvId.isBlank()) {
        try {
          if (scopeAuthorizationService.canAccessProgramVersion(principal, pvId, AccessType.READ)) {
            authorized = true;
          }
        } catch (Exception ignored) {
          // Tiếp tục kiểm tra phạm vi học phần nếu có
        }
      }
      if (!authorized && run.getScopeRef() != null && run.getScopeRef().getCourseIds() != null) {
        authorized =
            run.getScopeRef().getCourseIds().stream()
                .anyMatch(
                    cId ->
                        scopeAuthorizationService.canAccessCourse(principal, cId, AccessType.READ));
      }

      if (!authorized) {
        throw new AccessDeniedException("Không có quyền truy cập lượt tính toán: " + run.getId());
      }
    } else if (isLecturer && !isPm && !isQa) {
      boolean authorized = false;
      if (run.getScopeRef() != null) {
        if (run.getScopeRef().getSectionIds() != null
            && !run.getScopeRef().getSectionIds().isEmpty()) {
          authorized =
              run.getScopeRef().getSectionIds().stream()
                  .anyMatch(
                      sId ->
                          scopeAuthorizationService.canAccessSection(
                              principal, sId, AccessType.READ));
        }
        if (!authorized
            && run.getScopeRef().getCourseIds() != null
            && !run.getScopeRef().getCourseIds().isEmpty()) {
          authorized =
              run.getScopeRef().getCourseIds().stream()
                  .anyMatch(cId -> isLecturerTaughtCourse(principal, cId));
        }
      }

      if (!authorized
          && run.getProgramVersionId() != null
          && !run.getProgramVersionId().isBlank()) {
        String courseId = request.getCourseId();
        if ((courseId == null || courseId.isBlank())
            && request.getSectionIds() != null
            && !request.getSectionIds().isEmpty()) {
          courseId =
              courseSectionRepository
                  .findById(request.getSectionIds().get(0))
                  .map(CourseSection::getCourseId)
                  .orElse(null);
        }
        if (courseId != null
            && !courseId.isBlank()
            && isLecturerTaughtCourse(principal, courseId)) {
          authorized =
              programCourseRepository.existsByProgramVersionIdAndCourseId(
                  run.getProgramVersionId(), courseId);
        }
      }

      if (!authorized) {
        throw new AccessDeniedException("Không có quyền truy cập lượt tính toán: " + run.getId());
      }
    }
  }
}
