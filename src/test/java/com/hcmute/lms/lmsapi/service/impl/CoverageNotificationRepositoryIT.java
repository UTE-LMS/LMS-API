package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.hcmute.lms.lmsapi.document.CoverageNotification;
import com.hcmute.lms.lmsapi.repository.CoverageNotificationRepository;
import java.time.Instant;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;

/** DỮ LIỆU THỬ NGHIỆM: truy vấn phân quyền với MongoDB. */
@SpringBootTest
class CoverageNotificationRepositoryIT {
  @Autowired private CoverageNotificationRepository notifications;

  @Test
  void searchUsesRecipientFacultyAndStatus() {
    String recipient = new ObjectId().toHexString();
    String faculty = new ObjectId().toHexString();
    String otherFaculty = new ObjectId().toHexString();
    String section = new ObjectId().toHexString();
    String syllabus = new ObjectId().toHexString();
    String program = new ObjectId().toHexString();
    CoverageNotification visible = null;
    CoverageNotification other = null;
    try {
      visible =
          notifications.save(
              CoverageNotification.builder()
                  .recipientId(recipient)
                  .facultyId(faculty)
                  .sectionId(section)
                  .syllabusId(syllabus)
                  .programVersionId(program)
                  .type("MISSING_CLO_PI_LINK")
                  .affectedStudentCount(1)
                  .createdAt(Instant.now())
                  .openKey(new ObjectId().toHexString())
                  .build());
      other =
          notifications.save(
              CoverageNotification.builder()
                  .recipientId(recipient)
                  .facultyId(otherFaculty)
                  .sectionId(section)
                  .syllabusId(syllabus)
                  .programVersionId(program)
                  .type("MISSING_CLO_PI_LINK")
                  .affectedStudentCount(1)
                  .createdAt(Instant.now())
                  .openKey(new ObjectId().toHexString())
                  .build());
      var page = notifications.search(recipient, faculty, true, false, PageRequest.of(0, 20));
      assertThat(page.getContent())
          .extracting(CoverageNotification::getId)
          .containsExactly(visible.getId());
    } finally {
      if (visible != null) notifications.deleteById(visible.getId());
      if (other != null) notifications.deleteById(other.getId());
    }
  }

  @Test
  void resolvedNotificationReleasesUniqueOpenKey() {
    String id = new ObjectId().toHexString();
    String key = new ObjectId().toHexString();
    CoverageNotification first = null;
    CoverageNotification second = null;
    try {
      first =
          notifications.save(
              CoverageNotification.builder()
                  .recipientId(id)
                  .facultyId(id)
                  .sectionId(id)
                  .syllabusId(id)
                  .programVersionId(id)
                  .type("MISSING_CLO_PI_LINK")
                  .affectedStudentCount(1)
                  .createdAt(Instant.now())
                  .openKey(key)
                  .build());
      first.setResolvedAt(Instant.now());
      first.setOpenKey(null);
      first = notifications.save(first);
      second =
          notifications.save(
              CoverageNotification.builder()
                  .recipientId(id)
                  .facultyId(id)
                  .sectionId(id)
                  .syllabusId(id)
                  .programVersionId(id)
                  .type("MISSING_CLO_PI_LINK")
                  .affectedStudentCount(1)
                  .createdAt(Instant.now())
                  .openKey(key)
                  .build());
      assertThat(second.getId()).isNotEqualTo(first.getId());
    } finally {
      if (first != null) notifications.deleteById(first.getId());
      if (second != null) notifications.deleteById(second.getId());
    }
  }
}
