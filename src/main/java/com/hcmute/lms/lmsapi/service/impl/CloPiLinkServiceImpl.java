package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AuditEntity;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CloPiLink;
import com.hcmute.lms.lmsapi.document.Pi;
import com.hcmute.lms.lmsapi.document.Program;
import com.hcmute.lms.lmsapi.document.ProgramVersion;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.dto.program.PiResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.syllabus.CloPiLinkCellDto;
import com.hcmute.lms.lmsapi.dto.syllabus.CloPiLinkImportResponse;
import com.hcmute.lms.lmsapi.dto.syllabus.CloPiLinkResponse;
import com.hcmute.lms.lmsapi.dto.syllabus.CloPiMatrixResponse;
import com.hcmute.lms.lmsapi.dto.syllabus.CloResponse;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.ProgramVersionStatus;
import com.hcmute.lms.lmsapi.enums.SyllabusStatus;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.mapper.CloMapper;
import com.hcmute.lms.lmsapi.mapper.CloPiLinkMapper;
import com.hcmute.lms.lmsapi.mapper.PiMapper;
import com.hcmute.lms.lmsapi.repository.CloPiLinkRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.PiRepository;
import com.hcmute.lms.lmsapi.repository.ProgramCourseRepository;
import com.hcmute.lms.lmsapi.repository.ProgramRepository;
import com.hcmute.lms.lmsapi.repository.ProgramVersionRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.service.CloPiLinkService;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import com.hcmute.lms.lmsapi.util.XlsxCsvConverter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
public class CloPiLinkServiceImpl implements CloPiLinkService {

  private final CloPiLinkRepository cloPiLinkRepository;
  private final SyllabusRepository syllabusRepository;
  private final CloRepository cloRepository;
  private final PiRepository piRepository;
  private final ProgramVersionRepository programVersionRepository;

  @Autowired(required = false)
  private ProgramRepository programRepository;

  @Autowired(required = false)
  private AuditService auditService;

  private final CoverageNotificationReconciler coverageNotifications;

  private final ProgramCourseRepository programCourseRepository;
  private final CloPiLinkMapper cloPiLinkMapper;
  private final CloMapper cloMapper;
  private final PiMapper piMapper;

  @Override
  public List<CloPiLinkResponse> getLinks(String syllabusId, String programVersionId) {
    requireSyllabus(syllabusId);
    List<CloPiLink> links;
    if (programVersionId != null && !programVersionId.isBlank()) {
      String cleanPvId = programVersionId.trim();
      ObjectIdUtils.requireValid(cleanPvId, "programVersionId");
      links = cloPiLinkRepository.findBySyllabusIdAndProgramVersionId(syllabusId, cleanPvId);
    } else {
      links = cloPiLinkRepository.findBySyllabusId(syllabusId);
    }
    return toEnrichedResponses(links, piRepository, cloPiLinkMapper);
  }

  static List<CloPiLinkResponse> toEnrichedResponses(
      List<CloPiLink> links, PiRepository piRepository, CloPiLinkMapper cloPiLinkMapper) {
    if (links == null || links.isEmpty()) {
      return List.of();
    }
    Set<String> piIds =
        links.stream()
            .map(CloPiLink::getPiId)
            .filter(id -> id != null && !id.isBlank())
            .collect(Collectors.toCollection(LinkedHashSet::new));
    Map<String, String> piCodeById =
        piIds.isEmpty()
            ? Map.of()
            : piRepository.findAllById(piIds).stream()
                .collect(Collectors.toMap(Pi::getId, Pi::getCode, (a, b) -> a));
    return cloPiLinkMapper.toResponseList(links, piCodeById);
  }

  @Override
  public AssessmentScoreTemplate generateImportTemplateCsv(String syllabusId) {
    requireSyllabus(syllabusId);
    List<Clo> clos = cloRepository.findBySyllabusIdOrderByCodeAsc(syllabusId);
    if (clos.isEmpty()) {
      throw new BusinessRuleViolationException(
          "Đề cương chưa có CLO nào để tạo tệp mẫu ánh xạ CLO-PI");
    }
    StringBuilder sb = new StringBuilder("\uFEFFcloCode,piCode,linkWeight\r\n");
    for (Clo clo : clos) {
      sb.append(csvField(clo.getCode())).append(",,\r\n");
    }
    return new AssessmentScoreTemplate(
        "clo-pi-links-template.csv", sb.toString().getBytes(StandardCharsets.UTF_8));
  }

