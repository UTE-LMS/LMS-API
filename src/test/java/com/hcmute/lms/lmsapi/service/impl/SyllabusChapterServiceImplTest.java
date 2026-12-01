package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.document.SyllabusChapter;
import com.hcmute.lms.lmsapi.dto.SyllabusChapterRequest;
import com.hcmute.lms.lmsapi.dto.SyllabusChapterResponse;
import com.hcmute.lms.lmsapi.enums.SyllabusStatus;
import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusChapterRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("SyllabusChapterServiceImpl")
class SyllabusChapterServiceImplTest {

  private static final String SYLLABUS_ID = "671dcba5f123456789abc100";
  private static final String OTHER_SYLLABUS_ID = "671dcba5f123456789abc999";
  private static final String CHAPTER_ID = "671dcba5f123456789abc200";
  private static final String CLO1_ID = "671dcba5f123456789abc001";
  private static final String CLO2_ID = "671dcba5f123456789abc002";

  @Mock private SyllabusChapterRepository chapterRepository;
  @Mock private SyllabusRepository syllabusRepository;
  @Mock private CloRepository cloRepository;
  @Mock private AssessmentRepository assessmentRepository;

  @InjectMocks private SyllabusChapterServiceImpl service;

  private Syllabus activeSyllabus() {
    return Syllabus.builder().id(SYLLABUS_ID).status(SyllabusStatus.CONFIRMED).build();
  }

  @Test
  @DisplayName("Tạo chương mới thành công, tự tính orderIndex và trả danh sách CLO theo thứ tự mã")
  void createChapter_success() {
    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.of(activeSyllabus()));
    when(chapterRepository.existsBySyllabusIdAndCode(SYLLABUS_ID, "CH1")).thenReturn(false);
    when(chapterRepository.findBySyllabusIdOrderByOrderIndexAscCodeAsc(SYLLABUS_ID))
        .thenReturn(List.of());
    Clo clo2 = Clo.builder().id(CLO2_ID).syllabusId(SYLLABUS_ID).code("CLO2").bloomLevel(4).build();
    Clo clo1 = Clo.builder().id(CLO1_ID).syllabusId(SYLLABUS_ID).code("CLO1").bloomLevel(3).build();
    when(cloRepository.findAllById(any())).thenReturn(List.of(clo2, clo1));
    when(chapterRepository.save(any(SyllabusChapter.class)))
        .thenAnswer(
            inv -> {
              SyllabusChapter ch = inv.getArgument(0);
              ch.setId(CHAPTER_ID);
              return ch;
            });

    SyllabusChapterResponse response =
        service.createChapter(
            SYLLABUS_ID,
            SyllabusChapterRequest.builder()
                .code("CH1")
                .title("Chương 1: Tổng quan")
                .cloIds(List.of(CLO2_ID, CLO1_ID))
                .build());

    assertThat(response.getId()).isEqualTo(CHAPTER_ID);
    assertThat(response.getOrderIndex()).isEqualTo(1);
    assertThat(response.getClos())
        .extracting(SyllabusChapterResponse.CloBrief::getCode)
        .containsExactly("CLO1", "CLO2");
  }

  @Test
  @DisplayName("Đề cương ARCHIVED bị chặn thêm/sửa/xóa chương")
  void archivedSyllabus_rejectsMutations() {
    Syllabus archived = Syllabus.builder().id(SYLLABUS_ID).status(SyllabusStatus.ARCHIVED).build();
    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.of(archived));

    assertThatThrownBy(
            () ->
                service.createChapter(
                    SYLLABUS_ID,
                    SyllabusChapterRequest.builder().code("CH1").title("Chương 1").build()))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("ARCHIVED");
  }

  @Test
  @DisplayName("Trùng mã chương trong cùng đề cương -> 409 CONFLICT")
  void duplicateCode_throwsConflict() {
    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.of(activeSyllabus()));
    when(chapterRepository.existsBySyllabusIdAndCode(SYLLABUS_ID, "CH1")).thenReturn(true);

    assertThatThrownBy(
            () ->
                service.createChapter(
                    SYLLABUS_ID,
                    SyllabusChapterRequest.builder().code("CH1").title("Chương 1").build()))
        .isInstanceOf(AppException.class)
        .hasMessageContaining("CH1");
  }

  @Test
  @DisplayName("Gán CLO thuộc đề cương khác -> 422")
  void foreignClo_rejected() {
    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.of(activeSyllabus()));
    when(chapterRepository.existsBySyllabusIdAndCode(SYLLABUS_ID, "CH1")).thenReturn(false);
    when(cloRepository.findAllById(any()))
        .thenReturn(
            List.of(Clo.builder().id(CLO1_ID).syllabusId(OTHER_SYLLABUS_ID).code("CLO1").build()));

    assertThatThrownBy(
            () ->
                service.createChapter(
                    SYLLABUS_ID,
                    SyllabusChapterRequest.builder()
                        .code("CH1")
                        .title("Chương 1")
                        .cloIds(List.of(CLO1_ID))
                        .build()))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("không thuộc đề cương");
  }

  @Test
  @DisplayName("Cập nhật chương và xóa chương không bị tham chiếu thành công")
  void updateAndDeleteChapter_success() {
    SyllabusChapter existing =
        SyllabusChapter.builder()
            .id(CHAPTER_ID)
            .syllabusId(SYLLABUS_ID)
            .code("CH1")
            .title("Cũ")
            .orderIndex(1)
            .cloIds(List.of())
            .build();
    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.of(activeSyllabus()));
    when(chapterRepository.findById(CHAPTER_ID)).thenReturn(Optional.of(existing));
    when(chapterRepository.existsBySyllabusIdAndCode(SYLLABUS_ID, "CH1B")).thenReturn(false);
    when(chapterRepository.save(any(SyllabusChapter.class))).thenAnswer(inv -> inv.getArgument(0));
    when(assessmentRepository.existsByChapterIdsContaining(CHAPTER_ID)).thenReturn(false);

    SyllabusChapterResponse updated =
        service.updateChapter(
            SYLLABUS_ID,
            CHAPTER_ID,
            SyllabusChapterRequest.builder()
                .code("CH1B")
                .title("Mới")
                .orderIndex(2)
                .cloIds(List.of())
                .build());
    assertThat(updated.getCode()).isEqualTo("CH1B");
    assertThat(updated.getOrderIndex()).isEqualTo(2);

    service.deleteChapter(SYLLABUS_ID, CHAPTER_ID);
    verify(chapterRepository).delete(existing);
  }

  @Test
  @DisplayName("Không cho xóa chương đang được bài đánh giá tham chiếu -> 409")
  void deleteReferencedChapter_throwsConflict() {
    SyllabusChapter existing =
        SyllabusChapter.builder()
            .id(CHAPTER_ID)
            .syllabusId(SYLLABUS_ID)
            .code("CH1")
            .title("Chương 1")
            .build();
    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.of(activeSyllabus()));
    when(chapterRepository.findById(CHAPTER_ID)).thenReturn(Optional.of(existing));
    when(assessmentRepository.existsByChapterIdsContaining(CHAPTER_ID)).thenReturn(true);

    assertThatThrownBy(() -> service.deleteChapter(SYLLABUS_ID, CHAPTER_ID))
        .isInstanceOf(AppException.class)
        .hasMessageContaining("đang được bài đánh giá tham chiếu");
  }

  @Test
  @DisplayName("Lấy danh sách chương cho đề cương không tồn tại -> 404")
  void getChapters_missingSyllabus_throwsNotFound() {
    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getChapters(SYLLABUS_ID))
        .isInstanceOf(ResourceNotFoundException.class);
  }
}
