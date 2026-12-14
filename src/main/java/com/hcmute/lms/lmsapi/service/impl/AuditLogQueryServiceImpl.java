package com.hcmute.lms.lmsapi.service.impl;

import com.hcmute.lms.lmsapi.document.AuditLog;
import com.hcmute.lms.lmsapi.document.User;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.common.AuditLogResponse;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.exception.PageableValidationException;
import com.hcmute.lms.lmsapi.mapper.AuditLogMapper;
import com.hcmute.lms.lmsapi.repository.AuditLogRepository;
import com.hcmute.lms.lmsapi.repository.UserRepository;
import com.hcmute.lms.lmsapi.service.AuditLogQueryService;
import com.hcmute.lms.lmsapi.util.ObjectIdUtils;
import com.hcmute.lms.lmsapi.util.PageableValidationUtils;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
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
}
