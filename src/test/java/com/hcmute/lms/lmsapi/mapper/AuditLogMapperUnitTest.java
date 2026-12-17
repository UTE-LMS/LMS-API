package com.hcmute.lms.lmsapi.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.hcmute.lms.lmsapi.document.AuditEntity;
import com.hcmute.lms.lmsapi.document.AuditLog;
import com.hcmute.lms.lmsapi.dto.common.AuditLogResponse;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.mapper.impl.AuditLogMapperImpl;
import java.time.Instant;
import java.util.Map;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("AuditLogMapper: Data Sanitization & Mapping Unit Tests (SRP)")
public class AuditLogMapperUnitTest {

  private AuditLogMapper mapper;

  @BeforeEach
  void setUp() {
    var jsonMapper = JsonMapper.builder().build();
    mapper = new AuditLogMapperImpl(jsonMapper);
  }

  @Test
  @DisplayName("toDocument successfully builds AuditLog with sanitized before and after")
  void testToDocument() {
    AuditEntity entity = new AuditEntity("grades", "123456789012345678901234");
    Map<String, Object> before = Map.of("score", 8.5, "password", "hidden123");
    Map<String, Object> after = Map.of("score", 9.0);

    AuditLog log =
        mapper.toDocument(
            AuditAction.SCORE_UPDATE,
            entity,
            before,
            after,
            "Chấm phúc khảo",
            "123456789012345678901234",
            "192.168.1.1");

    assertThat(log).isNotNull();
    assertThat(log.getAction()).isEqualTo(AuditAction.SCORE_UPDATE);
    assertThat(log.getEntity()).isEqualTo(entity);
    assertThat(log.getReason()).isEqualTo("Chấm phúc khảo");
    assertThat(log.getUserId()).isEqualTo("123456789012345678901234");
    assertThat(log.getIp()).isEqualTo("192.168.1.1");
    assertThat(log.getAt()).isNotNull();

    assertThat(log.getBefore())
        .asInstanceOf(InstanceOfAssertFactories.map(String.class, Object.class))
        .containsEntry("score", 8.5)
        .containsEntry("password", "[PROTECTED]");

    assertThat(log.getAfter())
        .asInstanceOf(InstanceOfAssertFactories.map(String.class, Object.class))
        .containsEntry("score", 9.0);
  }

  @Test
  @DisplayName("sanitize returns null when input is null")
  void testSanitizeNull() {
    assertThat(mapper.sanitize(null)).isNull();
  }

  @Test
  @DisplayName("sanitize transforms POJO and masks sensitive properties")
  void testSanitizePojo() {
    record SampleUser(String username, String accessToken, int age) {}
    SampleUser user = new SampleUser("teacher_minh", "jwt-token-val", 35);

    Object sanitized = mapper.sanitize(user);
    assertThat(sanitized)
        .asInstanceOf(InstanceOfAssertFactories.map(String.class, Object.class))
        .containsEntry("username", "teacher_minh")
        .containsEntry("accessToken", "[PROTECTED]")
        .containsEntry("age", 35);
  }

  @Test
  @DisplayName("US-04: toResponse sao chép đủ trường và làm sạch lại before/after khi đọc")
  void testToResponseSanitizesOnRead() {
    Instant at = Instant.parse("2026-10-01T08:00:00Z");
    AuditEntity entity = new AuditEntity("users", "507f1f77bcf86cd799439012");
    AuditLog stored =
        AuditLog.builder()
            .id("507f1f77bcf86cd799439011")
            .at(at)
            .userId("507f1f77bcf86cd799439012")
            .action(AuditAction.LOGIN)
            .entity(entity)
            .before(Map.of("username", "alice", "passwordHash", "$2a$10$leaked"))
            .after(null)
            .reason(null)
            .ip("203.0.113.7")
            .build();

    AuditLogResponse response = mapper.toResponse(stored);

    assertThat(response.getId()).isEqualTo("507f1f77bcf86cd799439011");
    assertThat(response.getAt()).isEqualTo(at);
    assertThat(response.getUserId()).isEqualTo("507f1f77bcf86cd799439012");
    assertThat(response.getAction()).isEqualTo(AuditAction.LOGIN);
    assertThat(response.getEntity())
        .isEqualTo(new AuditLogResponse.EntityDto("users", "507f1f77bcf86cd799439012"));
    assertThat(response.getIp()).isEqualTo("203.0.113.7");
    assertThat(response.getAfter()).isNull();
    assertThat(response.getBefore())
        .asInstanceOf(InstanceOfAssertFactories.map(String.class, Object.class))
        .containsEntry("username", "alice")
        .containsEntry("passwordHash", "[PROTECTED]");
  }

  @Test
  @DisplayName("SCORE_UPDATE: toResponse loại bỏ mảng changes nhưng giữ nguyên các trường tóm tắt")
  void testToResponseStripsChangesOnScoreUpdate() {
    AuditLog stored =
        AuditLog.builder()
            .id("507f1f77bcf86cd799439011")
            .action(AuditAction.SCORE_UPDATE)
            .before(
                Map.of(
                    "sectionCode",
                    "SEC-01",
                    "overwrittenCount",
                    2,
                    "changedCount",
                    2,
                    "changes",
                    java.util.List.of(Map.of("studentCode", "SV001", "rawScore", 5.0))))
            .after(
                Map.of(
                    "sectionCode",
                    "SEC-01",
                    "insertedCount",
                    1,
                    "overwrittenCount",
                    2,
                    "changedCount",
                    2,
                    "changes",
                    java.util.List.of(Map.of("studentCode", "SV001", "rawScore", 8.0))))
            .reason("Phúc khảo")
            .build();

    AuditLogResponse response = mapper.toResponse(stored);

    assertThat(response.getBefore())
        .asInstanceOf(InstanceOfAssertFactories.map(String.class, Object.class))
        .containsEntry("sectionCode", "SEC-01")
        .containsEntry("overwrittenCount", 2)
        .doesNotContainKey("changes");
    assertThat(response.getAfter())
        .asInstanceOf(InstanceOfAssertFactories.map(String.class, Object.class))
        .containsEntry("insertedCount", 1)
        .containsEntry("changedCount", 2)
        .doesNotContainKey("changes");
  }
}
