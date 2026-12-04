package com.hcmute.lms.lmsapi.repository.impl;

import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.enums.StudentStatus;
import com.hcmute.lms.lmsapi.repository.StudentRepositoryCustom;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class StudentRepositoryCustomImpl implements StudentRepositoryCustom {

  private final MongoTemplate mongoTemplate;

  @Override
  public Page<Student> searchStudents(
      String search,
      String cohort,
      StudentStatus status,
      String facultyId,
      Set<String> allowedStudentIds,
      Pageable pageable) {
    if (allowedStudentIds != null && allowedStudentIds.isEmpty()) {
      return Page.empty(pageable);
    }

    List<Criteria> criteriaList = new ArrayList<>();

    if (facultyId != null && !facultyId.isBlank()) {
      criteriaList.add(Criteria.where("facultyId").is(new ObjectId(facultyId.trim())));
    }

    if (allowedStudentIds != null) {
      List<ObjectId> objectIds = new ArrayList<>();
      for (String id : allowedStudentIds) {
        if (id != null && ObjectId.isValid(id)) {
          objectIds.add(new ObjectId(id));
        }
      }
      if (objectIds.isEmpty()) {
        return Page.empty(pageable);
      }
      criteriaList.add(Criteria.where("_id").in(objectIds));
    }

    if (search != null && !search.isBlank()) {
      String escaped = Pattern.quote(search.trim());
      criteriaList.add(
          new Criteria()
              .orOperator(
                  Criteria.where("studentCode").regex(escaped, "i"),
                  Criteria.where("fullName").regex(escaped, "i")));
    }

    if (cohort != null && !cohort.isBlank()) {
      criteriaList.add(
          Criteria.where("cohort").regex("^" + Pattern.quote(cohort.trim()) + "$", "i"));
    }

    if (status != null) {
      criteriaList.add(Criteria.where("status").is(status));
    }

    Query query = new Query();
    if (!criteriaList.isEmpty()) {
      query.addCriteria(new Criteria().andOperator(criteriaList.toArray(new Criteria[0])));
    }

    long total = mongoTemplate.count(Query.of(query).limit(-1).skip(-1), Student.class);
    query.with(pageable).with(Sort.by(Sort.Direction.ASC, "studentCode").and(Sort.by("_id")));
    List<Student> content = mongoTemplate.find(query, Student.class);

    return PageableExecutionUtils.getPage(content, pageable, () -> total);
  }
}
