package com.hcmute.lms.lmsapi.repository;

import com.hcmute.lms.lmsapi.document.SyllabusChapter;
import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SyllabusChapterRepository extends MongoRepository<SyllabusChapter, String> {

  List<SyllabusChapter> findBySyllabusIdOrderByOrderIndexAscCodeAsc(String syllabusId);

  boolean existsBySyllabusIdAndCode(String syllabusId, String code);

  Optional<SyllabusChapter> findBySyllabusIdAndCode(String syllabusId, String code);

  void deleteBySyllabusId(String syllabusId);
}
