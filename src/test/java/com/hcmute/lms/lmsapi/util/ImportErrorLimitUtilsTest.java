package com.hcmute.lms.lmsapi.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.hcmute.lms.lmsapi.dto.common.ErrorResponse;
import com.hcmute.lms.lmsapi.dto.common.FieldErrorDetail;
import com.hcmute.lms.lmsapi.exception.GlobalExceptionHandler;
import com.hcmute.lms.lmsapi.exception.ImportValidationException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

@DisplayName("ImportErrorLimitUtils & GlobalExceptionHandler Import Cap Tests")
class ImportErrorLimitUtilsTest {

  @Test
  @DisplayName("Danh sách <= 100 lỗi không bị cắt, errorsTruncated = false")
  void doesNotTruncateWithinLimit() {
    List<String> errors = List.of("err1", "err2", "err3");
    assertThat(ImportErrorLimitUtils.totalCount(errors)).isEqualTo(3);
    assertThat(ImportErrorLimitUtils.isTruncated(errors)).isFalse();
    assertThat(ImportErrorLimitUtils.truncate(errors)).containsExactly("err1", "err2", "err3");
  }

  @Test
  @DisplayName("Danh sách > 100 lỗi bị cắt còn 100 phần tử đầu và errorsTruncated = true")
  void truncatesAboveMaxReturnedErrors() {
    List<FieldErrorDetail> errors = new ArrayList<>();
    for (int i = 1; i <= 150; i++) {
      errors.add(FieldErrorDetail.builder().field("line " + i).message("Lỗi dòng " + i).build());
    }

    assertThat(ImportErrorLimitUtils.totalCount(errors)).isEqualTo(150);
    assertThat(ImportErrorLimitUtils.isTruncated(errors)).isTrue();
    List<FieldErrorDetail> truncated = ImportErrorLimitUtils.truncate(errors);
    assertThat(truncated).hasSize(ImportErrorLimitUtils.MAX_RETURNED_ERRORS);
    assertThat(truncated.get(0).getField()).isEqualTo("line 1");
    assertThat(truncated.get(99).getField()).isEqualTo("line 100");

    GlobalExceptionHandler handler = new GlobalExceptionHandler();
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setRequestURI("/api/v1/sections/123/enrollments/import");

    ResponseEntity<ErrorResponse> response =
        handler.handleImportValidation(new ImportValidationException(errors), request);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().getFieldErrors()).hasSize(100);
    assertThat(response.getBody().getTotalErrorCount()).isEqualTo(150);
    assertThat(response.getBody().getErrorsTruncated()).isTrue();
  }
}