  @Override
  public AssessmentScoreTemplate generateImportTemplate(
      String syllabusId, String programVersionId, String format) {
    Syllabus syllabus = requireSyllabus(syllabusId);
    ObjectIdUtils.requireValid(programVersionId, "programVersionId");
    programVersionRepository
        .findById(programVersionId)
        .orElseThrow(
            () ->
                new ResourceNotFoundException("Phiên bản CTĐT không tồn tại: " + programVersionId));
    if (syllabus.getCourseId() == null
        || !programCourseRepository.existsByProgramVersionIdAndCourseId(
            programVersionId, syllabus.getCourseId())) {
      throw new BusinessRuleViolationException("Học phần của đề cương không thuộc phiên bản CTĐT");
    }
    List<Pi> allowed = piRepository.findByProgramVersionIdOrderByCodeAsc(programVersionId);
    AssessmentScoreTemplate base = generateImportTemplateCsv(syllabusId);
    String csv = new String(base.content(), StandardCharsets.UTF_8);
    if ("xlsx".equalsIgnoreCase(format)) {
      StringBuilder reference = new StringBuilder("piCode,tenPI\n");
      for (Pi pi : allowed) {
        reference
            .append(csvField(pi.getCode()))
            .append(',')
            .append(csvField(pi.getContentShort()))
            .append('\n');
      }
      Map<String, byte[]> sheets = new LinkedHashMap<>();
      sheets.put("Nhap lieu", base.content());
      sheets.put("PI tham khao - khong sua", reference.toString().getBytes(StandardCharsets.UTF_8));
      return new AssessmentScoreTemplate(
          "clo-pi-links-template.xlsx",
          XlsxCsvConverter.fromMultiSheetCsv(sheets, Set.of("PI tham khao - khong sua")));
    }
    String codes = allowed.stream().map(Pi::getCode).collect(Collectors.joining("; "));
    String[] lines = csv.split("\\r\\n");
    StringBuilder enriched = new StringBuilder(lines[0]).append(",PI_hop_le_tham_khao\r\n");
    for (int i = 1; i < lines.length; i++) {
      enriched.append(lines[i]).append(',').append(csvField(codes)).append("\r\n");
    }
    return new AssessmentScoreTemplate(
        "clo-pi-links-template.csv", enriched.toString().getBytes(StandardCharsets.UTF_8));
  }

  @Override
  public CloPiLinkImportResponse previewImportLinks(
      String syllabusId, String programVersionId, MultipartFile file) {
    ParsedImportResult parsed = parseAndValidateImport(syllabusId, programVersionId, file);
    List<CloPiLinkResponse> responses =
        cloPiLinkMapper.toResponseList(parsed.links(), parsed.piCodeById());
    return CloPiLinkImportResponse.builder()
        .syllabusId(syllabusId)
        .programVersionId(programVersionId.trim())
        .linkCount(responses.size())
        .preview(true)
        .warnings(parsed.warnings())
        .links(responses)
        .build();
  }

  @Override
  @Transactional
  public CloPiLinkImportResponse importLinks(
      String syllabusId, String programVersionId, MultipartFile file, String actorId) {
    String cleanPvId = programVersionId != null ? programVersionId.trim() : "";
    ParsedImportResult parsed = parseAndValidateImport(syllabusId, cleanPvId, file);

    cloPiLinkRepository.deleteBySyllabusIdAndProgramVersionId(syllabusId, cleanPvId);
    List<CloPiLink> savedLinks =
        parsed.links().isEmpty() ? List.of() : cloPiLinkRepository.saveAll(parsed.links());

    Set<String> linkedPiIds =
        savedLinks.stream()
            .map(CloPiLink::getPiId)
            .filter(id -> id != null && !id.isBlank())
            .collect(Collectors.toCollection(LinkedHashSet::new));
    addCourseToLinkedPis(parsed.courseId(), linkedPiIds, parsed.piById());

    coverageNotifications.reconcileSyllabus(syllabusId);

    if (auditService != null) {
      Map<String, Object> afterPayload = new HashMap<>();
      afterPayload.put("programVersionId", cleanPvId);
      afterPayload.put("linkCount", savedLinks.size());
      if (parsed.facultyId() != null) {
        afterPayload.put("facultyId", parsed.facultyId());
      }
      auditService.record(
          AuditAction.IMPORT,
          AuditEntity.builder().collection("clo_pi_links").id(syllabusId).build(),
          null,
          afterPayload,
          "Import ánh xạ CLO-PI cho phiên bản CTĐT " + cleanPvId,
          actorId,
          null);
    }

    List<CloPiLinkResponse> responses =
        cloPiLinkMapper.toResponseList(savedLinks, parsed.piCodeById());
    return CloPiLinkImportResponse.builder()
        .syllabusId(syllabusId)
        .programVersionId(cleanPvId)
        .linkCount(responses.size())
        .preview(false)
        .warnings(parsed.warnings())
        .links(responses)
        .build();
  }

