package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.section.AcademicYearCreateRequest;
import com.hcmute.lms.lmsapi.dto.section.AcademicYearGroupResponse;
import com.hcmute.lms.lmsapi.dto.section.TermResponse;
import com.hcmute.lms.lmsapi.dto.section.TermStatusUpdateRequest;
import com.hcmute.lms.lmsapi.enums.TermStatus;
import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.PageableValidationException;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.mapper.TermMapper;
import com.hcmute.lms.lmsapi.mapper.impl.TermMapperImpl;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.repository.TermRepository;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class TermServiceImplTest {

  @Mock private TermRepository termRepository;
  @Mock private SyllabusRepository syllabusRepository;
  @Mock private CourseSectionRepository courseSectionRepository;

  private final TermMapper termMapper = new TermMapperImpl();
  private TermServiceImpl termService;

  @BeforeEach
  void setUp() {
    termService =
        new TermServiceImpl(
            termRepository, syllabusRepository, courseSectionRepository, termMapper);
  }

  @Test
  @DisplayName("createAcademicYear: tự sinh đủ 3 học kỳ HK1, HK2, HK3 với sortOrder và OPEN")
  void createAcademicYear_success() {
    AcademicYearCreateRequest request =
        AcademicYearCreateRequest.builder().academicYear("2025-2026").build();

    when(termRepository.existsByAcademicYear("2025-2026")).thenReturn(false);
    when(termRepository.existsByCodeIn(List.of("2025-2026-HK1", "2025-2026-HK2", "2025-2026-HK3")))
        .thenReturn(false);
    AtomicInteger seq = new AtomicInteger(1);
    when(termRepository.saveAll(anyList()))
        .thenAnswer(
            invocation -> {
              List<Term> list = invocation.getArgument(0);
              list.forEach(t -> t.setId("507f1f77bcf86cd79943901" + seq.getAndIncrement()));
              return list;
            });

    AcademicYearGroupResponse response = termService.createAcademicYear(request);

    assertThat(response.getAcademicYear()).isEqualTo("2025-2026");
    assertThat(response.getTerms())
        .extracting(TermResponse::getCode)
        .containsExactly("2025-2026-HK1", "2025-2026-HK2", "2025-2026-HK3");
    assertThat(response.getTerms()).extracting(TermResponse::getSemester).containsExactly(1, 2, 3);
    assertThat(response.getTerms())
        .extracting(TermResponse::getSortOrder)
        .containsExactly(20251, 20252, 20253);
    assertThat(response.getTerms())
        .extracting(TermResponse::getStatus)
        .containsOnly(TermStatus.OPEN);
  }

  @Test
  @DisplayName("createAcademicYear: năm không liên tiếp (2025-2027) -> ném 422")
  void createAcademicYear_nonConsecutiveYears_throwsException() {
    AcademicYearCreateRequest request =
        AcademicYearCreateRequest.builder().academicYear("2025-2027").build();

    assertThatThrownBy(() -> termService.createAcademicYear(request))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("Năm học không hợp lệ");
    verify(termRepository, never()).saveAll(anyList());
  }

  @Test
  @DisplayName("createAcademicYear: trùng năm học -> ném ngoại lệ xung đột HTTP 409")
  void createAcademicYear_duplicateYear_throwsConflict() {
    AcademicYearCreateRequest request =
        AcademicYearCreateRequest.builder().academicYear("2025-2026").build();
    when(termRepository.existsByAcademicYear("2025-2026")).thenReturn(true);

    assertThatThrownBy(() -> termService.createAcademicYear(request))
        .isInstanceOf(AppException.class)
        .satisfies(
            ex -> {
              AppException appEx = (AppException) ex;
              assertThat(appEx.getHttpStatus()).isEqualTo(HttpStatus.CONFLICT);
            });
    verify(termRepository, never()).saveAll(anyList());
  }

  @Test
  @DisplayName("US-18/AC-2: Đổi trạng thái sang SCORE_LOCKED thành công")
  void updateStatus_toScoreLocked_success() {
    Term term =
        Term.builder()
            .id("507f1f77bcf86cd799439011")
            .code("2025-2026-HK1")
            .status(TermStatus.OPEN)
            .build();
    when(termRepository.findById("507f1f77bcf86cd799439011")).thenReturn(Optional.of(term));
    when(termRepository.save(any(Term.class))).thenAnswer(i -> i.getArgument(0));

    TermStatusUpdateRequest request =
        TermStatusUpdateRequest.builder().status(TermStatus.SCORE_LOCKED).build();

    TermResponse response = termService.updateStatus("507f1f77bcf86cd799439011", request, "admin");

    assertThat(response.getStatus()).isEqualTo(TermStatus.SCORE_LOCKED);
  }

  @Test
  @DisplayName(
      "US-18/AC-3: Mở lại học kỳ SCORE_LOCKED -> OPEN khi có lý do giải trình -> thành công")
  void updateStatus_reopenWithReason_success() {
    Term term =
        Term.builder()
            .id("507f1f77bcf86cd799439011")
            .code("2025-2026-HK1")
            .status(TermStatus.SCORE_LOCKED)
            .build();
    when(termRepository.findById("507f1f77bcf86cd799439011")).thenReturn(Optional.of(term));
    when(termRepository.save(any(Term.class))).thenAnswer(i -> i.getArgument(0));

    TermStatusUpdateRequest request =
        TermStatusUpdateRequest.builder()
            .status(TermStatus.OPEN)
            .reason("Phúc khảo điểm theo quyết định số 123/QĐ-ĐHSPKT")
            .build();

    TermResponse response = termService.updateStatus("507f1f77bcf86cd799439011", request, "admin");

    assertThat(response.getStatus()).isEqualTo(TermStatus.OPEN);
  }

  @Test
  @DisplayName("US-18/AC-3: Mở lại học kỳ SCORE_LOCKED -> OPEN thiếu lý do -> ném ngoại lệ 422")
  void updateStatus_reopenWithoutReason_throwsException() {
    Term term =
        Term.builder()
            .id("507f1f77bcf86cd799439011")
            .code("2025-2026-HK1")
            .status(TermStatus.SCORE_LOCKED)
            .build();
    when(termRepository.findById("507f1f77bcf86cd799439011")).thenReturn(Optional.of(term));

    TermStatusUpdateRequest request =
        TermStatusUpdateRequest.builder().status(TermStatus.OPEN).reason("   ").build();

    assertThatThrownBy(() -> termService.updateStatus("507f1f77bcf86cd799439011", request, "admin"))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("Cần nêu rõ lý do giải trình");
  }

  @Test
  @DisplayName("deleteTerm: Chặn xóa khi học kỳ đang được áp dụng trong đề cương (syllabi) -> 422")
  void deleteTerm_hasSyllabi_throwsException() {
    Term term = Term.builder().id("507f1f77bcf86cd799439011").code("2025-2026-HK1").build();
    when(termRepository.findById("507f1f77bcf86cd799439011")).thenReturn(Optional.of(term));
    when(syllabusRepository.existsByEffectiveFromTermIdOrEffectiveToTermId(
            "507f1f77bcf86cd799439011", "507f1f77bcf86cd799439011"))
        .thenReturn(true);

    assertThatThrownBy(() -> termService.deleteTerm("507f1f77bcf86cd799439011"))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("đang được áp dụng trong đề cương");
    verify(termRepository, never()).delete(any());
  }

  @Test
  @DisplayName("deleteTerm: Chặn xóa khi học kỳ đang có lớp học phần -> 422")
  void deleteTerm_hasSections_throwsException() {
    Term term = Term.builder().id("507f1f77bcf86cd799439011").code("2025-2026-HK1").build();
    when(termRepository.findById("507f1f77bcf86cd799439011")).thenReturn(Optional.of(term));
    when(syllabusRepository.existsByEffectiveFromTermIdOrEffectiveToTermId(
            "507f1f77bcf86cd799439011", "507f1f77bcf86cd799439011"))
        .thenReturn(false);
    when(courseSectionRepository.existsByTermId("507f1f77bcf86cd799439011")).thenReturn(true);

    assertThatThrownBy(() -> termService.deleteTerm("507f1f77bcf86cd799439011"))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("đang có lớp học phần");
    verify(termRepository, never()).delete(any());
  }

  @Test
  @DisplayName("deleteTerm: Xóa thành công khi không có tham chiếu")
  void deleteTerm_success() {
    Term term = Term.builder().id("507f1f77bcf86cd799439011").code("2025-2026-HK1").build();
    when(termRepository.findById("507f1f77bcf86cd799439011")).thenReturn(Optional.of(term));
    when(syllabusRepository.existsByEffectiveFromTermIdOrEffectiveToTermId(
            "507f1f77bcf86cd799439011", "507f1f77bcf86cd799439011"))
        .thenReturn(false);
    when(courseSectionRepository.existsByTermId("507f1f77bcf86cd799439011")).thenReturn(false);

    termService.deleteTerm("507f1f77bcf86cd799439011");

    verify(termRepository).delete(term);
  }

  @Test
  @DisplayName("deleteAcademicYear: xử lý không tồn tại (404), vướng tham chiếu (422) và xóa sạch")
  void deleteAcademicYear_cases() {
    when(termRepository.findByAcademicYearOrderBySemesterAsc("2024-2025")).thenReturn(List.of());
    assertThatThrownBy(() -> termService.deleteAcademicYear("2024-2025"))
        .isInstanceOf(ResourceNotFoundException.class);

    Term k1 = Term.builder().id("k1").code("2025-2026-HK1").academicYear("2025-2026").build();
    Term k2 = Term.builder().id("k2").code("2025-2026-HK2").academicYear("2025-2026").build();
    when(termRepository.findByAcademicYearOrderBySemesterAsc("2025-2026"))
        .thenReturn(List.of(k1, k2));
    when(syllabusRepository.existsByEffectiveFromTermIdOrEffectiveToTermId("k1", "k1"))
        .thenReturn(true);

    assertThatThrownBy(() -> termService.deleteAcademicYear("2025-2026"))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("2025-2026-HK1");
    verify(termRepository, never()).deleteAll(anyList());

    when(syllabusRepository.existsByEffectiveFromTermIdOrEffectiveToTermId("k1", "k1"))
        .thenReturn(false);
    when(courseSectionRepository.existsByTermId("k1")).thenReturn(false);
    when(syllabusRepository.existsByEffectiveFromTermIdOrEffectiveToTermId("k2", "k2"))
        .thenReturn(false);
    when(courseSectionRepository.existsByTermId("k2")).thenReturn(true);

    assertThatThrownBy(() -> termService.deleteAcademicYear("2025-2026"))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("2025-2026-HK2");
    verify(termRepository, never()).deleteAll(anyList());

    when(courseSectionRepository.existsByTermId("k2")).thenReturn(false);
    termService.deleteAcademicYear("2025-2026");
    verify(termRepository).deleteAll(List.of(k1, k2));
  }

  @Test
  @DisplayName("getTerms: lọc theo search/academicYear/status và phân trang đúng biên")
  void getTerms_filterAndPaginate() {
    Term t1 =
        Term.builder()
            .id("t1")
            .code("2025-2026-HK1")
            .academicYear("2025-2026")
            .semester(1)
            .sortOrder(20251)
            .status(TermStatus.OPEN)
            .build();
    Term t2 =
        Term.builder()
            .id("t2")
            .code("2024-2025-HK2")
            .academicYear("2024-2025")
            .semester(2)
            .sortOrder(20242)
            .status(TermStatus.CLOSED)
            .build();
    Term t3 =
        Term.builder()
            .id("t3")
            .code("2024-2025-HK1")
            .academicYear("2024-2025")
            .semester(1)
            .sortOrder(20241)
            .status(TermStatus.OPEN)
            .build();
    when(termRepository.findAllByOrderBySortOrderDesc()).thenReturn(List.of(t1, t2, t3));

    PageResponse<TermResponse> page0 = termService.getTerms(null, null, TermStatus.OPEN, 0, 1);
    assertThat(page0.getContent())
        .extracting(TermResponse::getCode)
        .containsExactly("2025-2026-HK1");
    assertThat(page0.getTotalElements()).isEqualTo(2);
    assertThat(page0.getTotalPages()).isEqualTo(2);
    assertThat(page0.isLast()).isFalse();

    PageResponse<TermResponse> byYear = termService.getTerms(null, "2024-2025", null, 0, 20);
    assertThat(byYear.getContent())
        .extracting(TermResponse::getCode)
        .containsExactly("2024-2025-HK2", "2024-2025-HK1");

    PageResponse<TermResponse> searched = termService.getTerms("2024-2025", null, null, 0, 20);
    assertThat(searched.getContent())
        .extracting(TermResponse::getCode)
        .containsExactly("2024-2025-HK2", "2024-2025-HK1");

    assertThatThrownBy(() -> termService.getTerms(null, null, null, -1, 20))
        .isInstanceOf(PageableValidationException.class);
  }

  @Test
  @DisplayName("getTermsGrouped: năm học giảm dần, học kỳ trong năm tăng dần HK1->HK3, lọc status")
  void getTermsGrouped_ordersAndFilters() {
    Term y26k2 =
        Term.builder()
            .id("1")
            .code("2026-2027-HK2")
            .academicYear("2026-2027")
            .semester(2)
            .sortOrder(20262)
            .status(TermStatus.OPEN)
            .build();
    Term y26k1 =
        Term.builder()
            .id("2")
            .code("2026-2027-HK1")
            .academicYear("2026-2027")
            .semester(1)
            .sortOrder(20261)
            .status(TermStatus.CLOSED)
            .build();
    Term y25k3 =
        Term.builder()
            .id("3")
            .code("2025-2026-HK3")
            .academicYear("2025-2026")
            .semester(3)
            .sortOrder(20253)
            .status(TermStatus.OPEN)
            .build();
    Term y25k1 =
        Term.builder()
            .id("4")
            .code("2025-2026-HK1")
            .academicYear("2025-2026")
            .semester(1)
            .sortOrder(20251)
            .status(TermStatus.OPEN)
            .build();
    when(termRepository.findAllByOrderBySortOrderDesc())
        .thenReturn(List.of(y26k2, y26k1, y25k3, y25k1));

    List<AcademicYearGroupResponse> all = termService.getTermsGrouped(null, null);
    assertThat(all)
        .extracting(AcademicYearGroupResponse::getAcademicYear)
        .containsExactly("2026-2027", "2025-2026");
    assertThat(all.get(0).getTerms())
        .extracting(TermResponse::getCode)
        .containsExactly("2026-2027-HK1", "2026-2027-HK2");
    assertThat(all.get(1).getTerms())
        .extracting(TermResponse::getCode)
        .containsExactly("2025-2026-HK1", "2025-2026-HK3");

    List<AcademicYearGroupResponse> onlyOpen = termService.getTermsGrouped(null, TermStatus.OPEN);
    assertThat(onlyOpen.get(0).getTerms())
        .extracting(TermResponse::getCode)
        .containsExactly("2026-2027-HK2");

    List<AcademicYearGroupResponse> search2025 = termService.getTermsGrouped("2025-2026", null);
    assertThat(search2025)
        .extracting(AcademicYearGroupResponse::getAcademicYear)
        .containsExactly("2025-2026");
  }
}
