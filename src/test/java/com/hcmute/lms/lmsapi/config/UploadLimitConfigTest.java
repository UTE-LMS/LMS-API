package com.hcmute.lms.lmsapi.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

@DisplayName("UploadLimitConfig: giới hạn dung lượng tải tệp (TD-39)")
class UploadLimitConfigTest {

  private static final String FILE_KEY = "spring.servlet.multipart.max-file-size";
  private static final String REQUEST_KEY = "spring.servlet.multipart.max-request-size";

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner().withUserConfiguration(UploadLimitConfig.class);

  @Test
  @DisplayName("UPLOAD_MAX_FILE_SIZE và UPLOAD_MAX_REQUEST_SIZE ghi đè giá trị mặc định")
  void environmentVariablesOverrideDefaults() {
    runner
        .withSystemProperties("UPLOAD_MAX_FILE_SIZE=2MB", "UPLOAD_MAX_REQUEST_SIZE=5MB")
        .run(
            context -> {
              assertThat(context.getEnvironment().getProperty(FILE_KEY)).isEqualTo("2MB");
              assertThat(context.getEnvironment().getProperty(REQUEST_KEY)).isEqualTo("5MB");
            });
  }

  @Test
  @DisplayName("Khóa chuẩn của Spring (application.properties) thắng giá trị mặc định")
  void applicationPropertyWinsOverDefaults() {
    runner
        .withPropertyValues(FILE_KEY + "=3MB")
        .run(
            context -> assertThat(context.getEnvironment().getProperty(FILE_KEY)).isEqualTo("3MB"));
  }
}