  private ParsedImportResult parseAndValidateImport(
      String syllabusId, String programVersionId, MultipartFile file) {
    Syllabus syllabus = requireSyllabus(syllabusId);
    if (syllabus.getStatus() == SyllabusStatus.ARCHIVED) {
      throw new BusinessRuleViolationException(
          "SYLLABUS_LOCKED", "Đề cương đã lưu trữ (ARCHIVED), không thể cập nhật ánh xạ CLO-PI");
    }

    ObjectIdUtils.requireValid(programVersionId, "programVersionId");
    String cleanPvId = programVersionId.trim();
    ProgramVersion pv =
        programVersionRepository
            .findById(cleanPvId)
            .orElseThrow(
                () -> new ResourceNotFoundException("Phiên bản CTĐT không tồn tại: " + cleanPvId));
    if (pv.getStatus() == ProgramVersionStatus.ARCHIVED) {
      throw new BusinessRuleViolationException(
          "PROGRAM_VERSION_LOCKED",
          "Phiên bản CTĐT đã lưu trữ (ARCHIVED), không thể cập nhật ánh xạ CLO-PI");
    }
    if ((syllabus.getStatus() == SyllabusStatus.CONFIRMED
            || pv.getStatus() == ProgramVersionStatus.ACTIVE)
        && cloPiLinkRepository.existsBySyllabusIdAndProgramVersionId(syllabusId, cleanPvId)) {
      throw new BusinessRuleViolationException(
          "CLO_PI_LINK_LOCKED",
          "Ánh xạ CLO-PI giữa đề cương và phiên bản CTĐT này đã được thiết lập và khóa, không thể import đè lại");
    }

    if (syllabus.getCourseId() != null
        && !programCourseRepository.existsByProgramVersionIdAndCourseId(
            cleanPvId, syllabus.getCourseId())) {
      throw new BusinessRuleViolationException(
          String.format(
              "Học phần id=[%s] của đề cương không thuộc phiên bản CTĐT id=[%s]",
              syllabus.getCourseId(), cleanPvId));
    }

    Map<String, Clo> cloByCode = new LinkedHashMap<>();
    for (Clo clo : cloRepository.findBySyllabusIdOrderByCodeAsc(syllabusId)) {
      cloByCode.put(clo.getCode(), clo);
    }
    if (cloByCode.isEmpty()) {
      throw new BusinessRuleViolationException("Đề cương chưa có CLO nào để ánh xạ");
    }

    Map<String, Pi> piByCode = new LinkedHashMap<>();
    Map<String, Pi> piById = new LinkedHashMap<>();
    Map<String, String> piCodeById = new LinkedHashMap<>();
    for (Pi pi : piRepository.findByProgramVersionIdOrderByCodeAsc(cleanPvId)) {
      piByCode.put(pi.getCode(), pi);
      piById.put(pi.getId(), pi);
      piCodeById.put(pi.getId(), pi.getCode());
    }

    CsvTextParser.ParsedCsv parsed = CsvTextParser.read(file);
    CsvTextParser.requireColumns(parsed.headerIndex(), "cloCode", "piCode", "linkWeight");

    List<CloPiLink> links = new ArrayList<>();
    List<String> warnings = new ArrayList<>();
    Set<String> seenPairs = new LinkedHashSet<>();

    for (int i = 0; i < parsed.rows().size(); i++) {
      int rowNum = i + 2;
      List<String> row = parsed.rows().get(i);
      String cloCode = CsvTextParser.cell(parsed.headerIndex(), row, "cloCode");
      String piCode = CsvTextParser.cell(parsed.headerIndex(), row, "piCode");
      String rawWeight = CsvTextParser.cell(parsed.headerIndex(), row, "linkWeight");

      if (cloCode.isEmpty()) {
        throw new BusinessRuleViolationException("Dòng " + rowNum + ": thiếu cloCode");
      }
      Clo clo = cloByCode.get(cloCode);
      if (clo == null) {
        throw new BusinessRuleViolationException(
            "Dòng " + rowNum + ": không tìm thấy CLO '" + cloCode + "' trong đề cương");
      }

      if (piCode.isEmpty() && rawWeight.isEmpty()) {
        warnings.add(cloCode + " chưa ánh xạ PI nào.");
        continue;
      }
      if (piCode.isEmpty() || rawWeight.isEmpty()) {
        throw new BusinessRuleViolationException(
            "Dòng "
                + rowNum
                + ": cần điền đủ cả piCode và linkWeight (hoặc để trống cả hai để bỏ qua)");
      }

      Pi pi = piByCode.get(piCode);
      if (pi == null) {
        throw new BusinessRuleViolationException(
            "Dòng " + rowNum + ": không tìm thấy PI '" + piCode + "' trong phiên bản CTĐT đã chọn");
      }

      double weight = CsvTextParser.parseUnitDouble(rawWeight, "linkWeight", rowNum);
      String pairKey = cloCode + "::" + piCode;
      if (!seenPairs.add(pairKey)) {
        throw new BusinessRuleViolationException(
            "Dòng " + rowNum + ": cặp ánh xạ (" + cloCode + ", " + piCode + ") bị trùng trong tệp");
      }

      links.add(
          CloPiLink.builder()
              .programVersionId(cleanPvId)
              .syllabusId(syllabusId)
              .cloId(clo.getId())
              .piId(pi.getId())
              .weight(weight)
              .build());
    }

    String facultyId = resolveProgramFacultyId(pv.getProgramId());
    return new ParsedImportResult(
        links, warnings, piCodeById, piById, syllabus.getCourseId(), facultyId);
  }

