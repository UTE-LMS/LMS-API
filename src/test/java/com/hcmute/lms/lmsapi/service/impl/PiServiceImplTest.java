package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.Course;
import com.hcmute.lms.lmsapi.document.Pi;
import com.hcmute.lms.lmsapi.document.ProgramVersion;
import com.hcmute.lms.lmsapi.dto.program.PiRequest;
import com.hcmute.lms.lmsapi.dto.program.PiResponse;
import com.hcmute.lms.lmsapi.enums.ProgramVersionStatus;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.mapper.PiMapper;
import com.hcmute.lms.lmsapi.repository.CourseRepository;
import com.hcmute.lms.lmsapi.repository.PiRepository;
import com.hcmute.lms.lmsapi.repository.PloRepository;
import com.hcmute.lms.lmsapi.repository.ProgramReferenceRepository;
import com.hcmute.lms.lmsapi.repository.ProgramVersionRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("PiServiceImpl Unit Tests (F02 / US-06)")
class PiServiceImplTest {

  private static final String VERSION_ID = "671dcba5f123456789abc002";
  private static final String PLO_ID = "671dcba5f123456789abc003";
  private static final String PI_ID = "671dcba5f123456789abc004";

  @Mock private PiRepository piRepository;

  @Mock private PloRepository ploRepository;

  @Mock private CourseRepository courseRepository;

  @Mock private ProgramVersionRepository programVersionRepository;

  @Mock private ProgramReferenceRepository programReferenceRepository;

  @Mock private PiMapper piMapper;

  @InjectMocks private PiServiceImpl service;

  private ProgramVersion version(ProgramVersionStatus status) {
    return ProgramVersion.builder().id(VERSION_ID).status(status).build();
  }

  private PiRequest request() {
    return PiRequest.builder()
        .ploId(PLO_ID)
        .code("PI1.1")
        .contentShort("Nội dung")
        .capabilityLevelRaw(3)
        .build();
  }

  @Test
  @DisplayName("Đọc danh sách và chi tiết PI vẫn hoạt động khi phiên bản ACTIVE hoặc ARCHIVED")
  void getPis_activeOrArchived_success() {
    Pi pi = Pi.builder().id(PI_ID).programVersionId(VERSION_ID).code("PI1.1").build();
    when(programVersionRepository.findById(VERSION_ID))
        .thenReturn(Optional.of(version(ProgramVersionStatus.ACTIVE)));
    when(piRepository.findByProgramVersionIdOrderByCodeAsc(VERSION_ID)).thenReturn(List.of(pi));
    when(piMapper.toResponseList(List.of(pi)))
        .thenReturn(List.of(PiResponse.builder().id(PI_ID).code("PI1.1").build()));

    assertThat(service.getPis(VERSION_ID)).hasSize(1);

    when(programVersionRepository.findById(VERSION_ID))
        .thenReturn(Optional.of(version(ProgramVersionStatus.ARCHIVED)));
    when(piRepository.findByIdAndProgramVersionId(PI_ID, VERSION_ID)).thenReturn(Optional.of(pi));
    when(piMapper.toResponse(pi)).thenReturn(PiResponse.builder().id(PI_ID).code("PI1.1").build());

    assertThat(service.getPi(VERSION_ID, PI_ID).getCode()).isEqualTo("PI1.1");
    verify(courseRepository, never()).findAllById(any());
  }

  @Test
  @DisplayName("getPis và getPi trả kèm courseIds và courses (id, code, name) đã batch-load")
  void getPis_enrichesCourseIdsAndCourseSummaries() {
    String courseId1 = "671dcba5f123456789abc011";
    String courseId2 = "671dcba5f123456789abc012";
    String missingCourseId = "671dcba5f123456789abc099";
    Pi pi =
        Pi.builder()
            .id(PI_ID)
            .programVersionId(VERSION_ID)
            .ploId(PLO_ID)
            .code("PI1.1")
            .courseIds(List.of(courseId2, courseId1, missingCourseId))
            .build();
    Course c1 = Course.builder().id(courseId1).code("CS101").name("Nhập môn lập trình").build();
    Course c2 = Course.builder().id(courseId2).code("CS202").name("Cấu trúc dữ liệu").build();

    when(programVersionRepository.findById(VERSION_ID))
        .thenReturn(Optional.of(version(ProgramVersionStatus.ACTIVE)));
    when(piRepository.findByProgramVersionIdOrderByCodeAsc(VERSION_ID)).thenReturn(List.of(pi));
    when(piMapper.toResponseList(List.of(pi)))
        .thenReturn(List.of(PiResponse.builder().id(PI_ID).ploId(PLO_ID).code("PI1.1").build()));
    when(courseRepository.findAllById(any())).thenReturn(List.of(c2, c1));

    List<PiResponse> result = service.getPis(VERSION_ID);

    assertThat(result).hasSize(1);
    assertThat(result.get(0).getCourseIds()).containsExactly(courseId2, courseId1, missingCourseId);
    assertThat(result.get(0).getCourses())
        .extracting(PiResponse.CourseSummary::getCode)
        .containsExactly("CS101", "CS202");
  }

  @Test
  @DisplayName("Tạo PI bị khóa (422 PROGRAM_VERSION_LOCKED) khi phiên bản ACTIVE hoặc ARCHIVED")
  void create_activeOrArchived_locked() {
    when(programVersionRepository.findById(VERSION_ID))
        .thenReturn(Optional.of(version(ProgramVersionStatus.ACTIVE)));

    assertThatThrownBy(() -> service.createPi(VERSION_ID, request()))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("ACTIVE");

    when(programVersionRepository.findById(VERSION_ID))
        .thenReturn(Optional.of(version(ProgramVersionStatus.ARCHIVED)));

    assertThatThrownBy(() -> service.createPi(VERSION_ID, request()))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("ARCHIVED");
    verify(piRepository, never()).save(any());
  }

  @Test
  @DisplayName("Sửa PI bị khóa (422 PROGRAM_VERSION_LOCKED) khi phiên bản ACTIVE hoặc ARCHIVED")
  void update_activeOrArchived_locked() {
    when(programVersionRepository.findById(VERSION_ID))
        .thenReturn(Optional.of(version(ProgramVersionStatus.ACTIVE)));

    assertThatThrownBy(() -> service.updatePi(VERSION_ID, PI_ID, request()))
        .isInstanceOf(BusinessRuleViolationException.class);

    when(programVersionRepository.findById(VERSION_ID))
        .thenReturn(Optional.of(version(ProgramVersionStatus.ARCHIVED)));

    assertThatThrownBy(() -> service.updatePi(VERSION_ID, PI_ID, request()))
        .isInstanceOf(BusinessRuleViolationException.class);
    verify(piRepository, never()).save(any());
  }

  @Test
  @DisplayName("Xóa PI bị khóa (422 PROGRAM_VERSION_LOCKED) khi phiên bản ACTIVE hoặc ARCHIVED")
  void delete_activeOrArchived_locked() {
    when(programVersionRepository.findById(VERSION_ID))
        .thenReturn(Optional.of(version(ProgramVersionStatus.ACTIVE)));

    assertThatThrownBy(() -> service.deletePi(VERSION_ID, PI_ID))
        .isInstanceOf(BusinessRuleViolationException.class);

    when(programVersionRepository.findById(VERSION_ID))
        .thenReturn(Optional.of(version(ProgramVersionStatus.ARCHIVED)));

    assertThatThrownBy(() -> service.deletePi(VERSION_ID, PI_ID))
        .isInstanceOf(BusinessRuleViolationException.class);
    verify(piRepository, never()).delete(any());
  }
}
