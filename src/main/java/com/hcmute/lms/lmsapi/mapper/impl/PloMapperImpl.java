package com.hcmute.lms.lmsapi.mapper.impl;

import com.hcmute.lms.lmsapi.document.Plo;
import com.hcmute.lms.lmsapi.dto.program.PloResponse;
import com.hcmute.lms.lmsapi.mapper.PloMapper;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class PloMapperImpl implements PloMapper {

  @Override
  public PloResponse toResponse(Plo plo) {
    if (plo == null) {
      return null;
    }
    return PloResponse.builder()
        .id(plo.getId())
        .programVersionId(plo.getProgramVersionId())
        .code(plo.getCode())
        .category(plo.getCategory())
        .contentOriginal(plo.getContentOriginal())
        .contentSummary(plo.getContentSummary())
        .capabilityLevelRaw(plo.getCapabilityLevelRaw())
        .passThreshold(plo.getPassThreshold())
        .reviewNote(plo.getReviewNote())
        .build();
  }

  @Override
  public List<PloResponse> toResponseList(List<Plo> plos) {
    if (plos == null) {
      return new ArrayList<>();
    }
    return plos.stream().map(this::toResponse).toList();
  }
}
