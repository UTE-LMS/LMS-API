package com.hcmute.lms.lmsapi.repository;

import com.hcmute.lms.lmsapi.document.CoverageNotification;
import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

/** Truy cập các thông báo về liên kết CLO–PI. */
@Repository
public interface CoverageNotificationRepository
    extends MongoRepository<CoverageNotification, String>, CoverageNotificationRepositoryCustom {
  List<CoverageNotification> findBySectionIdAndResolvedAtIsNull(String sectionId);

  Optional<CoverageNotification> findByIdAndRecipientId(String id, String recipientId);

  long countByRecipientIdAndReadAtIsNull(String recipientId);

  long countByRecipientIdAndFacultyIdAndReadAtIsNull(String recipientId, String facultyId);
}
