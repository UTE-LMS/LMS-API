package com.hcmute.lms.lmsapi.repository;

import com.hcmute.lms.lmsapi.document.Program;
import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ProgramRepository extends MongoRepository<Program, String> {

  Optional<Program> findByCode(String code);

  boolean existsByCode(String code);

  boolean existsByCodeAndIdNot(String code, String id);

  List<Program> findByFacultyId(String facultyId);
}
