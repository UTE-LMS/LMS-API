package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.CalculationRun;
import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.enums.StudentStatus;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.ProgramCourseRepository;
import com.hcmute.lms.lmsapi.repository.StudentRepository;
import com.hcmute.lms.lmsapi.service.ScopeAuthorizationService;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("CalculationScopeResolver Graduation Eligibility Tests (ADR 0029)")
class CalculationScopeResolverTest {

  private static final String PV_A = "671dcba5f123456789abcd01";
  private static final String PV_B = "671dcba5f123456789abcd02";

  @Mock private CourseSectionRepository courseSectionRepository;
  @Mock private ProgramCourseRepository programCourseRepository;
  @Mock private StudentRepository studentRepository;
  @Mock private ScopeAuthorizationService scopeAuthorizationService;

  @InjectMocks private CalculationScopeResolver resolver;

  @Test
  @DisplayName("Includes only GRADUATED students of target programVersion and tracks excluded ones")
  void resolveProgramStudentEligibility_FiltersOnlyGraduatedAndTracksExcludedByStatus() {
    Student grad =
        Student.builder().id("s1").programVersionId(PV_A).status(StudentStatus.GRADUATED).build();
    Student active =
        Student.builder().id("s2").programVersionId(PV_A).status(StudentStatus.ACTIVE).build();
    Student suspended =
        Student.builder().id("s3").programVersionId(PV_A).status(StudentStatus.SUSPENDED).build();
    Student dropped =
        Student.builder().id("s4").programVersionId(PV_A).status(StudentStatus.DROPPED_OUT).build();
    Student otherPv =
        Student.builder().id("s5").programVersionId(PV_B).status(StudentStatus.GRADUATED).build();
    Student noPv =
        Student.builder().id("s6").programVersionId(null).status(StudentStatus.ACTIVE).build();

    when(studentRepository.findAllById(any()))
        .thenReturn(List.of(grad, active, suspended, dropped, otherPv, noPv));

    Set<String> cohortIds = new LinkedHashSet<>(List.of("s1", "s2", "s3", "s4", "s5", "s6"));
    CalculationScopeResolver.ProgramStudentEligibility result =
        resolver.resolveProgramStudentEligibility(cohortIds, PV_A);

    assertThat(result.eligibleByProgramVersion()).containsOnlyKeys(PV_A);
    assertThat(result.eligibleByProgramVersion().get(PV_A)).containsExactly("s1");

    assertThat(result.excludedStudents()).hasSize(3);
    assertThat(result.excludedStudents())
        .extracting(
            CalculationRun.ExcludedStudent::getStudentId,
            CalculationRun.ExcludedStudent::getStatusAtRun)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple("s2", StudentStatus.ACTIVE),
            org.assertj.core.groups.Tuple.tuple("s3", StudentStatus.SUSPENDED),
            org.assertj.core.groups.Tuple.tuple("s4", StudentStatus.DROPPED_OUT));

    assertThat(result.summary().getEligibleGraduatedCount()).isEqualTo(1);
    assertThat(result.summary().getExcludedActiveCount()).isEqualTo(1);
    assertThat(result.summary().getExcludedSuspendedCount()).isEqualTo(1);
    assertThat(result.summary().getExcludedDroppedOutCount()).isEqualTo(1);
  }

  @Test
  @DisplayName("Formats clear breakdown error when 0 GRADUATED students exist")
  void formatNoGraduatedStudentsError_IncludesExactBreakdownOrEmptyScopeMessage() {
    CalculationRun.EligibilitySummary withExcluded =
        CalculationRun.EligibilitySummary.builder()
            .eligibleGraduatedCount(0)
            .excludedActiveCount(12)
            .excludedSuspendedCount(0)
            .excludedDroppedOutCount(3)
            .build();

    String msgWithBreakdown = CalculationScopeResolver.formatNoGraduatedStudentsError(withExcluded);
    assertThat(msgWithBreakdown)
        .contains("GRADUATED")
        .contains("12 đang học (ACTIVE)")
        .contains("3 thôi học (DROPPED_OUT)")
        .doesNotContain("SUSPENDED");

    String msgEmpty =
        CalculationScopeResolver.formatNoGraduatedStudentsError(
            CalculationRun.EligibilitySummary.builder().build());
    assertThat(msgEmpty).contains("không tìm thấy sinh viên nào thuộc phiên bản CTĐT");
  }
}
