package com.hcmute.lms.lmsapi.mapper.impl;

import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.dto.section.TermResponse;
import com.hcmute.lms.lmsapi.mapper.TermMapper;
import java.util.Collections;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class TermMapperImpl implements TermMapper {

  @Override
  public TermResponse toResponse(Term term) {
    if (term == null) {
      return null;
    }
    return TermResponse.builder()
        .id(term.getId())
        .code(term.getCode())
        .academicYear(term.getAcademicYear())
        .semester(term.getSemester())
        .sortOrder(term.getSortOrder())
        .status(term.getStatus())
        .build();
  }

  @Override
  public List<TermResponse> toResponseList(List<Term> terms) {
    if (terms == null || terms.isEmpty()) {
      return Collections.emptyList();
    }
    return terms.stream().map(this::toResponse).toList();
  }
}