  private String resolveProgramFacultyId(String programId) {
    if (programRepository == null || programId == null) {
      return null;
    }
    return programRepository.findById(programId).map(Program::getFacultyId).orElse(null);
  }

  private static String csvField(String value) {
    if (value == null) {
      return "";
    }
    if (value.contains(",") || value.contains("\"")) {
      return "\"" + value.replace("\"", "\"\"") + "\"";
    }
    return value;
  }

  private void addCourseToLinkedPis(
      String courseId, Set<String> linkedPiIds, Map<String, Pi> piById) {
    if (courseId == null || courseId.isBlank() || linkedPiIds.isEmpty()) {
      return;
    }
    List<Pi> toSave = new ArrayList<>();
    for (String piId : linkedPiIds) {
      Pi pi = piById.get(piId);
      if (pi == null) {
        continue;
      }
      List<String> current = pi.getCourseIds() != null ? pi.getCourseIds() : List.of();
      if (!current.contains(courseId)) {
        List<String> updated = new ArrayList<>(current);
        updated.add(courseId);
        pi.setCourseIds(updated);
        toSave.add(pi);
      }
    }
    if (!toSave.isEmpty()) {
      piRepository.saveAll(toSave);
    }
  }

  @Override
  public CloPiMatrixResponse getMatrix(String syllabusId, String programVersionId) {
    requireSyllabus(syllabusId);
    ObjectIdUtils.requireValid(programVersionId, "programVersionId");
    if (!programVersionRepository.existsById(programVersionId)) {
      throw new ResourceNotFoundException("Phiên bản CTĐT không tồn tại: " + programVersionId);
    }

    List<Clo> clos = cloRepository.findBySyllabusIdOrderByCodeAsc(syllabusId);
    List<Pi> pis = piRepository.findByProgramVersionIdOrderByCodeAsc(programVersionId);
    List<CloPiLink> links =
        cloPiLinkRepository.findBySyllabusIdAndProgramVersionId(syllabusId, programVersionId);

    List<CloResponse> cloResponses = cloMapper.toResponseList(clos);
    List<PiResponse> piResponses = piMapper.toResponseList(pis);

    List<CloPiLinkCellDto> cellDtos = new ArrayList<>();
    for (CloPiLink link : links) {
      cellDtos.add(
          CloPiLinkCellDto.builder()
              .linkId(link.getId())
              .cloId(link.getCloId())
              .piId(link.getPiId())
              .weight(link.getWeight())
              .build());
    }

    return CloPiMatrixResponse.builder()
        .syllabusId(syllabusId)
        .programVersionId(programVersionId)
        .clos(cloResponses)
        .pis(piResponses)
        .links(cellDtos)
        .build();
  }

  private Syllabus requireSyllabus(String syllabusId) {
    ObjectIdUtils.requireValid(syllabusId, "syllabusId");
    return syllabusRepository
        .findById(syllabusId)
        .orElseThrow(() -> new ResourceNotFoundException("Đề cương không tồn tại: " + syllabusId));
  }

  private record ParsedImportResult(
      List<CloPiLink> links,
      List<String> warnings,
      Map<String, String> piCodeById,
      Map<String, Pi> piById,
      String courseId,
      String facultyId) {}
}
