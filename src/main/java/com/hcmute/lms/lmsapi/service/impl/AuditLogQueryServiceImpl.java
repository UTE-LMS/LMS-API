package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AuditLog;
import com.hcmute.lms.lmsapi.document.User;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.common.AuditLogResponse;
import com.hcmute.lms.lmsapi.dto.common.AuditScoreDiffResponse;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.exception.PageableValidationException;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.mapper.AuditLogMapper;
import com.hcmute.lms.lmsapi.repository.AuditLogRepository;
import com.hcmute.lms.lmsapi.repository.UserRepository;
import com.hcmute.lms.lmsapi.service.AuditLogQueryService;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import com.hcmute.lms.lmsapi.util.PageableValidationUtils;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

/** Hiện thực {@link AuditLogQueryService}: kiểm tra tham số, truy vấn repository, ánh xạ DTO. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditLogQueryServiceImpl implements AuditLogQueryService {

  private final AuditLogRepository auditLogRepository;
  private final UserRepository userRepository;
  private final AuditLogMapper auditLogMapper;

  @Override
  public PageResponse<AuditLogResponse> searchAuditLogs(
      String userId,
      String facultyId,
      String entityCollection,
      String entityId,
      AuditAction action,
      Instant from,
      Instant to,
      int page,
      int size,
      UserPrincipal principal) {
    Pageable pageable = PageableValidationUtils.createPageable(page, size);

    if (from != null && to != null && from.isAfter(to)) {
      throw new PageableValidationException(
          "from", "Thời điểm bắt đầu (from) không được sau thời điểm kết thúc (to)", from);
    }

    String cleanFacultyId = facultyId != null && !facultyId.isBlank() ? facultyId.trim() : null;
    if (cleanFacultyId != null) {
      ObjectIdUtils.requireValid(cleanFacultyId, "facultyId");
    }

    String effectiveFacultyId = cleanFacultyId;
    if (principal != null && !principal.isAdmin()) {
      if (!principal.isFacultyManager()) {
        throw new AccessDeniedException("Không có quyền tra cứu nhật ký kiểm toán");
      }
      if (principal.getFacultyId() == null || principal.getFacultyId().isBlank()) {
        return PageResponse.of(List.of(), page, size, 0L);
      }
      if (cleanFacultyId != null && !Objects.equals(cleanFacultyId, principal.getFacultyId())) {
        throw new AccessDeniedException("Không có quyền tra cứu nhật ký kiểm toán của Khoa khác");
      }
      effectiveFacultyId = principal.getFacultyId();
    }

    log.debug(
        "Searching audit logs: userId={} facultyId={} entity={}:{} action={} from={} to={} page={} size={}",
        userId,
        effectiveFacultyId,
        entityCollection,
        entityId,
        action,
        from,
        to,
        page,
        size);

    Page<AuditLog> result =
        auditLogRepository.searchLogs(
            userId, effectiveFacultyId, entityCollection, entityId, action, from, to, pageable);
    List<AuditLog> logs = result.getContent();
    Set<String> actorIds =
        logs.stream()
            .map(AuditLog::getUserId)
            .filter(id -> id != null && !id.isBlank())
            .collect(Collectors.toCollection(LinkedHashSet::new));
    Map<String, User> usersById =
        actorIds.isEmpty() || userRepository == null
            ? Collections.emptyMap()
            : userRepository.findAllById(actorIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity(), (a, b) -> a));
    List<AuditLogResponse> content =
        logs.stream()
            .map(
                logItem ->
                    auditLogMapper.toResponse(
                        logItem,
                        logItem.getUserId() != null ? usersById.get(logItem.getUserId()) : null))
            .toList();

    return PageResponse.of(
        content, result.getNumber(), result.getSize(), result.getTotalElements());
  }

  @Override
  public PageResponse<AuditScoreDiffResponse> getScoreDiffs(
      String auditLogId,
      String search,
      String cloCode,
      String itemCode,
      int page,
      int size,
      UserPrincipal principal) {
    ObjectIdUtils.requireValid(auditLogId, "auditLogId");
    PageableValidationUtils.validate(page, size);

    AuditLog auditLog =
        auditLogRepository
            .findById(auditLogId.trim())
            .orElseThrow(
                () -> new ResourceNotFoundException("Nhật ký kiểm toán", "id", auditLogId));

    verifyAuditLogFacultyAccess(auditLog, principal);

    if (auditLog.getAction() != AuditAction.SCORE_UPDATE) {
      return PageResponse.of(List.of(), page, size, 0L);
    }

    List<Map<?, ?>> beforeChanges = extractChangesList(auditLog.getBefore());
    List<Map<?, ?>> afterChanges = extractChangesList(auditLog.getAfter());
    List<AuditScoreDiffResponse> pairedDiffs = pairScoreDiffs(beforeChanges, afterChanges);

    String cleanSearch = normalizeKeyword(search);
    String cleanClo = normalizeKeyword(cloCode);
    String cleanItem = normalizeKeyword(itemCode);

    List<AuditScoreDiffResponse> filtered =
        pairedDiffs.stream()
            .filter(d -> cleanClo == null || equalsIgnoreCase(d.getCloCode(), cleanClo))
            .filter(d -> cleanItem == null || equalsIgnoreCase(d.getItemCode(), cleanItem))
            .filter(
                d ->
                    cleanSearch == null
                        || containsIgnoreCase(d.getStudentCode(), cleanSearch)
                        || containsIgnoreCase(d.getStudentName(), cleanSearch)
                        || containsIgnoreCase(d.getCloCode(), cleanSearch)
                        || containsIgnoreCase(d.getItemCode(), cleanSearch))
            .toList();

    return PageResponse.slice(filtered, page, size, Function.identity());
  }

  private void verifyAuditLogFacultyAccess(AuditLog auditLog, UserPrincipal principal) {
    if (principal == null || principal.isAdmin()) {
      return;
    }
    if (!principal.isFacultyManager()) {
      throw new AccessDeniedException("Không có quyền tra cứu nhật ký kiểm toán");
    }
    String actorFacultyId = principal.getFacultyId();
    if (actorFacultyId == null
        || actorFacultyId.isBlank()
        || !Objects.equals(auditLog.getFacultyId(), actorFacultyId)) {
      throw new AccessDeniedException("Không có quyền tra cứu nhật ký kiểm toán của Khoa khác");
    }
  }

  private List<Map<?, ?>> extractChangesList(Object snapshot) {
    if (!(snapshot instanceof Map<?, ?> map)) {
      return List.of();
    }
    Object changesObj = map.get("changes");
    if (!(changesObj instanceof List<?> list)) {
      return List.of();
    }
    List<Map<?, ?>> result = new ArrayList<>(list.size());
    for (Object item : list) {
      if (item instanceof Map<?, ?> entry) {
        result.add(entry);
      }
    }
    return result;
  }

  private List<AuditScoreDiffResponse> pairScoreDiffs(
      List<Map<?, ?>> beforeChanges, List<Map<?, ?>> afterChanges) {
    if (beforeChanges.isEmpty() && afterChanges.isEmpty()) {
      return List.of();
    }
    Map<String, Map<?, ?>> beforeByKey = new LinkedHashMap<>();
    for (int i = 0; i < beforeChanges.size(); i++) {
      Map<?, ?> entry = beforeChanges.get(i);
      beforeByKey.putIfAbsent(diffPairingKey(entry, i), entry);
    }

    Map<String, Map<?, ?>> afterByKey = new LinkedHashMap<>();
    for (int i = 0; i < afterChanges.size(); i++) {
      Map<?, ?> entry = afterChanges.get(i);
      afterByKey.putIfAbsent(diffPairingKey(entry, i), entry);
    }

    Set<String> allKeys = new LinkedHashSet<>(afterByKey.keySet());
    allKeys.addAll(beforeByKey.keySet());

    List<AuditScoreDiffResponse> diffs = new ArrayList<>(allKeys.size());
    for (String key : allKeys) {
      Map<?, ?> before = beforeByKey.get(key);
      Map<?, ?> after = afterByKey.get(key);
      Map<?, ?> primary = after != null ? after : before;
      diffs.add(
          AuditScoreDiffResponse.builder()
              .scoreId(str(primary, "scoreId"))
              .studentId(str(primary, "studentId"))
              .studentCode(str(primary, "studentCode"))
              .studentName(str(primary, "studentName"))
              .itemId(str(primary, "itemId"))
              .itemCode(str(primary, "itemCode"))
              .cloId(str(primary, "cloId"))
              .cloCode(str(primary, "cloCode"))
              .maxScore(dbl(primary, "maxScore"))
              .beforeRawScore(before != null ? dbl(before, "rawScore") : null)
              .afterRawScore(after != null ? dbl(after, "rawScore") : null)
              .beforeUpdatedBy(before != null ? str(before, "updatedBy") : null)
              .beforeUpdatedByName(before != null ? str(before, "updatedByName") : null)
              .afterUpdatedBy(after != null ? str(after, "updatedBy") : null)
              .afterUpdatedByName(after != null ? str(after, "updatedByName") : null)
              .build());
    }
    return diffs;
  }

  private static String diffPairingKey(Map<?, ?> entry, int index) {
    String scoreId = str(entry, "scoreId");
    if (scoreId != null && !scoreId.isBlank()) {
      return "score:" + scoreId;
    }
    String studentId = str(entry, "studentId");
    String itemId = str(entry, "itemId");
    String cloId = str(entry, "cloId");
    if (studentId != null || itemId != null || cloId != null) {
      return "cell:" + studentId + ":" + itemId + ":" + cloId;
    }
    return "idx:" + index;
  }

  private static String str(Map<?, ?> map, String key) {
    if (map == null) {
      return null;
    }
    Object val = map.get(key);
    return val != null ? val.toString() : null;
  }

  private static Double dbl(Map<?, ?> map, String key) {
    if (map == null) {
      return null;
    }
    Object val = map.get(key);
    if (val instanceof Number num) {
      return num.doubleValue();
    }
    return null;
  }

  private static String normalizeKeyword(String value) {
    return value != null && !value.isBlank() ? value.trim().toLowerCase(Locale.ROOT) : null;
  }

  private static boolean equalsIgnoreCase(String value, String lowerTarget) {
    return value != null && value.trim().toLowerCase(Locale.ROOT).equals(lowerTarget);
  }

  private static boolean containsIgnoreCase(String value, String lowerKeyword) {
    return value != null && value.toLowerCase(Locale.ROOT).contains(lowerKeyword);
  }
}
