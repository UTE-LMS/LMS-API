package com.hcmute.lms.lmsapi.mapper;

import com.hcmute.lms.lmsapi.document.Program;
import com.hcmute.lms.lmsapi.document.ProgramVersion;
import com.hcmute.lms.lmsapi.dto.program.ProgramVersionResponse;
import java.util.List;

public interface ProgramVersionMapper {

  ProgramVersionResponse toResponse(ProgramVersion programVersion);

  ProgramVersionResponse toResponse(
      ProgramVersion programVersion, Program program, long ploCount, long piCount);

  List<ProgramVersionResponse> toResponseList(List<ProgramVersion> programVersions);
}
