package com.hcmute.lms.lmsapi.dto.score;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Thống kê tóm tắt điểm của toàn bộ bài kiểm tra (không phụ thuộc phân trang) để Frontend dựng biểu
 * đồ Đạt / Không đạt và biểu đồ Phổ điểm.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentScoreSummaryResponse {

  private String assessmentId;
  private String sectionId;
  private PassFailSummary passFail;
  private ScoreDistributionSummary scoreDistribution;

  /** Tổng hợp Đạt / Không đạt / Thiếu dữ liệu cho toàn bài và theo từng CLO. */
  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class PassFailSummary {
    /** Tổng số sinh viên ghi danh (ENROLLED) trong lớp của bài kiểm tra. */
    private long enrolled;

    /** Số sinh viên có đủ kết quả để xét đạt/không đạt ({@code passed != null}). */
    private long evaluated;

    /** Số sinh viên đạt toàn bộ CLO của bài ({@code studentPassed == true}). */
    private long passed;

    /** Số sinh viên không đạt ({@code studentPassed == false}). */
    private long failed;

    /**
     * Số sinh viên chưa có kết quả hoặc thiếu dữ liệu ({@code studentPassed == null}); không gộp
     * vào {@code failed}.
     */
    private long insufficientData;

    /**
     * Tỷ lệ đạt trên số sinh viên đã đánh giá ({@code passed / evaluated}); null khi evaluated=0.
     */
    private Double passRate;

    /** Tỷ lệ đạt trên sĩ số lớp ({@code passed / enrolled}); null khi enrolled=0. */
    private Double passRateOfEnrolled;

    /** Thống kê đạt / không đạt / thiếu dữ liệu theo từng CLO của bài. */
    private List<CloPassFailSummary> byClo;
  }

  /** Thống kê Đạt / Không đạt / Thiếu dữ liệu của một CLO trong bài kiểm tra. */
  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class CloPassFailSummary {
    private String cloId;
    private String cloCode;

    /** Ngưỡng đạt CLO (thang 0..1) lấy từ cấu hình/kết quả attainment hiện có; null nếu chưa có. */
    private Double passThreshold;

    private long evaluated;
    private long passed;
    private long failed;
    private long insufficientData;

    /**
     * Tỷ lệ đạt trên số sinh viên đã đánh giá ({@code passed / evaluated}); null khi evaluated=0.
     */
    private Double passRate;

    /** Tỷ lệ đạt trên sĩ số lớp ({@code passed / enrolled}); null khi enrolled=0. */
    private Double passRateOfEnrolled;
  }

  /** Phổ điểm tổng của toàn bộ sinh viên đã có điểm trong bài kiểm tra. */
  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class ScoreDistributionSummary {
    /** Tổng điểm tối đa suy từ ma trận câu hỏi của bài; null nếu chưa có ma trận hoặc <= 0. */
    private Double maxTotalScore;

    /** Số sinh viên trong lớp có bản ghi điểm hợp lệ đưa vào phổ điểm. */
    private long scoredCount;

    /**
     * Số sinh viên trong lớp chưa có bản ghi điểm / thiếu dữ liệu; không quy đổi thành điểm 0 trong
     * {@code buckets}, {@code mean}, {@code min}.
     */
    private long unscoredCount;

    /** Điểm trung bình của các sinh viên đã có điểm; null khi {@code scoredCount == 0}. */
    private Double mean;

    /** Điểm thấp nhất của các sinh viên đã có điểm; null khi {@code scoredCount == 0}. */
    private Double min;

    /** Điểm cao nhất của các sinh viên đã có điểm; null khi {@code scoredCount == 0}. */
    private Double max;

    /** Phân bố số lượng sinh viên theo các khoảng tỷ lệ % điểm đạt trên {@code maxTotalScore}. */
    private List<ScoreBucket> buckets;
  }

  /** Một khoảng (bucket) trong biểu đồ phổ điểm theo tỷ lệ % đạt được. */
  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class ScoreBucket {
    private String label;
    private double minRatio;
    private double maxRatio;
    private boolean inclusiveMax;
    private long count;
  }
}
