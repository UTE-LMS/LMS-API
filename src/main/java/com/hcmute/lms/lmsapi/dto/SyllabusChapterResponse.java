package com.hcmute.lms.lmsapi.dto;

import java.time.Instant;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Thông tin chương của đề cương kèm danh sách CLO đã gán. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SyllabusChapterResponse {

  private String id;
  private String syllabusId;
  private String code;
  private String title;
  private String description;
  private Integer orderIndex;
  private List<String> cloIds;
  private List<CloBrief> clos;
  private Instant createdAt;
  private Instant updatedAt;

  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class CloBrief {
    private String id;
    private String code;
    private String contentOriginal;
    private Integer bloomLevel;
  }
}
