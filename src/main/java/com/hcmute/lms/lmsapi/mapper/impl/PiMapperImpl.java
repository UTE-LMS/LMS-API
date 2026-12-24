package com.hcmute.lms.lmsapi.mapper.impl;

import com.hcmute.lms.lmsapi.document.Pi;
import com.hcmute.lms.lmsapi.dto.program.PiResponse;
import com.hcmute.lms.lmsapi.mapper.PiMapper;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class PiMapperImpl implements PiMapper {

  @Override
  public PiResponse toResponse(Pi pi) {
    if (pi == null) {
      return null;
    }
    return PiResponse.builder()
        .id(pi.getId())
        .programVersionId(pi.getProgramVersionId())
        .ploId(pi.getPloId())
        .courseIds(pi.getCourseIds() != null ? List.copyOf(pi.getCourseIds()) : List.of())
        .code(pi.getCode())
        .nameOriginalTerm(pi.getNameOriginalTerm())
        .contentOriginal(pi.getContentOriginal())
        .contentShort(pi.getContentShort())
        .capabilityLevelRaw(pi.getCapabilityLevelRaw())
        .weight(pi.getWeight())
        .passThreshold(pi.getPassThreshold())
        .reviewNote(pi.getReviewNote())
        .build();
  }

  @Override
  public List<PiResponse> toResponseList(List<Pi> pis) {
    if (pis == null) {
      return new ArrayList<>();
    }
    return pis.stream().map(this::toResponse).toList();
  }
}
