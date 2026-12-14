package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.Enrollment;
import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.common.CsvImportResultResponse;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.section.StudentBatchStatusUpdateRequest;
import com.hcmute.lms.lmsapi.dto.section.StudentBatchStatusUpdateResponse;
import com.hcmute.lms.lmsapi.dto.section.StudentResponse;
import com.hcmute.lms.lmsapi.dto.section.StudentStatusUpdateRequest;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.EnrollmentStatus;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.enums.StudentStatus;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.EnrollmentRepository;
import com.hcmute.lms.lmsapi.repository.FacultyRepository;
import com.hcmute.lms.lmsapi.repository.StudentRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.service.StudentService;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import com.hcmute.lms.lmsapi.util.PageableValidationUtils;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
public class StudentServiceImpl implements StudentService {

  private final StudentRepository studentRepository;
  private final CourseSectionRepository courseSectionRepository;
  private final EnrollmentRepository enrollmentRepository;
  private final StudentImportHelper studentImportHelper;

  @Autowired(required = false)
  private AuditService auditService;

  @Autowired
  public StudentServiceImpl(
      StudentRepository studentRepository,
      CourseSectionRepository courseSectionRepository,
      EnrollmentRepository enrollmentRepository,
      StudentImportHelper studentImportHelper) {
    this.studentRepository = studentRepository;
    this.courseSectionRepository = courseSectionRepository;
    this.enrollmentRepository = enrollmentRepository;
    this.studentImportHelper = studentImportHelper;
  }

  public StudentServiceImpl(
      StudentRepository studentRepository,
      FacultyRepository facultyRepository,
      CourseSectionRepository courseSectionRepository,
      EnrollmentRepository enrollmentRepository) {
    this(
        studentRepository,
        courseSectionRepository,
        enrollmentRepository,
        new StudentImportHelper(studentRepository, facultyRepository, null));
  }

  StudentServiceImpl(
      StudentRepository studentRepository,
      FacultyRepository facultyRepository,
      CourseSectionRepository courseSectionRepository,
      EnrollmentRepository enrollmentRepository,
      StudentImportHelper studentImportHelper) {
    this.studentRepository = studentRepository;
    this.courseSectionRepository = courseSectionRepository;
    this.enrollmentRepository = enrollmentRepository;
    this.studentImportHelper = studentImportHelper;
  }

  public StudentServiceImpl(StudentRepository studentRepository) {
    this(studentRepository, (FacultyRepository) null, null, null);
  }

  @Override
  public PageResponse<StudentResponse> getStudents(
      int page,
      int size,
      String search,
      String cohort,
      StudentStatus status,
      String facultyId,
      UserPrincipal principal) {
    PageableValidationUtils.validate(page, size);
    Pageable pageable = PageRequest.of(page, size);

    String cleanFacultyId = facultyId != null && !facultyId.isBlank() ? facultyId.trim() : null;
    if (cleanFacultyId != null) {
      ObjectIdUtils.requireValid(cleanFacultyId, "facultyId");
    }

    String effectiveFacultyId = cleanFacultyId;
    Set<String> allowedStudentIds = null;

    if (principal != null && !principal.isAdmin()) {
      if (principal.isFacultyManager()) {
        if (principal.getFacultyId() == null || principal.getFacultyId().isBlank()) {
          return PageResponse.of(List.of(), page, size, 0L);
        }
        if (cleanFacultyId != null && !Objects.equals(cleanFacultyId, principal.getFacultyId())) {
          throw new AccessDeniedException("Không có quyền xem danh sách sinh viên của Khoa khác");
        }
        effectiveFacultyId = principal.getFacultyId();
      } else if (Role.hasRole(principal.getRoles(), Role.LECTURER)) {
        allowedStudentIds = resolveLecturerStudentIds(principal.getId());
        if (allowedStudentIds.isEmpty()) {
          return PageResponse.of(List.of(), page, size, 0L);
        }
      } else {
        throw new AccessDeniedException("Không có quyền xem danh sách sinh viên");
      }
    }

    Page<Student> studentPage =
        studentRepository.searchStudents(
            search, cohort, status, effectiveFacultyId, allowedStudentIds, pageable);
    List<StudentResponse> content =
        studentPage.getContent().stream().map(this::toResponse).toList();
    return PageResponse.of(
        content, studentPage.getNumber(), studentPage.getSize(), studentPage.getTotalElements());
  }

  private Set<String> resolveLecturerStudentIds(String lecturerId) {
    if (lecturerId == null
        || lecturerId.isBlank()
        || courseSectionRepository == null
        || enrollmentRepository == null) {
      return Set.of();
    }
    List<String> sectionIds =
        courseSectionRepository.findByLecturerIdsContaining(lecturerId).stream()
            .map(CourseSection::getId)
            .filter(Objects::nonNull)
            .toList();
    if (sectionIds.isEmpty()) {
      return Set.of();
    }
    return enrollmentRepository
        .findBySectionIdInAndStatus(sectionIds, EnrollmentStatus.ENROLLED)
        .stream()
        .map(Enrollment::getStudentId)
        .filter(Objects::nonNull)
        .collect(Collectors.toSet());
  }

