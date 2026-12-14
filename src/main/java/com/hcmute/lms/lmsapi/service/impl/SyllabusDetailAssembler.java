package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CloPiLink;
import com.hcmute.lms.lmsapi.document.Pi;
import com.hcmute.lms.lmsapi.document.Plo;
import com.hcmute.lms.lmsapi.document.Program;
import com.hcmute.lms.lmsapi.document.ProgramVersion;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.document.SyllabusChapter;
import com.hcmute.lms.lmsapi.dto.program.PiResponse;
import com.hcmute.lms.lmsapi.dto.program.PloResponse;
import com.hcmute.lms.lmsapi.dto.program.ProgramVersionResponse;
import com.hcmute.lms.lmsapi.dto.syllabus.CloPiLinkResponse;
import com.hcmute.lms.lmsapi.dto.syllabus.SyllabusDetailResponse;
import com.hcmute.lms.lmsapi.dto.syllabus.SyllabusResponse;
import com.hcmute.lms.lmsapi.mapper.CloMapper;
import com.hcmute.lms.lmsapi.mapper.CloPiLinkMapper;
import com.hcmute.lms.lmsapi.mapper.PiMapper;
import com.hcmute.lms.lmsapi.mapper.PloMapper;
import com.hcmute.lms.lmsapi.mapper.ProgramVersionMapper;
import com.hcmute.lms.lmsapi.repository.CloPiLinkRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.PiRepository;
import com.hcmute.lms.lmsapi.repository.PloRepository;
import com.hcmute.lms.lmsapi.repository.ProgramRepository;
import com.hcmute.lms.lmsapi.repository.ProgramVersionRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusChapterRepository;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Helper lắp ráp chi tiết đề cương kèm CLO, chương và ánh xạ CLO–PI theo các phiên bản CTĐT. */
@Component
@RequiredArgsConstructor
class SyllabusDetailAssembler {

  private final ProgramVersionRepository programVersionRepository;
  private final CloRepository cloRepository;
  private final SyllabusChapterRepository chapterRepository;
  private final CloPiLinkRepository cloPiLinkRepository;
  private final PiRepository piRepository;
  private final PloRepository ploRepository;
  private final ProgramRepository programRepository;
  private final CloMapper cloMapper;
  private final PiMapper piMapper;
  private final PloMapper ploMapper;
  private final CloPiLinkMapper cloPiLinkMapper;
  private final ProgramVersionMapper programVersionMapper;

  SyllabusDetailResponse assemble(
      Syllabus syllabus, SyllabusResponse syllabusResponse, Collection<String> programVersionIds) {
    String id = syllabus.getId();
    List<Clo> clos = cloRepository.findBySyllabusIdOrderByCodeAsc(id);
    List<SyllabusChapter> chapters = chapterRepository.findBySyllabusIdOrderByCodeAsc(id);
    List<CloPiLink> allLinks = cloPiLinkRepository.findBySyllabusId(id);

    Set<String> requestedPvIds = new LinkedHashSet<>();
    if (programVersionIds != null) {
      for (String pvId : programVersionIds) {
        if (pvId != null && !pvId.isBlank()) {
          ObjectIdUtils.requireValid(pvId.trim(), "programVersionId");
          requestedPvIds.add(pvId.trim());
        }
      }
    }
    if (requestedPvIds.isEmpty()) {
      allLinks.forEach(
          link -> {
            if (link.getProgramVersionId() != null && !link.getProgramVersionId().isBlank()) {
              requestedPvIds.add(link.getProgramVersionId());
            }
          });
    }

    List<ProgramVersion> versions =
        requestedPvIds.isEmpty() ? List.of() : programVersionRepository.findAllById(requestedPvIds);
    Map<String, ProgramVersion> versionById =
        versions.stream()
            .collect(Collectors.toMap(ProgramVersion::getId, Function.identity(), (a, b) -> a));
    Map<String, Program> programById = new HashMap<>();
    if (!versions.isEmpty()) {
      programRepository
          .findAllById(versions.stream().map(ProgramVersion::getProgramId).distinct().toList())
          .forEach(p -> programById.put(p.getId(), p));
    }

    Map<String, List<Pi>> pisByPv = new HashMap<>();
    Map<String, List<Plo>> plosByPv = new HashMap<>();
    Map<String, String> ploCodeById = new HashMap<>();
    if (!requestedPvIds.isEmpty()) {
      piRepository
          .findByProgramVersionIdInOrderByProgramVersionIdAscCodeAsc(requestedPvIds)
          .forEach(
              pi ->
                  pisByPv
                      .computeIfAbsent(pi.getProgramVersionId(), k -> new ArrayList<>())
                      .add(pi));
      ploRepository
          .findByProgramVersionIdInOrderByProgramVersionIdAscCodeAsc(requestedPvIds)
          .forEach(
              plo -> {
                plosByPv
                    .computeIfAbsent(plo.getProgramVersionId(), k -> new ArrayList<>())
                    .add(plo);
                ploCodeById.put(plo.getId(), plo.getCode());
              });
    }

    Map<String, String> piCodeById = new HashMap<>();
    pisByPv.values().forEach(pis -> pis.forEach(pi -> piCodeById.put(pi.getId(), pi.getCode())));

    Map<String, List<CloPiLink>> linksByPv = new LinkedHashMap<>();
    for (CloPiLink link : allLinks) {
      if (link.getProgramVersionId() != null && !link.getProgramVersionId().isBlank()) {
        linksByPv.computeIfAbsent(link.getProgramVersionId(), k -> new ArrayList<>()).add(link);
      }
    }

    List<SyllabusDetailResponse.ProgramVersionBlock> blocks =
        requestedPvIds.stream()
            .map(
                pvId -> {
                  ProgramVersion version = versionById.get(pvId);
                  ProgramVersionResponse versionResponse =
                      version == null
                          ? null
                          : programVersionMapper.toResponse(
                              version,
                              programById.get(version.getProgramId()),
                              plosByPv.getOrDefault(pvId, List.of()).size(),
                              pisByPv.getOrDefault(pvId, List.of()).size());
                  List<PiResponse> piResponses =
                      pisByPv.getOrDefault(pvId, List.of()).stream()
                          .map(pi -> enrichPi(piMapper.toResponse(pi), ploCodeById))
                          .toList();
                  List<PloResponse> ploResponses =
                      ploMapper.toResponseList(plosByPv.getOrDefault(pvId, List.of()));
                  List<CloPiLinkResponse> linkResponses =
                      cloPiLinkMapper.toResponseList(
                          linksByPv.getOrDefault(pvId, List.of()), piCodeById);
                  return SyllabusDetailResponse.ProgramVersionBlock.builder()
                      .programVersion(versionResponse)
                      .pis(piResponses)
                      .plos(ploResponses)
                      .cloPiLinks(linkResponses)
                      .build();
                })
            .toList();

    return SyllabusDetailResponse.builder()
        .syllabus(syllabusResponse)
        .clos(cloMapper.toResponseList(clos))
        .chapters(SyllabusChapterServiceImpl.toResponses(chapters, cloRepository))
        .programVersions(blocks)
        .build();
  }

  private PiResponse enrichPi(PiResponse piResponse, Map<String, String> ploCodeById) {
    if (piResponse != null && piResponse.getPloId() != null && !piResponse.getPloId().isBlank()) {
      piResponse.setPloCode(ploCodeById.get(piResponse.getPloId()));
    }
    return piResponse;
  }
}
