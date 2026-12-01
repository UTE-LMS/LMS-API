package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.OutcomeMapping;
import com.hcmute.lms.lmsapi.document.SyllabusChapter;
import com.hcmute.lms.lmsapi.dto.ChapterCoverageResponse;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusChapterRepository;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("AssessmentChapterCoverageEvaluator (Quy tắc Superset)")
class AssessmentChapterCoverageEvaluatorTest {

  private static final String SYLLABUS = "671dcba5f123456789abc100";
  private static final String CH1 = "671dcba5f123456789abc201";
  private static final String CH2 = "671dcba5f123456789abc202";
  private static final String CLO1 = "671dcba5f123456789abc001";
  private static final String CLO2 = "671dcba5f123456789abc002";
  private static final String CLO3 = "671dcba5f123456789abc003";

  @Mock private SyllabusChapterRepository chapterRepository;
  @Mock private CloRepository cloRepository;

  @InjectMocks private AssessmentChapterCoverageEvaluator evaluator;

  private SyllabusChapter chapter(String id, String code, int order, List<String> cloIds) {
    return SyllabusChapter.builder()
        .id(id)
        .syllabusId(SYLLABUS)
        .code(code)
        .title("Chương " + order)
        .orderIndex(order)
        .cloIds(cloIds)
        .build();
  }

  private void stubTwoClos() {
    when(cloRepository.findAllById(any()))
        .thenReturn(
            List.of(
                Clo.builder().id(CLO1).syllabusId(SYLLABUS).code("CLO1").build(),
                Clo.builder().id(CLO2).syllabusId(SYLLABUS).code("CLO2").build()));
  }

  private AssessmentItem item(String code, OutcomeMapping... mappings) {
    return AssessmentItem.builder().code(code).outcomeMappings(List.of(mappings)).build();
  }

  private OutcomeMapping map(String cloId, double maxScore) {
    return OutcomeMapping.builder().cloId(cloId).maxScore(maxScore).build();
  }

  @Test
  @DisplayName(
      "Quy tắc Superset: bài kiểm tra chứa đủ CLO của nhiều chương và thêm CLO ngoài -> covered = true")
  void supersetCoverage_isCovered() {
    when(chapterRepository.findAllById(List.of(CH1, CH2)))
        .thenReturn(
            List.of(chapter(CH1, "CH1", 1, List.of(CLO1)), chapter(CH2, "CH2", 2, List.of(CLO2))));
    stubTwoClos();

    List<AssessmentItem> items =
        List.of(item("C1", map(CLO1, 2.0), map(CLO3, 1.0)), item("C2", map(CLO2, 3.0)));

    ChapterCoverageResponse coverage =
        evaluator.evaluateForItems(SYLLABUS, List.of(CH1, CH2), items);

    assertThat(coverage.isCovered()).isTrue();
    assertThat(coverage.getRequiredCloCodes()).containsExactly("CLO1", "CLO2");
    assertThat(coverage.getCoveredCloCodes()).containsExactly("CLO1", "CLO2");
    assertThat(coverage.getMissingCloCodes()).isEmpty();
    assertThat(coverage.getWarnings()).isEmpty();
  }

  @Test
  @DisplayName("Thiếu CLO của chương -> covered = false kèm danh sách missingCloCodes và cảnh báo")
  void missingChapterClos_returnsWarningWithoutThrowing() {
    when(chapterRepository.findAllById(List.of(CH1)))
        .thenReturn(List.of(chapter(CH1, "CH1", 1, List.of(CLO1, CLO2))));
    stubTwoClos();

    ChapterCoverageResponse coverage =
        evaluator.evaluateForItems(SYLLABUS, List.of(CH1), List.of(item("C1", map(CLO1, 5.0))));

    assertThat(coverage.isCovered()).isFalse();
    assertThat(coverage.getMissingCloCodes()).containsExactly("CLO2");
    assertThat(coverage.getWarnings()).hasSize(1);
    assertThat(coverage.getWarnings().get(0)).contains("CH1").contains("CLO2");
  }

  @Test
  @DisplayName("validateChapterIds từ chối chương trùng hoặc thuộc đề cương khác")
  void validateChapterIds_rejectsDuplicatesAndForeignChapter() {
    assertThatThrownBy(() -> evaluator.validateChapterIds(SYLLABUS, List.of(CH1, CH1)))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("trùng");

    when(chapterRepository.findAllById(any()))
        .thenReturn(
            List.of(
                SyllabusChapter.builder()
                    .id(CH1)
                    .syllabusId("671dcba5f123456789abc999")
                    .code("CH1")
                    .build()));
    assertThatThrownBy(() -> evaluator.validateChapterIds(SYLLABUS, List.of(CH1)))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("không thuộc đề cương");
  }
}
