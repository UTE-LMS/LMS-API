package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.section.AcademicYearCreateRequest;
import com.hcmute.lms.lmsapi.dto.section.AcademicYearGroupResponse;
import com.hcmute.lms.lmsapi.dto.section.TermResponse;
import com.hcmute.lms.lmsapi.dto.section.TermStatusUpdateRequest;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.TermStatus;
import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ErrorCode;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.mapper.TermMapper;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.repository.TermRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.service.TermService;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import com.hcmute.lms.lmsapi.util.PageableValidationUtils;
import com.hcmute.lms.lmsapi.util.TermOrderingUtils;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class TermServiceImpl implements TermService {

  private static final List<Integer> DEFAULT_SEMESTERS = List.of(1, 2, 3);
  private static final Comparator<Term> SEMESTER_ASC_COMPARATOR =
      Comparator.comparing(Term::getSemester, Comparator.nullsLast(Comparator.naturalOrder()))
          .thenComparing(Term::getCode, Comparator.nullsLast(Comparator.naturalOrder()));

  private final TermRepository termRepository;
  private final SyllabusRepository syllabusRepository;
  private final CourseSectionRepository courseSectionRepository;
  private final TermMapper termMapper;

  @Autowired(required = false)
  private AuditService auditService;

  @Override
  public PageResponse<TermResponse> getTerms(
      String search, String academicYear, TermStatus status, int page, int size) {
    PageableValidationUtils.validate(page, size);
    List<Term> filtered = findFilteredTerms(search, academicYear, status);
    return PageResponse.slice(filtered, page, size, termMapper::toResponseList);
  }

  @Override
  public List<AcademicYearGroupResponse> getTermsGrouped(String search, TermStatus status) {
    List<Term> filtered = findFilteredTerms(search, null, status);
    Map<String, List<Term>> grouped = new LinkedHashMap<>();
    for (Term term : filtered) {
      if (term.getAcademicYear() == null || term.getAcademicYear().isBlank()) {
        continue;
      }
      grouped.computeIfAbsent(term.getAcademicYear(), k -> new ArrayList<>()).add(term);
    }

    List<AcademicYearGroupResponse> result = new ArrayList<>(grouped.size());
    for (Map.Entry<String, List<Term>> entry : grouped.entrySet()) {
      List<Term> sortedTerms = entry.getValue().stream().sorted(SEMESTER_ASC_COMPARATOR).toList();
      result.add(
          AcademicYearGroupResponse.builder()
              .academicYear(entry.getKey())
              .terms(termMapper.toResponseList(sortedTerms))
              .build());
    }
    return result;
  }

  @Override
  public TermResponse getTerm(String id) {
    return termMapper.toResponse(requireTerm(id));
  }

  @Override
  @Transactional
  public AcademicYearGroupResponse createAcademicYear(AcademicYearCreateRequest request) {
    String academicYear =
        request != null && request.getAcademicYear() != null
            ? request.getAcademicYear().trim()
            : null;
    int startYear = TermOrderingUtils.parseStartYear(academicYear);

    List<String> codes =
        DEFAULT_SEMESTERS.stream()
            .map(sem -> TermOrderingUtils.buildTermCode(academicYear, sem))
            .toList();

    if (termRepository.existsByAcademicYear(academicYear) || termRepository.existsByCodeIn(codes)) {
      throw conflict(
          String.format(
              "Năm học [%s] hoặc mã học kỳ tương ứng đã tồn tại trong hệ thống", academicYear));
    }

    List<Term> toCreate =
        DEFAULT_SEMESTERS.stream()
            .map(
                sem ->
                    Term.builder()
                        .code(TermOrderingUtils.buildTermCode(academicYear, sem))
                        .academicYear(academicYear)
                        .semester(sem)
                        .sortOrder(TermOrderingUtils.computeSortOrder(startYear, sem))
                        .status(TermStatus.OPEN)
                        .build())
            .toList();

    try {
      List<Term> saved = termRepository.saveAll(toCreate);
      for (Term term : saved) {
        AuditLogHelper.record(
            auditService, AuditAction.CREATE, "terms", term.getId(), null, term, null);
      }
      List<Term> sorted = saved.stream().sorted(SEMESTER_ASC_COMPARATOR).toList();
      log.info("Tạo thành công năm học [{}] với {} học kỳ", academicYear, sorted.size());
      return AcademicYearGroupResponse.builder()
          .academicYear(academicYear)
          .terms(termMapper.toResponseList(sorted))
          .build();
    } catch (DuplicateKeyException ex) {
      throw conflict(
          String.format(
              "Năm học [%s] hoặc mã học kỳ tương ứng đã tồn tại trong hệ thống", academicYear));
    }
  }

  @Override
  public TermResponse updateStatus(
      String id, TermStatusUpdateRequest request, String actorUsername) {
    Term term = requireTerm(id);
    TermStatus currentStatus = term.getStatus();
    TermStatus newStatus = request.getStatus();

    if (currentStatus == newStatus) {
      return termMapper.toResponse(term);
    }

    // US-18/AC-3: Mở lại học kỳ SCORE_LOCKED -> OPEN cần có lý do
    if (currentStatus == TermStatus.SCORE_LOCKED && newStatus == TermStatus.OPEN) {
      if (request.getReason() == null || request.getReason().trim().isEmpty()) {
        throw new BusinessRuleViolationException(
            "Cần nêu rõ lý do giải trình khi mở lại học kỳ đã khóa sổ điểm");
      }
    }

    term.setStatus(newStatus);
    Term saved = termRepository.save(term);
    log.info(
        "Chuyển trạng thái học kỳ id=[{}] từ [{}] sang [{}] bởi user=[{}] lý do=[{}]",
        saved.getId(),
        currentStatus,
        newStatus,
        actorUsername,
        request.getReason());
    AuditLogHelper.record(
        auditService,
        AuditAction.STATUS_CHANGE,
        "terms",
        saved.getId(),
        Map.of("status", currentStatus),
        Map.of("status", newStatus),
        request.getReason());
    return termMapper.toResponse(saved);
  }

  @Override
  public void deleteTerm(String id) {
    Term term = requireTerm(id);
    ensureTermNotReferenced(term);

    termRepository.delete(term);
    log.info("Xóa thành công học kỳ id=[{}] mã [{}]", id, term.getCode());
    AuditLogHelper.record(auditService, AuditAction.DELETE, "terms", id, term, null, null);
  }

  @Override
  @Transactional
  public void deleteAcademicYear(String academicYear) {
    String cleanYear = academicYear != null ? academicYear.trim() : null;
    TermOrderingUtils.parseStartYear(cleanYear);

    List<Term> terms = termRepository.findByAcademicYearOrderBySemesterAsc(cleanYear);
    if (terms.isEmpty()) {
      throw new ResourceNotFoundException("Năm học không tồn tại: " + cleanYear);
    }

    // Kiểm tra toàn bộ các kỳ trước khi xóa để tránh xóa dở dang
    for (Term term : terms) {
      ensureTermNotReferenced(term);
    }

    termRepository.deleteAll(terms);
    for (Term term : terms) {
      AuditLogHelper.record(
          auditService, AuditAction.DELETE, "terms", term.getId(), term, null, null);
    }
    log.info("Xóa thành công năm học [{}] gồm {} học kỳ", cleanYear, terms.size());
  }

  private List<Term> findFilteredTerms(String search, String academicYear, TermStatus status) {
    String keyword =
        search != null && !search.isBlank() ? search.trim().toLowerCase(Locale.ROOT) : null;
    String yearFilter =
        academicYear != null && !academicYear.isBlank() ? academicYear.trim() : null;

    return termRepository.findAllByOrderBySortOrderDesc().stream()
        .filter(
            t ->
                yearFilter == null
                    || (t.getAcademicYear() != null
                        && t.getAcademicYear().equalsIgnoreCase(yearFilter)))
        .filter(t -> status == null || status == t.getStatus())
        .filter(
            t ->
                keyword == null
                    || containsIgnoreCase(t.getCode(), keyword)
                    || containsIgnoreCase(t.getAcademicYear(), keyword))
        .toList();
  }

  private void ensureTermNotReferenced(Term term) {
    String id = term.getId();
    // Chặn xóa nếu đã có đề cương áp dụng học kỳ này
    if (syllabusRepository.existsByEffectiveFromTermIdOrEffectiveToTermId(id, id)) {
      throw new BusinessRuleViolationException(
          String.format(
              "Không thể xóa học kỳ mã [%s] vì đang được áp dụng trong đề cương môn học",
              term.getCode()));
    }

    // Chặn xóa nếu đã có lớp học phần mở trong học kỳ này
    if (courseSectionRepository.existsByTermId(id)) {
      throw new BusinessRuleViolationException(
          String.format("Không thể xóa học kỳ mã [%s] vì đang có lớp học phần", term.getCode()));
    }
  }

  private boolean containsIgnoreCase(String value, String keyword) {
    return value != null && value.toLowerCase(Locale.ROOT).contains(keyword);
  }

  private Term requireTerm(String id) {
    ObjectIdUtils.requireValid(id, "termId");
    return termRepository
        .findById(id)
        .orElseThrow(() -> new ResourceNotFoundException("Học kỳ không tồn tại: " + id));
  }

  private AppException conflict(String message) {
    return new AppException(ErrorCode.CONFLICT, HttpStatus.CONFLICT, message);
  }
}
