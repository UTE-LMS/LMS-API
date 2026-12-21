package com.hcmute.lms.lmsapi.repository.impl;

import com.hcmute.lms.lmsapi.document.CoverageNotification;
import com.hcmute.lms.lmsapi.repository.CoverageNotificationRepositoryCustom;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class CoverageNotificationRepositoryCustomImpl
    implements CoverageNotificationRepositoryCustom {
  private final MongoTemplate mongoTemplate;

  @Override
  public Page<CoverageNotification> search(
      String recipientId, String facultyId, Boolean unread, Boolean resolved, Pageable pageable) {
    Query query = new Query(Criteria.where("recipientId").is(recipientId));
    if (facultyId != null) {
      query.addCriteria(Criteria.where("facultyId").is(facultyId));
    }
    if (unread != null) {
      query.addCriteria(
          unread ? Criteria.where("readAt").is(null) : Criteria.where("readAt").ne(null));
    }
    if (resolved != null) {
      query.addCriteria(
          resolved ? Criteria.where("resolvedAt").ne(null) : Criteria.where("resolvedAt").is(null));
    }
    long total = mongoTemplate.count(query, CoverageNotification.class);
    return new PageImpl<>(
        mongoTemplate.find(query.with(pageable), CoverageNotification.class), pageable, total);
  }
}
