package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Pi;
import com.hcmute.lms.lmsapi.document.Plo;
import com.hcmute.lms.lmsapi.document.ProgramVersion;
import com.hcmute.lms.lmsapi.dto.program.PiResponse;
import com.hcmute.lms.lmsapi.dto.program.PloResponse;
import com.hcmute.lms.lmsapi.dto.program.ProgramCsvImportResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.ProgramVersionStatus;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.mapper.PiMapper;
import com.hcmute.lms.lmsapi.mapper.PloMapper;
import com.hcmute.lms.lmsapi.repository.PiRepository;
import com.hcmute.lms.lmsapi.repository.PloRepository;
import com.hcmute.lms.lmsapi.repository.ProgramRepository;
import com.hcmute.lms.lmsapi.repository.ProgramVersionRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.service.ProgramImportService;
import com.hcmute.lms.lmsapi.service.impl.ProgramImportParser.ParsedProgramData;
import com.hcmute.lms.lmsapi.service.impl.ProgramImportParser.PiDraft;
import com.hcmute.lms.lmsapi.service.impl.ProgramImportParser.PloDraft;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class ProgramImportServiceImpl implements ProgramImportService {

  private final ProgramRepository programRepository;
  private final ProgramVersionRepository programVersionRepository;
  private final PloRepository ploRepository;
  private final PiRepository piRepository;
  private final PloMapper ploMapper;
  private final PiMapper piMapper;
  private final AuditService auditService;
  private final ProgramImportParser importParser;

  @Override
  public AssessmentScoreTemplate generateTemplateCsv() {
    return importParser.generateTemplateCsv();
  }

  @Override
  public AssessmentScoreTemplate generateTemplateXlsx() {
    return importParser.generateTemplateXlsx();
  }

  @Override
  public ProgramCsvImportResponse previewProgramCsv(
      String programId,
      String version,
      Integer totalCredits,
      Double durationYears,
      String applicableCohort,
      MultipartFile file) {
    if (!programRepository.existsById(programId)) {
      throw new ResourceNotFoundException("Không tìm thấy CTĐT với id: " + programId);
    }
    String trimmedVersion = version == null ? "" : version.trim();
    if (trimmedVersion.isEmpty()) {
      throw new BusinessRuleViolationException("Mã phiên bản CTĐT không được để trống");
    }

    ParsedProgramData data = importParser.readAndParseProgramFile(file);
    Optional<ProgramVersion> existing =
        programVersionRepository.findByProgramIdAndVersion(programId, trimmedVersion);
    if (existing.isPresent() && existing.get().getStatus() == ProgramVersionStatus.ARCHIVED) {
      throw new BusinessRuleViolationException(
          "Phiên bản "
              + trimmedVersion
              + " đã được lưu trữ (ARCHIVED), hãy nhập với mã phiên bản mới");
    }

    String cleanCohort =
        applicableCohort != null && !applicableCohort.trim().isEmpty()
            ? applicableCohort.trim()
            : null;

    List<PloResponse> ploResponses = new ArrayList<>(data.plos().size());
    for (PloDraft d : data.plos()) {
      ploResponses.add(
          PloResponse.builder()
              .code(d.code())
              .category(d.category())
              .contentOriginal(d.name().isEmpty() ? null : d.name())
              .contentSummary(d.name().isEmpty() ? d.code() : d.name())
              .capabilityLevelRaw(d.capabilityLevelRaw())
              .passThreshold(d.passThreshold())
              .build());
    }
    List<PiResponse> piResponses = new ArrayList<>(data.pis().size());
    for (PiDraft d : data.pis()) {
      piResponses.add(
          PiResponse.builder()
              .ploCode(d.ploCode())
              .code(d.code())
              .contentOriginal(d.name().isEmpty() ? null : d.name())
              .contentShort(d.name().isEmpty() ? d.code() : d.name())
              .capabilityLevelRaw(d.capabilityLevelRaw())
              .weight(d.weight())
              .passThreshold(d.passThreshold())
              .build());
    }

    return ProgramCsvImportResponse.builder()
        .programVersionId(existing.map(ProgramVersion::getId).orElse(null))
        .programId(programId)
        .version(trimmedVersion)
        .totalCredits(totalCredits)
        .durationYears(durationYears)
        .applicableCohort(cleanCohort)
        .status(ProgramVersionStatus.ACTIVE)
        .ploCount(ploResponses.size())
        .piCount(piResponses.size())
        .courseCount(0)
        .warnings(List.of())
        .plos(ploResponses)
        .pis(piResponses)
        .build();
  }

  @Override
  @Transactional
  public ProgramCsvImportResponse importProgramCsv(
      String programId,
      String version,
      Integer totalCredits,
      Double durationYears,
      String applicableCohort,
      MultipartFile file,
      String actorId) {
    if (!programRepository.existsById(programId)) {
      throw new ResourceNotFoundException("Không tìm thấy CTĐT với id: " + programId);
    }
    String trimmedVersion = version == null ? "" : version.trim();
    if (trimmedVersion.isEmpty()) {
      throw new BusinessRuleViolationException("Mã phiên bản CTĐT không được để trống");
    }

    ParsedProgramData data = importParser.readAndParseProgramFile(file);
    String cleanCohort =
        applicableCohort != null && !applicableCohort.trim().isEmpty()
            ? applicableCohort.trim()
            : null;
    ProgramVersion pv =
        resolveOrResetDraftVersion(
            programId, trimmedVersion, totalCredits, durationYears, cleanCohort);
    archiveOtherActiveVersions(programId, pv.getId());

    List<Plo> savedPlos = savePlos(pv.getId(), data);
    Map<String, Plo> ploByCode = new LinkedHashMap<>();
    for (Plo plo : savedPlos) {
      ploByCode.put(plo.getCode(), plo);
    }

    List<Pi> savedPis = savePis(pv.getId(), data, ploByCode);

    AuditLogHelper.record(
        auditService,
        AuditAction.IMPORT,
        "program_versions",
        pv.getId(),
        null,
        Map.of("ploCount", savedPlos.size(), "piCount", savedPis.size(), "courseCount", 0),
        "Import CSV CTĐT");

    return ProgramCsvImportResponse.builder()
        .programVersionId(pv.getId())
        .programId(programId)
        .version(pv.getVersion())
        .totalCredits(pv.getTotalCredits())
        .durationYears(pv.getDurationYears())
        .applicableCohort(pv.getApplicableCohort())
        .status(pv.getStatus())
        .ploCount(savedPlos.size())
        .piCount(savedPis.size())
        .courseCount(0)
        .warnings(List.of())
        .plos(ploMapper.toResponseList(savedPlos))
        .pis(piMapper.toResponseList(savedPis))
        .build();
  }

  private void archiveOtherActiveVersions(String programId, String currentVersionId) {
    List<ProgramVersion> activeVersions =
        programVersionRepository.findByProgramIdAndStatus(programId, ProgramVersionStatus.ACTIVE);
    for (ProgramVersion other : activeVersions) {
      if (!other.getId().equals(currentVersionId)) {
        other.setStatus(ProgramVersionStatus.ARCHIVED);
        programVersionRepository.save(other);
      }
    }
  }

  private ProgramVersion resolveOrResetDraftVersion(
      String programId,
      String version,
      Integer totalCredits,
      Double durationYears,
      String applicableCohort) {
    Optional<ProgramVersion> existing =
        programVersionRepository.findByProgramIdAndVersion(programId, version);
    if (existing.isPresent()) {
      ProgramVersion pv = existing.get();
      if (pv.getStatus() == ProgramVersionStatus.ARCHIVED) {
        throw new BusinessRuleViolationException(
            "Phiên bản " + version + " đã được lưu trữ (ARCHIVED), hãy nhập với mã phiên bản mới");
      }
      piRepository.deleteByProgramVersionId(pv.getId());
      ploRepository.deleteByProgramVersionId(pv.getId());
      if (totalCredits != null) {
        pv.setTotalCredits(totalCredits);
      }
      if (durationYears != null) {
        pv.setDurationYears(durationYears);
      }
      if (applicableCohort != null) {
        pv.setApplicableCohort(applicableCohort);
      }
      return programVersionRepository.save(pv);
    }
    return programVersionRepository.save(
        ProgramVersion.builder()
            .programId(programId)
            .version(version)
            .totalCredits(totalCredits)
            .durationYears(durationYears)
            .applicableCohort(applicableCohort)
            .status(ProgramVersionStatus.ACTIVE)
            .build());
  }

  private List<Plo> savePlos(String pvId, ParsedProgramData data) {
    List<Plo> entities = new ArrayList<>();
    for (PloDraft d : data.plos()) {
      entities.add(
          Plo.builder()
              .programVersionId(pvId)
              .code(d.code())
              .category(d.category())
              .contentOriginal(d.name().isEmpty() ? null : d.name())
              .contentSummary(d.name().isEmpty() ? d.code() : d.name())
              .capabilityLevelRaw(d.capabilityLevelRaw())
              .passThreshold(d.passThreshold())
              .build());
    }
    return ploRepository.saveAll(entities);
  }

  private List<Pi> savePis(String pvId, ParsedProgramData data, Map<String, Plo> ploByCode) {
    List<Pi> entities = new ArrayList<>();
    for (PiDraft d : data.pis()) {
      Plo parentPlo = ploByCode.get(d.ploCode());
      entities.add(
          Pi.builder()
              .programVersionId(pvId)
              .ploId(parentPlo.getId())
              .courseIds(List.of())
              .code(d.code())
              .contentOriginal(d.name().isEmpty() ? null : d.name())
              .contentShort(d.name().isEmpty() ? d.code() : d.name())
              .capabilityLevelRaw(d.capabilityLevelRaw())
              .weight(d.weight())
              .passThreshold(d.passThreshold())
              .build());
    }
    return piRepository.saveAll(entities);
  }
}
