package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Faculty;
import com.hcmute.lms.lmsapi.document.Program;
import com.hcmute.lms.lmsapi.dto.auth.FacultyRequest;
import com.hcmute.lms.lmsapi.dto.auth.FacultyResponse;
import com.hcmute.lms.lmsapi.dto.auth.FacultyStatusUpdateRequest;
import com.hcmute.lms.lmsapi.dto.auth.FacultyUpdateRequest;
import com.hcmute.lms.lmsapi.dto.common.CsvImportResultResponse;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.ProgramVersionStatus;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ErrorCode;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.repository.FacultyRepository;
import com.hcmute.lms.lmsapi.repository.ProgramRepository;
import com.hcmute.lms.lmsapi.repository.ProgramVersionRepository;
import com.hcmute.lms.lmsapi.repository.UserRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.service.FacultyService;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import com.hcmute.lms.lmsapi.util.PageableValidationUtils;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
public class FacultyServiceImpl implements FacultyService {

  private final FacultyRepository facultyRepository;
  private final UserRepository userRepository;
  private final ProgramRepository programRepository;
  private final ProgramVersionRepository programVersionRepository;

  @Autowired(required = false)
  private AuditService auditService;

  @Override
  public FacultyResponse createFaculty(FacultyRequest request) {
    String code = request.getCode().trim().toUpperCase();
    String name = request.getName().trim();

    if (facultyRepository.existsByCode(code)) {
      throw conflict("Mã khoa đã tồn tại: " + code);
    }
    if (facultyRepository.existsByName(name)) {
      throw conflict("Tên khoa đã tồn tại: " + name);
    }

    Instant now = Instant.now();
    Faculty faculty =
        Faculty.builder()
            .code(code)
            .name(name)
            .description(request.getDescription() != null ? request.getDescription().trim() : null)
            .isActive(true)
            .createdAt(now)
            .updatedAt(now)
            .build();

    try {
      faculty = facultyRepository.save(faculty);
    } catch (DuplicateKeyException ex) {
      throw conflict("Mã hoặc tên khoa đã tồn tại: " + code);
    }
    AuditLogHelper.record(
        auditService, AuditAction.CREATE, "faculties", faculty.getId(), null, faculty, null);
    return toResponse(faculty);
  }

