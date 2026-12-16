package com.hcmute.lms.lmsapi.repository;

import com.hcmute.lms.lmsapi.document.AssessmentCloResult;
import java.util.Collection;
import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface AssessmentCloResultRepository
    extends MongoRepository<AssessmentCloResult, String> {

  List<AssessmentCloResult> findBySectionIdIn(Collection<String> sectionIds);

  List<AssessmentCloResult> findBySectionIdAndAssessmentId(String sectionId, String assessmentId);

  List<AssessmentCloResult> findBySectionIdAndAssessmentIdAndStudentIdIn(
      String sectionId, String assessmentId, Collection<String> studentIds);

  List<AssessmentCloResult> findByAssessmentId(String assessmentId);

  void deleteByAssessmentId(String assessmentId);
}
