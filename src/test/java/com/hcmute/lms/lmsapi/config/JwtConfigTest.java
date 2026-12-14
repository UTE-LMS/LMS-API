package com.hcmute.lms.lmsapi.config;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class JwtConfigTest {

  @Test
  @DisplayName("Từ chối khởi động khi JWT secret rỗng")
  void validateSecret_emptySecret_throwsIllegalStateException() {
    JwtConfig config = new JwtConfig();
    ReflectionTestUtils.setField(config, "secret", "");
    ReflectionTestUtils.setField(config, "ttlString", "60m");
    ReflectionTestUtils.setField(config, "issuer", "lms-api");

    assertThatThrownBy(config::validateSecret)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("JWT_SECRET");
  }

  @Test
  @DisplayName("Từ chối khởi động khi JWT secret ngắn hơn 32 bytes")
  void validateSecret_shortSecret_throwsIllegalStateException() {
    JwtConfig config = new JwtConfig();
    ReflectionTestUtils.setField(config, "secret", "short-secret");
    ReflectionTestUtils.setField(config, "ttlString", "60m");
    ReflectionTestUtils.setField(config, "issuer", "lms-api");

    assertThatThrownBy(config::validateSecret)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("32");
  }

  @Test
  @DisplayName("Chấp nhận JWT secret từ 32 bytes trở lên")
  void validateSecret_validSecret_succeeds() {
    JwtConfig config = new JwtConfig();
    ReflectionTestUtils.setField(config, "secret", "a".repeat(32));
    ReflectionTestUtils.setField(config, "ttlString", "60m");
    ReflectionTestUtils.setField(config, "issuer", "lms-api");

    assertThatNoException().isThrownBy(config::validateSecret);
  }
}