  @Override
  public PageResponse<FacultyResponse> getFaculties(
      int page, int size, String search, Boolean isActive) {
    PageableValidationUtils.validate(page, size);
    Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "code"));
    String keyword = search != null ? search.trim() : "";

    Page<Faculty> facultyPage;
    if (isActive != null && !keyword.isEmpty()) {
      facultyPage =
          facultyRepository
              .findByIsActiveAndCodeContainingIgnoreCaseOrIsActiveAndNameContainingIgnoreCase(
                  isActive, keyword, isActive, keyword, pageable);
    } else if (isActive != null) {
      facultyPage = facultyRepository.findByIsActive(isActive, pageable);
    } else if (!keyword.isEmpty()) {
      facultyPage =
          facultyRepository.findByCodeContainingIgnoreCaseOrNameContainingIgnoreCase(
              keyword, keyword, pageable);
    } else {
      facultyPage = facultyRepository.findAll(pageable);
    }

    List<FacultyResponse> content =
        facultyPage.getContent().stream().map(this::toResponse).toList();
    return PageResponse.of(
        content, facultyPage.getNumber(), facultyPage.getSize(), facultyPage.getTotalElements());
  }

  @Override
  public FacultyResponse getFacultyById(String id) {
    return toResponse(requireFaculty(id));
  }

  @Override
  public FacultyResponse updateFaculty(String id, FacultyUpdateRequest request) {
    Faculty faculty = requireFaculty(id);
    String name = request.getName().trim();
    if (!name.equals(faculty.getName())) {
      if (hasPublishedProgramsInFaculty(id)) {
        throw new BusinessRuleViolationException(
            "FACULTY_LOCKED_BY_PROGRAM_VERSION",
            "Không thể đổi tên Khoa đã có phiên bản CTĐT ban hành (ACTIVE/ARCHIVED).");
      }
      if (facultyRepository.existsByNameAndIdNot(name, id)) {
        throw conflict("Tên khoa đã tồn tại: " + name);
      }
    }

    if (Boolean.FALSE.equals(request.getIsActive()) && faculty.isActive()) {
      ensureNoActiveProgramsInFaculty(id);
    }

    faculty.setName(name);
    faculty.setDescription(
        request.getDescription() != null ? request.getDescription().trim() : null);
    if (request.getIsActive() != null) {
      faculty.setActive(request.getIsActive());
    }
    faculty.setUpdatedAt(Instant.now());

    try {
      faculty = facultyRepository.save(faculty);
    } catch (DuplicateKeyException ex) {
      throw conflict("Tên khoa đã tồn tại: " + name);
    }
    AuditLogHelper.record(
        auditService, AuditAction.UPDATE, "faculties", faculty.getId(), null, faculty, null);
    return toResponse(faculty);
  }

  @Override
  public FacultyResponse updateFacultyStatus(String id, FacultyStatusUpdateRequest request) {
    Faculty faculty = requireFaculty(id);
    boolean targetActive = Boolean.TRUE.equals(request.getIsActive());
    if (!targetActive && faculty.isActive()) {
      ensureNoActiveProgramsInFaculty(id);
    }

    faculty.setActive(targetActive);
    faculty.setUpdatedAt(Instant.now());
    faculty = facultyRepository.save(faculty);
    log.info("Cập nhật trạng thái Khoa [{}] isActive=[{}]", id, targetActive);
    return toResponse(faculty);
  }

  private Faculty requireFaculty(String id) {
    ObjectIdUtils.requireValid(id, "facultyId");
    return facultyRepository
        .findById(id)
        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy Khoa: " + id));
  }

  private void ensureNoActiveProgramsInFaculty(String facultyId) {
    List<String> programIds =
        programRepository.findByFacultyId(facultyId).stream().map(Program::getId).toList();
    if (!programIds.isEmpty()
        && programVersionRepository.existsByProgramIdInAndStatus(
            programIds, ProgramVersionStatus.ACTIVE)) {
      throw new BusinessRuleViolationException(
          "FACULTY_HAS_ACTIVE_PROGRAMS",
          "Không thể khóa Khoa khi vẫn còn phiên bản CTĐT đang ở trạng thái ACTIVE.");
    }
  }

  private boolean hasPublishedProgramsInFaculty(String facultyId) {
    List<String> programIds =
        programRepository.findByFacultyId(facultyId).stream().map(Program::getId).toList();
    return !programIds.isEmpty()
        && programVersionRepository.existsByProgramIdInAndStatusIn(
            programIds, List.of(ProgramVersionStatus.ACTIVE, ProgramVersionStatus.ARCHIVED));
  }

  private FacultyResponse toResponse(Faculty faculty) {
    long pmCount =
        userRepository.countByFacultyIdAndRolesIn(faculty.getId(), Role.facultyManagerRoles());
    return FacultyResponse.builder()
        .id(faculty.getId())
        .code(faculty.getCode())
        .name(faculty.getName())
        .description(faculty.getDescription())
        .isActive(faculty.isActive())
        .programManagerCount(pmCount)
        .createdAt(faculty.getCreatedAt())
        .updatedAt(faculty.getUpdatedAt())
        .build();
  }

  @Override
  public AssessmentScoreTemplate generateTemplateCsv() {
    String csv =
        "\uFEFF"
            + "code,name,description\r\n"
            + "FIT,Khoa Công nghệ Thông tin,Đào tạo ngành CNTT và Kỹ thuật phần mềm\r\n"
            + "FE,Khoa Kinh tế,Đào tạo ngành Công nghệ Tài chính và Quản trị\r\n";
    return new AssessmentScoreTemplate(
        "faculties-template.csv", csv.getBytes(StandardCharsets.UTF_8));
  }

  @Override
  public CsvImportResultResponse importFaculties(MultipartFile file) {
    CsvTextParser.ParsedCsv parsed = CsvTextParser.read(file);
    CsvTextParser.requireColumns(parsed.headerIndex(), "code", "name");

    int totalRows = parsed.rows().size();
    int successCount = 0;
    List<CsvImportResultResponse.RowError> errors = new ArrayList<>();
    Set<String> seenCodes = new HashSet<>();
    Set<String> seenNames = new HashSet<>();

    for (int i = 0; i < totalRows; i++) {
      int rowNum = i + 2;
      List<String> row = parsed.rows().get(i);
      String rawCode = CsvTextParser.cell(parsed.headerIndex(), row, "code");
      String name = CsvTextParser.cell(parsed.headerIndex(), row, "name");
      String description = CsvTextParser.cell(parsed.headerIndex(), row, "description");

      if (rawCode.isEmpty()) {
        errors.add(new CsvImportResultResponse.RowError(rowNum, "", "Mã khoa không được để trống"));
        continue;
      }
      String code = rawCode.toUpperCase(Locale.ROOT);
      if (name.isEmpty()) {
        errors.add(
            new CsvImportResultResponse.RowError(rowNum, code, "Tên khoa không được để trống"));
        continue;
      }

      if (!seenCodes.add(code) || facultyRepository.existsByCode(code)) {
        errors.add(
            new CsvImportResultResponse.RowError(rowNum, code, "Mã khoa đã tồn tại: " + code));
        continue;
      }
      if (!seenNames.add(name.toLowerCase(Locale.ROOT)) || facultyRepository.existsByName(name)) {
        errors.add(
            new CsvImportResultResponse.RowError(rowNum, code, "Tên khoa đã tồn tại: " + name));
        continue;
      }

      Instant now = Instant.now();
      Faculty faculty =
          Faculty.builder()
              .code(code)
              .name(name)
              .description(description.isEmpty() ? null : description)
              .isActive(true)
              .createdAt(now)
              .updatedAt(now)
              .build();
      try {
        facultyRepository.save(faculty);
        successCount++;
      } catch (DuplicateKeyException ex) {
        errors.add(
            new CsvImportResultResponse.RowError(
                rowNum, code, "Mã hoặc tên khoa bị trùng: " + code));
      }
    }

    CsvImportResultResponse result =
        CsvImportResultResponse.builder()
            .totalRows(totalRows)
            .successCount(successCount)
            .failureCount(errors.size())
            .errors(errors)
            .build();
    AuditLogHelper.record(
        auditService, AuditAction.IMPORT, "faculties", "batch", null, result, "Import CSV khoa");
    return result;
  }

  private AppException conflict(String message) {
    return new AppException(ErrorCode.CONFLICT, HttpStatus.CONFLICT, message);
  }
}
