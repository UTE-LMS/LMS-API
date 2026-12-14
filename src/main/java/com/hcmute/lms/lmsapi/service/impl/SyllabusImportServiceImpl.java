package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CloMeasurement;
import com.hcmute.lms.lmsapi.document.CloPiLink;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.document.SyllabusChapter;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.syllabus.CloMeasurementDto;
import com.hcmute.lms.lmsapi.dto.syllabus.CloResponse;
import com.hcmute.lms.lmsapi.dto.syllabus.SyllabusChapterResponse;
import com.hcmute.lms.lmsapi.dto.syllabus.SyllabusCsvImportResponse;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.SyllabusStatus;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.mapper.CloMapper;
import com.hcmute.lms.lmsapi.mapper.CloPiLinkMapper;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CloPiLinkRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.CourseRepository;
import com.hcmute.lms.lmsapi.repository.PiRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusChapterRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.service.SyllabusImportService;
import com.hcmute.lms.lmsapi.service.impl.SyllabusImportParser.ChapterDraft;
import com.hcmute.lms.lmsapi.service.impl.SyllabusImportParser.CloDraft;
import com.hcmute.lms.lmsapi.service.impl.SyllabusImportParser.ParsedSyllabusData;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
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
  private final AssessmentRepository assessmentRepository;
  private final CloMapper cloMapper;
  private final CloPiLinkMapper cloPiLinkMapper;
  private final AuditService auditService;
  private final SyllabusImportParser importParser;

  @Override
  public AssessmentScoreTemplate generateTemplateCsv(String part) {
    return importParser.generateTemplateCsv(part);
  }

  @Override
  public AssessmentScoreTemplate generateTemplateXlsx() {
    return importParser.generateTemplateXlsx();
  }

  @Override
  public SyllabusCsvImportResponse previewSyllabusCsv(
      String courseId,
      String version,
      String effectiveFromTermId,
      MultipartFile file,
      MultipartFile chaptersFile) {
    PreparedSyllabusImport prepared = prepareImport(courseId, version, file, chaptersFile);
    ParsedSyllabusData data = prepared.data();

    String existingSyllabusId = prepared.existingSyllabusOpt().map(Syllabus::getId).orElse(null);
    List<CloResponse> cloResponses = new ArrayList<>(data.clos().size());
    Map<String, CloResponse> cloByUpperCode = new LinkedHashMap<>();
    for (CloDraft d : data.clos()) {
      CloResponse cloRes =
          CloResponse.builder()
              .syllabusId(existingSyllabusId)
              .courseId(courseId)
              .code(d.code())
              .contentOriginal(d.description().isEmpty() ? null : d.description())
              .bloomLevel(d.bloomLevel())
              .measurement(CloMeasurementDto.builder().defaultPassThreshold(d.threshold()).build())
              .build();
      cloResponses.add(cloRes);
      cloByUpperCode.put(d.code().trim().toUpperCase(Locale.ROOT), cloRes);
    }

    List<SyllabusChapterResponse> chapterResponses = new ArrayList<>(data.chapters().size());
    for (ChapterDraft ch : data.chapters()) {
      List<SyllabusChapterResponse.CloBrief> briefs = new ArrayList<>();
      for (String upperCode : ch.cloUpperCodes()) {
        CloResponse cloRes = cloByUpperCode.get(upperCode);
        if (cloRes != null) {
          briefs.add(
              SyllabusChapterResponse.CloBrief.builder()
                  .code(cloRes.getCode())
                  .contentOriginal(cloRes.getContentOriginal())
                  .bloomLevel(cloRes.getBloomLevel())
                  .build());
        }
      }
      chapterResponses.add(
          SyllabusChapterResponse.builder()
              .syllabusId(existingSyllabusId)
              .code(ch.code())
              .title(ch.title())
              .description(ch.description())
              .cloIds(List.of())
              .clos(briefs)
              .build());
    }

    return SyllabusCsvImportResponse.builder()
        .syllabusId(existingSyllabusId)
        .courseId(courseId)
        .version(prepared.trimmedVersion())
        .status(SyllabusStatus.CONFIRMED)
        .cloCount(cloResponses.size())
        .chapterCount(chapterResponses.size())
        .linkCount(prepared.existingLinks().size())
        .warnings(data.warnings())
        .clos(cloResponses)
        .chapters(chapterResponses)
        .links(
            CloPiLinkServiceImpl.toEnrichedResponses(
                prepared.existingLinks(), piRepository, cloPiLinkMapper))
        .build();
  }

  @Override
  @Transactional
  public SyllabusCsvImportResponse importSyllabusCsv(
      String courseId,
      String version,
      String effectiveFromTermId,
      MultipartFile file,
      MultipartFile chaptersFile,
      String actorId) {
    PreparedSyllabusImport prepared = prepareImport(courseId, version, file, chaptersFile);
    ParsedSyllabusData data = prepared.data();

    Syllabus syllabus =
        resolveOrResetDraftSyllabus(
            prepared.existingSyllabusOpt(),
            courseId,
            prepared.trimmedVersion(),
            effectiveFromTermId);
    archiveOtherConfirmedSyllabi(courseId, syllabus.getId());

    List<Clo> savedClos = saveClos(syllabus.getId(), courseId, data.clos());
    Map<String, Clo> cloById = new LinkedHashMap<>();
    Map<String, Clo> cloByUpperCode = new LinkedHashMap<>();
    for (Clo clo : savedClos) {
      cloById.put(clo.getId(), clo);
      cloByUpperCode.put(clo.getCode().trim().toUpperCase(Locale.ROOT), clo);
    }

    List<SyllabusChapter> savedChapters =
        saveAndSyncChapters(
            syllabus.getId(),
            data.chapters(),
            prepared.existingChapters(),
            prepared.removedChapters(),
            cloByUpperCode);

    List<CloPiLink> remappedLinks =
        remapCloPiLinksAfterReimport(
            prepared.existingLinks(), prepared.previousCloCodeById(), cloByUpperCode);

    AuditLogHelper.record(
        auditService,
        AuditAction.IMPORT,
        "syllabi",
        syllabus.getId(),
        null,
        Map.of(
            "cloCount",
            savedClos.size(),
            "chapterCount",
            savedChapters.size(),
            "linkCount",
            remappedLinks.size()),
        "Import đề cương (CLO và Chương học)");

    return SyllabusCsvImportResponse.builder()
        .syllabusId(syllabus.getId())
        .courseId(courseId)
        .version(syllabus.getVersion())
        .status(syllabus.getStatus())
        .cloCount(savedClos.size())
        .chapterCount(savedChapters.size())
        .linkCount(remappedLinks.size())
        .warnings(data.warnings())
        .clos(cloMapper.toResponseList(savedClos))
        .chapters(SyllabusChapterServiceImpl.toResponses(savedChapters, cloById))
        .links(
            CloPiLinkServiceImpl.toEnrichedResponses(remappedLinks, piRepository, cloPiLinkMapper))
        .build();
  }

  private PreparedSyllabusImport prepareImport(
      String courseId, String version, MultipartFile file, MultipartFile chaptersFile) {
    if (!courseRepository.existsById(courseId)) {
      throw new ResourceNotFoundException("Không tìm thấy học phần với id: " + courseId);
    }
    String trimmedVersion = version == null ? "" : version.trim();
    if (trimmedVersion.isEmpty()) {
      throw new BusinessRuleViolationException("Mã phiên bản đề cương không được để trống");
    }

    ParsedSyllabusData data = importParser.parse(file, chaptersFile);

    Optional<Syllabus> existingSyllabusOpt =
        syllabusRepository.findByCourseIdAndVersion(courseId, trimmedVersion);
    if (existingSyllabusOpt.isPresent()
        && existingSyllabusOpt.get().getStatus() == SyllabusStatus.ARCHIVED) {
      throw new BusinessRuleViolationException(
          "Đề cương "
              + trimmedVersion
              + " đã được lưu trữ (ARCHIVED), hãy nhập với mã phiên bản mới");
    }

    Map<String, String> previousCloCodeById = captureExistingCloCodeMap(existingSyllabusOpt);
    List<CloPiLink> existingLinks =
        existingSyllabusOpt.isPresent()
            ? cloPiLinkRepository.findBySyllabusId(existingSyllabusOpt.get().getId())
            : List.of();
    ensureNoLinkedCloRemoved(existingLinks, previousCloCodeById, data.cloUpperCodes());

    List<SyllabusChapter> existingChapters =
        existingSyllabusOpt.isPresent()
            ? syllabusChapterRepository.findBySyllabusIdOrderByCodeAsc(
                existingSyllabusOpt.get().getId())
            : List.of();
    List<SyllabusChapter> removedChapters =
        findRemovedChaptersAndGuardAssessments(
            existingSyllabusOpt, existingChapters, data.chapterUpperCodes());

    return new PreparedSyllabusImport(
        trimmedVersion,
        data,
        existingSyllabusOpt,
        previousCloCodeById,
        existingLinks,
        existingChapters,
        removedChapters);
  }

  private void archiveOtherConfirmedSyllabi(String courseId, String currentSyllabusId) {
    List<Syllabus> confirmedList =
        syllabusRepository.findByCourseIdAndStatus(courseId, SyllabusStatus.CONFIRMED);
    for (Syllabus other : confirmedList) {
      if (!other.getId().equals(currentSyllabusId)) {
        other.setStatus(SyllabusStatus.ARCHIVED);
        syllabusRepository.save(other);
      }
    }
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
      Set<String> newUpperCodes) {
    if (existingLinks.isEmpty()) {
      return;
    }
    for (CloPiLink link : existingLinks) {
      String oldCode = previousCloCodeById.get(link.getCloId());
      if (oldCode != null && !newUpperCodes.contains(oldCode.trim().toUpperCase(Locale.ROOT))) {
        throw new BusinessRuleViolationException(
            "Không thể gỡ bỏ CLO '"
                + oldCode
                + "' khi import lại đề cương vì đang có liên kết PI thuộc phiên bản CTĐT khác");
      }
    }
  }

  private List<SyllabusChapter> findRemovedChaptersAndGuardAssessments(
      Optional<Syllabus> existingSyllabusOpt,
      List<SyllabusChapter> existingChapters,
      Set<String> newChapterUpperCodes) {
    if (existingSyllabusOpt.isEmpty() || existingChapters.isEmpty()) {
      return List.of();
    }
    List<SyllabusChapter> removed = new ArrayList<>();
    for (SyllabusChapter existing : existingChapters) {
      String upper =
          existing.getCode() != null ? existing.getCode().trim().toUpperCase(Locale.ROOT) : "";
      if (!newChapterUpperCodes.contains(upper)) {
        removed.add(existing);
      }
    }
    if (removed.isEmpty()) {
      return List.of();
    }
    List<Assessment> assessments =
        assessmentRepository.findBySyllabusId(existingSyllabusOpt.get().getId());
    Set<String> referencedChapterIds = new HashSet<>();
    for (Assessment assessment : assessments) {
      if (assessment.getChapterIds() != null) {
        referencedChapterIds.addAll(assessment.getChapterIds());
      }
    }
    for (SyllabusChapter chapter : removed) {
      if (referencedChapterIds.contains(chapter.getId())) {
        throw new BusinessRuleViolationException(
            "Không thể xóa chương ["
                + chapter.getCode()
                + "] khi import lại đề cương vì đang được gắn vào bài đánh giá");
      }
    }
    return removed;
  }

  private List<SyllabusChapter> saveAndSyncChapters(
      String syllabusId,
      List<ChapterDraft> drafts,
      List<SyllabusChapter> existingChapters,
      List<SyllabusChapter> removedChapters,
      Map<String, Clo> cloByUpperCode) {
    Map<String, SyllabusChapter> existingByUpperCode = new LinkedHashMap<>();
    for (SyllabusChapter existing : existingChapters) {
      if (existing.getCode() != null) {
        existingByUpperCode.put(existing.getCode().trim().toUpperCase(Locale.ROOT), existing);
      }
    }

    if (!removedChapters.isEmpty()) {
      syllabusChapterRepository.deleteAll(removedChapters);
    }

    List<SyllabusChapter> toSave = new ArrayList<>();
    for (ChapterDraft draft : drafts) {
      List<String> cloIds =
          draft.cloUpperCodes().stream()
              .map(cloByUpperCode::get)
              .filter(c -> c != null)
              .map(Clo::getId)
              .toList();
      SyllabusChapter existing = existingByUpperCode.get(draft.upperCode());
      if (existing != null) {
        existing.setCode(draft.code());
        existing.setTitle(draft.title());
        existing.setDescription(draft.description());
        existing.setCloIds(cloIds);
        toSave.add(existing);
      } else {
        toSave.add(
            SyllabusChapter.builder()
                .syllabusId(syllabusId)
                .code(draft.code())
                .title(draft.title())
                .description(draft.description())
                .cloIds(cloIds)
                .build());
      }
    }
    List<SyllabusChapter> saved = syllabusChapterRepository.saveAll(toSave);
    return saved.stream()
        .sorted(
            Comparator.comparing(SyllabusChapter::getCode, Comparator.nullsLast(String::compareTo)))
        .toList();
  }

  private List<CloPiLink> remapCloPiLinksAfterReimport(
      List<CloPiLink> existingLinks,
      Map<String, String> previousCloCodeById,
      Map<String, Clo> cloByUpperCode) {
    if (existingLinks.isEmpty()) {
      return List.of();
    }
    for (CloPiLink link : existingLinks) {
      String code = previousCloCodeById.get(link.getCloId());
      Clo newClo = code != null ? cloByUpperCode.get(code.trim().toUpperCase(Locale.ROOT)) : null;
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
      // Giữ nguyên clo_pi_links của các CTĐT đang liên kết; chỉ làm mới danh sách CLO rồi remap ID
      cloRepository.deleteBySyllabusId(syl.getId());
      if (effectiveFromTermId != null && !effectiveFromTermId.isBlank()) {
        syl.setEffectiveFromTermId(effectiveFromTermId.trim());
      }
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
            .build());
  }

  private List<Clo> saveClos(String syllabusId, String courseId, List<CloDraft> drafts) {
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
              .build());
    }
    return cloRepository.saveAll(entities);
  }

  private record PreparedSyllabusImport(
      String trimmedVersion,
      ParsedSyllabusData data,
      Optional<Syllabus> existingSyllabusOpt,
      Map<String, String> previousCloCodeById,
      List<CloPiLink> existingLinks,
      List<SyllabusChapter> existingChapters,
      List<SyllabusChapter> removedChapters) {}
}
