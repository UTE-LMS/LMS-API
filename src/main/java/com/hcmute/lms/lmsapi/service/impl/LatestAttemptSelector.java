package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.StudentResult;
import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.enums.ResultStatus;
import com.hcmute.lms.lmsapi.util.TermOrderingUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Bộ chọn lần học gần nhất theo từng cặp {@code (sinh viên, môn)} phục vụ phép tính Cấp độ 3
 * ({@code PI}) theo ADR 0021.
 */
final class LatestAttemptSelector {

  private LatestAttemptSelector() {}

  static boolean isLaterAttempt(
      String candidateTermId,
      String candidateSectionId,
      String currentTermId,
      String currentSectionId,
      Map<String, Term> termMap) {
    if (isLaterByTerm(candidateTermId, currentTermId, termMap)) {
      return true;
    }
    if (currentTermId != null && !currentTermId.equals(candidateTermId)) {
      return false;
    }
    if (candidateSectionId == null) {
      return false;
    }
    if (currentSectionId == null) {
      return true;
    }
    return candidateSectionId.compareTo(currentSectionId) > 0;
  }

  static boolean isLaterByTerm(
      String candidateTermId, String currentTermId, Map<String, Term> termMap) {
    if (candidateTermId == null) {
      return false;
    }
    if (currentTermId == null) {
      return true;
    }
    Term cand = termMap.get(candidateTermId);
    Term curr = termMap.get(currentTermId);
    if (cand != null && curr != null) {
      return TermOrderingUtils.compare(cand, curr) > 0;
    }
    return candidateTermId.compareTo(currentTermId) > 0;
  }

  /**
   * Gom các kết quả CLO của một cặp (sinh viên, môn) theo từng lần học (sectionId). Mỗi lần học giữ
   * termId/syllabusId mới nhất quan sát được và danh sách kết quả của chính lần học đó.
   */
  static final class AttemptGroup {

    private final String studentId;
    private final Map<String, List<StudentResult>> resultsByAttempt = new HashMap<>();
    private final Map<String, StudentResult> representativeByAttempt = new HashMap<>();

    AttemptGroup(String studentId) {
      this.studentId = studentId;
    }

    String studentId() {
      return studentId;
    }

    void add(StudentResult sr, String attemptKey) {
      resultsByAttempt.computeIfAbsent(attemptKey, k -> new ArrayList<>()).add(sr);
      StudentResult current = representativeByAttempt.get(attemptKey);
      if (current == null || isAttemptRepresentativeLater(sr.getTermId(), current.getTermId())) {
        representativeByAttempt.put(attemptKey, sr);
      }
    }

    List<StudentResult> resultsOfAttempt(String attemptKey) {
      return resultsByAttempt.getOrDefault(attemptKey, List.of());
    }

    String syllabusOfAttempt(String attemptKey) {
      StudentResult rep = representativeByAttempt.get(attemptKey);
      return rep != null ? rep.getSyllabusId() : null;
    }

    /**
     * Khóa lần học mới nhất theo thời gian, bất kể trạng thái kết quả; null nếu không có lần học
     * nào.
     */
    String latestKeyByTime(Map<String, Term> termMap) {
      String bestKey = null;
      StudentResult best = null;
      for (Map.Entry<String, StudentResult> e : representativeByAttempt.entrySet()) {
        StudentResult cand = e.getValue();
        if (best == null
            || isLaterByTerm(cand.getTermId(), best.getTermId(), termMap)
            || (isSameAttemptTime(cand, best, termMap)
                && cand.getSectionId() != null
                && best.getSectionId() != null
                && cand.getSectionId().compareTo(best.getSectionId()) > 0)) {
          best = cand;
          bestKey = e.getKey();
        }
      }
      return bestKey;
    }

    /** True nếu lần học này có ít nhất một kết quả COMPUTED. */
    boolean hasComputedInAttempt(String attemptKey) {
      return resultsByAttempt.getOrDefault(attemptKey, List.of()).stream()
          .anyMatch(r -> r.getStatus() == ResultStatus.COMPUTED);
    }

    private boolean isSameAttemptTime(StudentResult a, StudentResult b, Map<String, Term> termMap) {
      if (a.getTermId() == null || b.getTermId() == null) {
        return a.getTermId() == null && b.getTermId() == null;
      }
      Term ta = termMap.get(a.getTermId());
      Term tb = termMap.get(b.getTermId());
      if (ta != null && tb != null) {
        return TermOrderingUtils.compare(ta, tb) == 0;
      }
      return a.getTermId().equals(b.getTermId());
    }

    private boolean isAttemptRepresentativeLater(String candidateTermId, String currentTermId) {
      if (candidateTermId == null) {
        return false;
      }
      if (currentTermId == null) {
        return true;
      }
      return candidateTermId.compareTo(currentTermId) > 0;
    }
  }
}
