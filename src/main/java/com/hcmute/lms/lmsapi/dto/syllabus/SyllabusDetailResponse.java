package com.hcmute.lms.lmsapi.dto.syllabus;

import com.hcmute.lms.lmsapi.dto.program.PiResponse;
import com.hcmute.lms.lmsapi.dto.program.PloResponse;
import com.hcmute.lms.lmsapi.dto.program.ProgramVersionResponse;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Chi tiết đề cương đã ghép sẵn cho một màn hình duy nhất (syllabus + clos + chapters + khối theo
 * từng phiên bản CTĐT), thay cho chuỗi gọi nhiều API rồi tự ghép ở frontend. Mọi id chính đều đi
 * kèm code (kể cả {@code pis[].ploCode}); khối theo phiên bản chỉ chứa các PI/PLO/link thuộc đúng
 * phiên bản đó.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SyllabusDetailResponse {

  private SyllabusResponse syllabus;
  private List<CloResponse> clos;
  private List<SyllabusChapterResponse> chapters;
  private List<ProgramVersionBlock> programVersions;

  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class ProgramVersionBlock {
    private ProgramVersionResponse programVersion;
    private List<PiResponse> pis;
    private List<PloResponse> plos;
    private List<CloPiLinkResponse> cloPiLinks;
  }
}
