package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentCloWeight;
import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.OutcomeMapping;
import com.hcmute.lms.lmsapi.dto.assessment.CloWeightSuggestionResponse;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** DỮ LIỆU THỬ NGHIỆM: trọng số minh họa, giá trị kỳ vọng tính tay. */
@DisplayName("ADR 0028: gợi ý trọng số CLO = phần còn lại của lớp")
class CloWeightSuggesterTest {

  private static final Map<String, String> CODES = Map.of("c1", "CLO1", "c2", "CLO2");

  private static Assessment assessment(String id, AssessmentCloWeight... weights) {
    return Assessment.builder().id(id).cloWeights(List.of(weights)).build();
  }

  private static AssessmentCloWeight weight(String cloId, Double value) {
    return AssessmentCloWeight.builder().cloId(cloId).weight(value).build();
  }

  private static CloWeightSuggestionResponse single(Assessment current, Assessment... section) {
    List<CloWeightSuggestionResponse> result =
        CloWeightSuggester.suggest(current, List.of(section), CODES);
    assertThat(result).hasSize(1);
    return result.get(0);
  }

  @Test
  @DisplayName(
      "Bài khác 30% + 30% -> gợi ý đúng 0,4; trọng số đang khai của bài này không tính vào")
  void suggestsRemainingShare() {
    Assessment current = assessment("a1", weight("c1", 0.9));
    CloWeightSuggestionResponse result =
        single(
            current,
            current,
            assessment("a2", weight("c1", 0.3)),
            assessment("a3", weight("c1", 0.3), weight("c2", 0.5)));

    assertThat(result.getCloCode()).isEqualTo("CLO1");
    assertThat(result.getOtherWeight()).isEqualTo(0.6);
    assertThat(result.getSuggestedWeight()).isEqualTo(0.4);
  }

  @Test
  @DisplayName("Bài khác đã dùng đủ 100% hoặc vượt -> không có gợi ý")
  void nothingLeft() {
    Assessment current = assessment("a1", weight("c1", 0.1));
    assertThat(
            single(
                    current,
                    current,
                    assessment("a2", weight("c1", 0.7)),
                    assessment("a3", weight("c1", 0.3)))
                .getSuggestedWeight())
        .isNull();
    CloWeightSuggestionResponse over =
        single(current, assessment("a2", weight("c1", 0.7)), assessment("a3", weight("c1", 0.5)));
    assertThat(over.getOtherWeight()).isEqualTo(1.2);
    assertThat(over.getSuggestedWeight()).isNull();
  }

  @Test
  @DisplayName("CLO chỉ có trong câu hỏi, chưa khai trọng số, chưa bài nào khác đo -> còn cả 100%")
  void cloOnlyInItems() {
    Assessment current =
        Assessment.builder()
            .id("a1")
            .items(
                List.of(
                    AssessmentItem.builder()
                        .id("i1")
                        .outcomeMappings(
                            List.of(OutcomeMapping.builder().cloId("c2").maxScore(5.0).build()))
                        .build()))
            .build();
    CloWeightSuggestionResponse result =
        single(current, current, assessment("a2", weight("c1", 0.3), weight("c2", null)));

    assertThat(result.getCloId()).isEqualTo("c2");
    assertThat(result.getOtherWeight()).isEqualTo(0.0);
    assertThat(result.getSuggestedWeight()).isEqualTo(1.0);
  }

  @Test
  @DisplayName("Bài chưa có CLO nào -> danh sách rỗng")
  void noClo() {
    assertThat(CloWeightSuggester.suggest(assessment("a1"), List.of(), CODES)).isEmpty();
  }
}
