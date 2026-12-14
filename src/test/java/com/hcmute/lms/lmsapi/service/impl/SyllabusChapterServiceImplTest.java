package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.SyllabusChapter;
import com.hcmute.lms.lmsapi.dto.syllabus.SyllabusChapterResponse;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusChapterRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import java.util.List;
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
  private static final String CHAPTER_ID = "671dcba5f123456789abc200";
  private static final String CLO1_ID = "671dcba5f123456789abc001";
  private static final String CLO2_ID = "671dcba5f123456789abc002";
  private static final String CLO10_ID = "671dcba5f123456789abc010";

  @Mock private SyllabusChapterRepository chapterRepository;
  @Mock private SyllabusRepository syllabusRepository;
  @Mock private CloRepository cloRepository;

  @InjectMocks private SyllabusChapterServiceImpl service;

  @Test
  @DisplayName("Lấy danh sách chương kèm CLO sắp xếp theo số thứ tự CLO")
  void getChapters_returnsChaptersWithSortedClos() {
    Clo clo1 = Clo.builder().id(CLO1_ID).syllabusId(SYLLABUS_ID).code("CLO1").bloomLevel(2).build();
    Clo clo2 = Clo.builder().id(CLO2_ID).syllabusId(SYLLABUS_ID).code("CLO2").bloomLevel(3).build();
    Clo clo10 =
        Clo.builder().id(CLO10_ID).syllabusId(SYLLABUS_ID).code("CLO10").bloomLevel(4).build();

    SyllabusChapter ch =
        SyllabusChapter.builder()
            .id(CHAPTER_ID)
            .syllabusId(SYLLABUS_ID)
            .code("CH1")
            .title("Chương 1")
            .cloIds(List.of(CLO10_ID, CLO2_ID, CLO1_ID))
            .build();

    when(syllabusRepository.existsById(SYLLABUS_ID)).thenReturn(true);
    when(chapterRepository.findBySyllabusIdOrderByCodeAsc(SYLLABUS_ID)).thenReturn(List.of(ch));
    when(cloRepository.findAllById(any())).thenReturn(List.of(clo10, clo2, clo1));

    List<SyllabusChapterResponse> responses = service.getChapters(SYLLABUS_ID);

    assertThat(responses).hasSize(1);
    assertThat(responses.get(0).getClos())
        .extracting(SyllabusChapterResponse.CloBrief::getCode)
        .containsExactly("CLO1", "CLO2", "CLO10");
  }

  @Test
  @DisplayName("Lấy danh sách chương cho đề cương không tồn tại -> 404")
  void getChapters_missingSyllabus_throwsNotFound() {
    when(syllabusRepository.existsById(SYLLABUS_ID)).thenReturn(false);

    assertThatThrownBy(() -> service.getChapters(SYLLABUS_ID))
        .isInstanceOf(ResourceNotFoundException.class);
  }
}
