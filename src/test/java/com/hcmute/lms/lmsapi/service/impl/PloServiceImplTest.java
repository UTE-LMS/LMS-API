package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.Plo;
import com.hcmute.lms.lmsapi.document.ProgramVersion;
import com.hcmute.lms.lmsapi.dto.program.PloRequest;
import com.hcmute.lms.lmsapi.dto.program.PloResponse;
import com.hcmute.lms.lmsapi.enums.ProgramVersionStatus;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.mapper.PloMapper;
import com.hcmute.lms.lmsapi.repository.PiRepository;
import com.hcmute.lms.lmsapi.repository.PloRepository;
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
@DisplayName("PloServiceImpl Unit Tests (F02 / US-06)")
class PloServiceImplTest {

  private static final String VERSION_ID = "671dcba5f123456789abc002";
  private static final String PLO_ID = "671dcba5f123456789abc003";

  @Mock private PloRepository ploRepository;

  @Mock private PiRepository piRepository;

  @Mock private ProgramVersionRepository programVersionRepository;

  @Mock private PloMapper ploMapper;

  @InjectMocks private PloServiceImpl service;

  private ProgramVersion version(ProgramVersionStatus status) {
    return ProgramVersion.builder().id(VERSION_ID).status(status).build();
  }

  private PloRequest request(String code) {
    return PloRequest.builder().code(code).contentSummary("Nội dung").capabilityLevelRaw(3).build();
  }

  @Test
  @DisplayName("Đọc danh sách và chi tiết PLO vẫn hoạt động khi phiên bản ACTIVE hoặc ARCHIVED")
  void getPlos_activeOrArchived_success() {
    Plo plo = Plo.builder().id(PLO_ID).programVersionId(VERSION_ID).code("PLO1").build();
    when(programVersionRepository.findById(VERSION_ID))
        .thenReturn(Optional.of(version(ProgramVersionStatus.ACTIVE)));
    when(ploRepository.findByProgramVersionIdOrderByCodeAsc(VERSION_ID)).thenReturn(List.of(plo));
    when(ploMapper.toResponseList(List.of(plo)))
        .thenReturn(List.of(PloResponse.builder().id(PLO_ID).code("PLO1").build()));

    assertThat(service.getPlos(VERSION_ID)).hasSize(1);

    when(programVersionRepository.findById(VERSION_ID))
        .thenReturn(Optional.of(version(ProgramVersionStatus.ARCHIVED)));
    when(ploRepository.findByIdAndProgramVersionId(PLO_ID, VERSION_ID))
        .thenReturn(Optional.of(plo));
    when(ploMapper.toResponse(plo))
        .thenReturn(PloResponse.builder().id(PLO_ID).code("PLO1").build());

    assertThat(service.getPlo(VERSION_ID, PLO_ID).getCode()).isEqualTo("PLO1");
  }

  @Test
  @DisplayName("Tạo PLO bị khóa (422 PROGRAM_VERSION_LOCKED) khi phiên bản ACTIVE hoặc ARCHIVED")
  void create_activeOrArchived_locked() {
    when(programVersionRepository.findById(VERSION_ID))
        .thenReturn(Optional.of(version(ProgramVersionStatus.ACTIVE)));

    assertThatThrownBy(() -> service.createPlo(VERSION_ID, request("PLO1")))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("ACTIVE");

    when(programVersionRepository.findById(VERSION_ID))
        .thenReturn(Optional.of(version(ProgramVersionStatus.ARCHIVED)));

    assertThatThrownBy(() -> service.createPlo(VERSION_ID, request("PLO1")))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("ARCHIVED");
    verify(ploRepository, never()).save(any());
  }

  @Test
  @DisplayName("Sửa PLO bị khóa (422 PROGRAM_VERSION_LOCKED) khi phiên bản ACTIVE hoặc ARCHIVED")
  void update_activeOrArchived_locked() {
    when(programVersionRepository.findById(VERSION_ID))
        .thenReturn(Optional.of(version(ProgramVersionStatus.ACTIVE)));

    assertThatThrownBy(() -> service.updatePlo(VERSION_ID, PLO_ID, request("PLO1")))
        .isInstanceOf(BusinessRuleViolationException.class);

    when(programVersionRepository.findById(VERSION_ID))
        .thenReturn(Optional.of(version(ProgramVersionStatus.ARCHIVED)));

    assertThatThrownBy(() -> service.updatePlo(VERSION_ID, PLO_ID, request("PLO1")))
        .isInstanceOf(BusinessRuleViolationException.class);
    verify(ploRepository, never()).save(any());
  }

  @Test
  @DisplayName("Xóa PLO bị khóa (422 PROGRAM_VERSION_LOCKED) khi phiên bản ACTIVE hoặc ARCHIVED")
  void delete_activeOrArchived_locked() {
    when(programVersionRepository.findById(VERSION_ID))
        .thenReturn(Optional.of(version(ProgramVersionStatus.ACTIVE)));

    assertThatThrownBy(() -> service.deletePlo(VERSION_ID, PLO_ID))
        .isInstanceOf(BusinessRuleViolationException.class);

    when(programVersionRepository.findById(VERSION_ID))
        .thenReturn(Optional.of(version(ProgramVersionStatus.ARCHIVED)));

    assertThatThrownBy(() -> service.deletePlo(VERSION_ID, PLO_ID))
        .isInstanceOf(BusinessRuleViolationException.class);
    verify(ploRepository, never()).delete(any());
  }
}