  @Override
  public StudentResponse updateStudentStatus(
      String id, StudentStatusUpdateRequest request, UserPrincipal principal) {
    ObjectIdUtils.requireValid(id, "studentId");
    Student student =
        studentRepository
            .findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sinh viên: " + id));
    verifyFacultyScopeForWrite(principal, student);

    StudentStatus previous = student.getStatus();
    StudentStatus target = request.getStatus();
    if (previous == target) {
      return toResponse(student);
    }

    student.setStatus(target);
    student.setUpdatedAt(Instant.now());
    Student saved = studentRepository.save(student);
    log.info(
        "Cập nhật trạng thái sinh viên id=[{}] code=[{}] từ [{}] sang [{}]",
        saved.getId(),
        saved.getStudentCode(),
        previous,
        target);
    AuditLogHelper.record(
        auditService,
        AuditAction.STATUS_CHANGE,
        "students",
        saved.getId(),
        previous != null ? Map.of("status", previous) : null,
        buildStudentAuditAfter(saved),
        null);
    return toResponse(saved);
  }

  @Override
  public StudentBatchStatusUpdateResponse updateStudentsStatusBatch(
      StudentBatchStatusUpdateRequest request, UserPrincipal principal) {
    Set<String> uniqueIds = new LinkedHashSet<>(request.getStudentIds());
    uniqueIds.forEach(id -> ObjectIdUtils.requireValid(id, "studentId"));

    List<Student> found = new ArrayList<>(studentRepository.findAllById(uniqueIds));
    if (found.size() < uniqueIds.size()) {
      Set<String> foundIds = found.stream().map(Student::getId).collect(Collectors.toSet());
      List<String> missingIds = uniqueIds.stream().filter(id -> !foundIds.contains(id)).toList();
      throw new ResourceNotFoundException(
          "Không tìm thấy sinh viên với ID: " + String.join(", ", missingIds));
    }

    for (Student student : found) {
      verifyFacultyScopeForWrite(principal, student);
    }

    StudentStatus targetStatus = request.getStatus();
    Instant now = Instant.now();
    List<Student> changed = new ArrayList<>();
    for (Student student : found) {
      if (student.getStatus() != targetStatus) {
        student.setStatus(targetStatus);
        student.setUpdatedAt(now);
        changed.add(student);
      }
    }

    if (!changed.isEmpty()) {
      List<Student> saved = new ArrayList<>(studentRepository.saveAll(changed));
      Map<String, Student> savedById = new HashMap<>();
      saved.forEach(s -> savedById.put(s.getId(), s));
      found.replaceAll(s -> savedById.getOrDefault(s.getId(), s));

      List<String> changedIds = saved.stream().map(Student::getId).toList();
      Map<String, Object> auditAfter = new HashMap<>();
      auditAfter.put("studentIds", changedIds);
      auditAfter.put("status", targetStatus);
      auditAfter.put("updatedCount", changed.size());
      if (principal != null && !principal.isAdmin() && principal.getFacultyId() != null) {
        auditAfter.put("facultyId", principal.getFacultyId());
      }
      AuditLogHelper.record(
          auditService,
          AuditAction.STATUS_CHANGE,
          "students",
          "batch",
          null,
          auditAfter,
          "Cập nhật trạng thái hàng loạt sinh viên");
    }

    List<StudentResponse> responses =
        found.stream()
            .map(this::toResponse)
            .sorted(
                Comparator.comparing(
                    StudentResponse::getStudentCode,
                    Comparator.nullsLast(Comparator.naturalOrder())))
            .toList();
    return StudentBatchStatusUpdateResponse.builder()
        .requestedCount(uniqueIds.size())
        .updatedCount(changed.size())
        .status(targetStatus)
        .students(responses)
        .build();
  }

  @Override
  public AssessmentScoreTemplate generateTemplateCsv() {
    return studentImportHelper.generateTemplateCsv();
  }

  @Override
  public CsvImportResultResponse importStudents(MultipartFile file, UserPrincipal principal) {
    return studentImportHelper.importStudents(file, principal);
  }

  @Override
  public AssessmentScoreTemplate generateStatusTemplateCsv() {
    return studentImportHelper.generateStatusTemplateCsv();
  }

  @Override
  public CsvImportResultResponse importStudentStatuses(
      MultipartFile file, UserPrincipal principal) {
    return studentImportHelper.importStudentStatuses(file, principal);
  }

  private void verifyFacultyScopeForWrite(UserPrincipal principal, Student student) {
    if (principal == null || principal.isAdmin()) {
      return;
    }
    if (!principal.isFacultyManager()) {
      throw new AccessDeniedException("Không có quyền cập nhật trạng thái sinh viên");
    }
    if (principal.getFacultyId() == null
        || principal.getFacultyId().isBlank()
        || !Objects.equals(student.getFacultyId(), principal.getFacultyId())) {
      throw new AccessDeniedException("Không có quyền cập nhật sinh viên thuộc Khoa khác");
    }
  }

  private Map<String, Object> buildStudentAuditAfter(Student student) {
    Map<String, Object> map = new HashMap<>();
    map.put("status", student.getStatus());
    if (student.getFacultyId() != null) {
      map.put("facultyId", student.getFacultyId());
    }
    return map;
  }

  private StudentResponse toResponse(Student student) {
    return StudentResponse.builder()
        .id(student.getId())
        .facultyId(student.getFacultyId())
        .studentCode(student.getStudentCode())
        .fullName(student.getFullName())
        .cohort(student.getCohort())
        .programVersionId(student.getProgramVersionId())
        .status(student.getStatus())
        .createdAt(student.getCreatedAt())
        .updatedAt(student.getUpdatedAt())
        .build();
  }
}
