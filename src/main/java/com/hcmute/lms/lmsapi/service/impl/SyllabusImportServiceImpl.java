package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AuditEntity;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CloMeasurement;
import com.hcmute.lms.lmsapi.document.CloPiLink;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.document.SyllabusChapter;
import com.hcmute.lms.lmsapi.document.Verification;
import com.hcmute.lms.lmsapi.dto.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.SyllabusCsvImportResponse;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.SyllabusStatus;
import com.hcmute.lms.lmsapi.enums.VerificationStatus;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.mapper.CloMapper;
import com.hcmute.lms.lmsapi.mapper.CloPiLinkMapper;
import com.hcmute.lms.lmsapi.repository.CloPiLinkRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.CourseRepository;
import com.hcmute.lms.lmsapi.repository.PiRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusChapterRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.service.SyllabusImportService;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class SyllabusImportServiceImpl implements SyllabusImportService {

  private final CourseRepository courseRepository;
  private final SyllabusRepository syllabusRepository;
  private final CloRepository cloRepository;
  private final CloPiLinkRepository cloPiLinkRepository;
  private final PiRepository piRepository;
  private final SyllabusChapterRepository syllabusChapterRepository;
  private final CloMapper cloMapper;
  private final CloPiLinkMapper cloPiLinkMapper;
  private final AuditService auditService;

  @Override
  public AssessmentScoreTemplate generateTemplateCsv() {
    String csv =
        "\uFEFF"
            + "cloCode,cloDescription,bloomLevel,defaultPassThreshold\r\n"
            + "CLO1,Hiểu và vận dụng lập trình hướng đối tượng,2,0.6\r\n"
            + "CLO2,Áp dụng thiết kế lớp và kế thừa,3,0.6\r\n"
            + "CLO3,Phân tích bài toán thực tế,4,0.6\r\n";
    return new AssessmentScoreTemplate(
        "syllabus-clo-template.csv", csv.getBytes(StandardCharsets.UTF_8));
  }

  @Override
  @Transactional
  public SyllabusCsvImportResponse importSyllabusCsv(
      String courseId,
      String version,
      String effectiveFromTermId,
      MultipartFile file,
      String actorId) {
    if (!courseRepository.existsById(courseId)) {
      throw new ResourceNotFoundException("Không tìm thấy học phần với id: " + courseId);
    }
    String trimmedVersion = version == null ? "" : version.trim();
    if (trimmedVersion.isEmpty()) {
      throw new BusinessRuleViolationException("Mã phiên bản đề cương không được để trống");
    }

    CsvTextParser.ParsedCsv parsed = CsvTextParser.read(file);
    CsvTextParser.requireColumns(
        parsed.headerIndex(), "cloCode", "bloomLevel", "defaultPassThreshold");

    ParsedSyllabusData data = parseSyllabusRows(parsed);
    Optional<Syllabus> existingSyllabusOpt =
        syllabusRepository.findByCourseIdAndVersion(courseId, trimmedVersion);
    Map<String, String> previousCloCodeById = captureExistingCloCodeMap(existingSyllabusOpt);
    List<CloPiLink> existingLinks =
        existingSyllabusOpt.isPresent()
            ? cloPiLinkRepository.findBySyllabusId(existingSyllabusOpt.get().getId())
            : List.of();
    ensureNoLinkedCloRemoved(existingLinks, previousCloCodeById, data.cloCodes());

    Syllabus syllabus =
        resolveOrResetDraftSyllabus(
            existingSyllabusOpt, courseId, trimmedVersion, effectiveFromTermId);

    Verification verified = Verification.builder().status(VerificationStatus.VERIFIED).build();

    List<Clo> savedClos = saveClos(syllabus.getId(), courseId, data.clos(), verified);
    Map<String, Clo> cloByCode = new LinkedHashMap<>();
    for (Clo clo : savedClos) {
      cloByCode.put(clo.getCode(), clo);
    }
    remapChapterClosAfterReimport(syllabus.getId(), previousCloCodeById, cloByCode);
    List<CloPiLink> remappedLinks =
        remapCloPiLinksAfterReimport(existingLinks, previousCloCodeById, cloByCode);

    AuditLogHelper.record(
        auditService,
        AuditAction.IMPORT,
        "syllabi",
        syllabus.getId(),
        null,
        Map.of("cloCount", savedClos.size(), "linkCount", remappedLinks.size()),
        "Import CSV đề cương");

    return SyllabusCsvImportResponse.builder()
        .syllabusId(syllabus.getId())
        .courseId(courseId)
        .version(syllabus.getVersion())
        .status(syllabus.getStatus())
        .verificationStatus(VerificationStatus.VERIFIED)
        .cloCount(savedClos.size())
        .linkCount(remappedLinks.size())
        .warnings(data.warnings())
        .clos(cloMapper.toResponseList(savedClos))
        .links(
            CloPiLinkServiceImpl.toEnrichedResponses(remappedLinks, piRepository, cloPiLinkMapper))
        .build();
  }

  @Override
  @Transactional
  public SyllabusCsvImportResponse confirmImport(String syllabusId, String actorId) {
    Syllabus syllabus =
        syllabusRepository
            .findById(syllabusId)
            .orElseThrow(
                () -> new ResourceNotFoundException("Không tìm thấy đề cương: " + syllabusId));

    List<Syllabus> confirmedList =
        syllabusRepository.findByCourseIdAndStatus(
            syllabus.getCourseId(), SyllabusStatus.CONFIRMED);
    for (Syllabus other : confirmedList) {
      if (!other.getId().equals(syllabus.getId())) {
        other.setStatus(SyllabusStatus.ARCHIVED);
        syllabusRepository.save(other);
      }
    }

    Verification verified =
        Verification.builder()
            .status(VerificationStatus.VERIFIED)
            .verifiedBy(actorId)
            .verifiedAt(Instant.now())
            .note("Xác nhận từ luồng Import CSV Đề cương")
            .build();

    syllabus.setStatus(SyllabusStatus.CONFIRMED);
    syllabus.setVerification(verified);
    Syllabus saved = syllabusRepository.save(syllabus);

    List<Clo> clos = cloRepository.findBySyllabusIdOrderByCodeAsc(syllabusId);
    for (Clo clo : clos) {
      clo.setVerification(verified);
    }
    cloRepository.saveAll(clos);

    List<CloPiLink> links = cloPiLinkRepository.findBySyllabusId(syllabusId);
    for (CloPiLink link : links) {
      link.setVerification(verified);
    }
    cloPiLinkRepository.saveAll(links);

    auditService.record(
        AuditAction.IMPORT_CONFIRM,
        AuditEntity.builder().collection("syllabi").id(saved.getId()).build(),
        null,
        saved,
        "Xác nhận import đề cương " + saved.getVersion(),
        actorId,
        null);

    return SyllabusCsvImportResponse.builder()
        .syllabusId(saved.getId())
        .courseId(saved.getCourseId())
        .version(saved.getVersion())
        .status(saved.getStatus())
        .verificationStatus(VerificationStatus.VERIFIED)
        .cloCount(clos.size())
        .linkCount(links.size())
        .warnings(List.of())
        .clos(cloMapper.toResponseList(clos))
        .links(CloPiLinkServiceImpl.toEnrichedResponses(links, piRepository, cloPiLinkMapper))
        .build();
  }

  private Map<String, String> captureExistingCloCodeMap(Optional<Syllabus> existing) {
    if (existing.isEmpty()) {
      return Map.of();
    }
    Map<String, String> codeById = new LinkedHashMap<>();
    for (Clo clo : cloRepository.findBySyllabusIdOrderByCodeAsc(existing.get().getId())) {
      codeById.put(clo.getId(), clo.getCode());
    }
    return codeById;
  }

  private void ensureNoLinkedCloRemoved(
      List<CloPiLink> existingLinks,
      Map<String, String> previousCloCodeById,
      Set<String> newCodes) {
    if (existingLinks.isEmpty()) {
      return;
    }
    for (CloPiLink link : existingLinks) {
      String oldCode = previousCloCodeById.get(link.getCloId());
      if (oldCode != null && !newCodes.contains(oldCode)) {
        throw new BusinessRuleViolationException(
            "Không thể gỡ bỏ CLO '"
                + oldCode
                + "' khi import lại đề cương vì đang có liên kết PI thuộc phiên bản CTĐT khác");
      }
    }
  }

  private void remapChapterClosAfterReimport(
      String syllabusId, Map<String, String> previousCloCodeById, Map<String, Clo> cloByCode) {
    if (previousCloCodeById.isEmpty()) {
      return;
    }
    List<SyllabusChapter> chapters =
        syllabusChapterRepository.findBySyllabusIdOrderByCodeAsc(syllabusId);
    if (chapters.isEmpty()) {
      return;
    }
    for (SyllabusChapter chapter : chapters) {
      if (chapter.getCloIds() == null || chapter.getCloIds().isEmpty()) {
        continue;
      }
      List<String> remapped = new ArrayList<>();
      for (String oldCloId : chapter.getCloIds()) {
        String code = previousCloCodeById.get(oldCloId);
        Clo newClo = code != null ? cloByCode.get(code) : null;
        if (newClo != null && !remapped.contains(newClo.getId())) {
          remapped.add(newClo.getId());
        }
      }
      chapter.setCloIds(remapped);
    }
    syllabusChapterRepository.saveAll(chapters);
  }

  private List<CloPiLink> remapCloPiLinksAfterReimport(
      List<CloPiLink> existingLinks,
      Map<String, String> previousCloCodeById,
      Map<String, Clo> cloByCode) {
    if (existingLinks.isEmpty()) {
      return List.of();
    }
    for (CloPiLink link : existingLinks) {
      String code = previousCloCodeById.get(link.getCloId());
      Clo newClo = code != null ? cloByCode.get(code) : null;
      if (newClo != null) {
        link.setCloId(newClo.getId());
      }
    }
    return cloPiLinkRepository.saveAll(existingLinks);
  }

  private Syllabus resolveOrResetDraftSyllabus(
      Optional<Syllabus> existing, String courseId, String version, String effectiveFromTermId) {
    if (existing.isPresent()) {
      Syllabus syl = existing.get();
      if (syl.getStatus() == SyllabusStatus.ARCHIVED) {
        throw new BusinessRuleViolationException(
            "Đề cương " + version + " đã được lưu trữ (ARCHIVED), hãy nhập với mã phiên bản mới");
      }
      // Giữ nguyên clo_pi_links của các CTĐT đang liên kết; chỉ làm mới danh sách CLO rồi remap ID
      cloRepository.deleteBySyllabusId(syl.getId());
      if (effectiveFromTermId != null && !effectiveFromTermId.isBlank()) {
        syl.setEffectiveFromTermId(effectiveFromTermId.trim());
      }
      syl.setVerification(Verification.builder().status(VerificationStatus.VERIFIED).build());
      return syllabusRepository.save(syl);
    }
    return syllabusRepository.save(
        Syllabus.builder()
            .courseId(courseId)
            .version(version)
            .effectiveFromTermId(
                effectiveFromTermId != null && !effectiveFromTermId.isBlank()
                    ? effectiveFromTermId.trim()
                    : null)
            .status(SyllabusStatus.CONFIRMED)
            .verification(Verification.builder().status(VerificationStatus.VERIFIED).build())
            .build());
  }

  private ParsedSyllabusData parseSyllabusRows(CsvTextParser.ParsedCsv parsed) {
    Map<String, CloDraft> clos = new LinkedHashMap<>();
    Set<String> cloCodes = new LinkedHashSet<>();
    List<String> warnings = new ArrayList<>();

    for (int i = 0; i < parsed.rows().size(); i++) {
      int rowNum = i + 2;
      List<String> row = parsed.rows().get(i);
      String cloCode = CsvTextParser.cell(parsed.headerIndex(), row, "cloCode");
      if (cloCode.isEmpty()) {
        throw new BusinessRuleViolationException("Dòng " + rowNum + ": thiếu cloCode");
      }
      int bloomLevel =
          CsvTextParser.parseIntOrDefault(
              CsvTextParser.cell(parsed.headerIndex(), row, "bloomLevel"), 0);
      if (bloomLevel < 1 || bloomLevel > 6) {
        throw new BusinessRuleViolationException(
            "Dòng " + rowNum + ": bloomLevel phải nằm trong [1, 6]");
      }
      double threshold =
          CsvTextParser.parseUnitDouble(
              CsvTextParser.cell(parsed.headerIndex(), row, "defaultPassThreshold"),
              "defaultPassThreshold",
              rowNum);
      String desc = CsvTextParser.cell(parsed.headerIndex(), row, "cloDescription");
      if (clos.containsKey(cloCode)) {
        throw new BusinessRuleViolationException(
            "Dòng " + rowNum + ": mã CLO bị trùng trong tệp: " + cloCode);
      }
      clos.put(cloCode, new CloDraft(cloCode, desc, bloomLevel, threshold));
      cloCodes.add(cloCode);
    }
    return new ParsedSyllabusData(new ArrayList<>(clos.values()), cloCodes, warnings);
  }

  private List<Clo> saveClos(
      String syllabusId, String courseId, List<CloDraft> drafts, Verification verification) {
    List<Clo> entities = new ArrayList<>();
    for (CloDraft d : drafts) {
      entities.add(
          Clo.builder()
              .syllabusId(syllabusId)
              .courseId(courseId)
              .code(d.code())
              .contentOriginal(d.description().isEmpty() ? null : d.description())
              .bloomLevel(d.bloomLevel())
              .measurement(CloMeasurement.builder().defaultPassThreshold(d.threshold()).build())
              .verification(verification)
              .build());
    }
    return cloRepository.saveAll(entities);
  }

  private record CloDraft(String code, String description, int bloomLevel, double threshold) {}

  private record ParsedSyllabusData(
      List<CloDraft> clos, Set<String> cloCodes, List<String> warnings) {}
}
