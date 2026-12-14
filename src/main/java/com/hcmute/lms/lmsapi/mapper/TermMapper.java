package com.hcmute.lms.lmsapi.mapper;

import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.dto.section.TermResponse;
import java.util.List;

public interface TermMapper {

  TermResponse toResponse(Term term);

  List<TermResponse> toResponseList(List<Term> terms);
}
