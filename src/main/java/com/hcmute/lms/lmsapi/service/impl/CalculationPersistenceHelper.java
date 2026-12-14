package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CloPiLink;
import com.hcmute.lms.lmsapi.document.Pi;
import com.hcmute.lms.lmsapi.document.Plo;
import com.hcmute.lms.lmsapi.document.StudentResult;
import com.hcmute.lms.lmsapi.repository.CloPiLinkRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.PiRepository;
import com.hcmute.lms.lmsapi.repository.PloRepository;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.BulkOperations;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

/**
 * Helper tải dữ liệu đầu vào cấp CTĐT (PI, PLO, CLO–PI links, ánh xạ CLO → courseId) và ghi lô kết
 * quả đo lường vào MongoDB, giữ cho {@link ProgramOutcomeCalculationEngine} hoàn toàn thuần.
 */
@Component
@RequiredArgsConstructor
class CalculationPersistenceHelper {

  private static final int BULK_INSERT_BATCH_SIZE = 2000;

  private final CloPiLinkRepository cloPiLinkRepository;
  private final PiRepository piRepository;
  private final PloRepository ploRepository;
  private final CloRepository cloRepository;
  private final MongoTemplate mongoTemplate;

  ProgramCalculationInputs loadProgramCalculationInputs(
      String programVersionId, List<StudentResult> allSectionCloResults) {
    List<Pi> pis = piRepository.findByProgramVersionIdOrderByCodeAsc(programVersionId);
    List<Plo> plos = ploRepository.findByProgramVersionIdOrderByCodeAsc(programVersionId);
    List<CloPiLink> links =
        cloPiLinkRepository.findByProgramVersionId(programVersionId).stream()
            .filter(link -> link.getWeight() != null && link.getWeight() > 0)
            .toList();

    Map<String, String> courseIdByCloId = new HashMap<>();
    Set<String> cloIds = new HashSet<>();
    for (StudentResult sr : allSectionCloResults) {
      if (sr.getSubjectId() != null) {
        cloIds.add(sr.getSubjectId());
      }
    }
    if (!cloIds.isEmpty()) {
      for (Clo clo : cloRepository.findAllById(cloIds)) {
        if (clo.getCourseId() != null && !clo.getCourseId().isBlank()) {
          courseIdByCloId.put(clo.getId(), clo.getCourseId());
        }
      }
    }
    return new ProgramCalculationInputs(pis, plos, links, courseIdByCloId);
  }

  <T> void bulkInsertInBatches(List<T> documents, Class<T> entityClass) {
    if (documents == null || documents.isEmpty()) {
      return;
    }
    for (int i = 0; i < documents.size(); i += BULK_INSERT_BATCH_SIZE) {
      int end = Math.min(i + BULK_INSERT_BATCH_SIZE, documents.size());
      mongoTemplate
          .bulkOps(BulkOperations.BulkMode.UNORDERED, entityClass)
          .insert(documents.subList(i, end))
          .execute();
    }
  }

  record ProgramCalculationInputs(
      List<Pi> pis, List<Plo> plos, List<CloPiLink> links, Map<String, String> courseIdByCloId) {}
}
