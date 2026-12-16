package com.hcmute.lms.lmsapi.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.dto.calculation.CalculationRunRequest;
import com.hcmute.lms.lmsapi.dto.calculation.CalculationRunResponse;
import com.hcmute.lms.lmsapi.enums.CalculationScope;
import com.hcmute.lms.lmsapi.enums.CalculationStatus;
import com.hcmute.lms.lmsapi.service.CalculationService;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

@ExtendWith(MockitoExtension.class)
@DisplayName("CalculationController Hybrid Async HTTP Status Tests (F06)")
class CalculationControllerTest {

  @Mock private CalculationService calculationService;
  @InjectMocks private CalculationController controller;

  private CalculationRunRequest request() {
    return CalculationRunRequest.builder()
        .scope(CalculationScope.SECTION)
        .sectionIds(List.of("671dcba5f123456789abcd03"))
        .build();
  }

  @Test
  @DisplayName("Returns 201 Created when run completes synchronously as SUCCESS or FAILED")
  void triggerCalculation_Returns201ForTerminalStatuses() {
    when(calculationService.triggerCalculation(any(), isNull()))
        .thenReturn(
            CalculationRunResponse.builder().id("r1").status(CalculationStatus.SUCCESS).build());
    ResponseEntity<CalculationRunResponse> successRes =
        controller.triggerCalculation(request(), null);
    assertThat(successRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);

    when(calculationService.triggerCalculation(any(), isNull()))
        .thenReturn(
            CalculationRunResponse.builder()
                .id("r2")
                .status(CalculationStatus.FAILED)
                .errorMessage("Lỗi nghiệp vụ")
                .build());
    ResponseEntity<CalculationRunResponse> failedRes =
        controller.triggerCalculation(request(), null);
    assertThat(failedRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(failedRes.getBody().getErrorMessage()).isEqualTo("Lỗi nghiệp vụ");
  }

  @Test
  @DisplayName("Returns 202 Accepted when run is still PROCESSING after wait timeout")
  void triggerCalculation_Returns202WhenStillProcessing() {
    when(calculationService.triggerCalculation(any(), isNull()))
        .thenReturn(
            CalculationRunResponse.builder().id("r3").status(CalculationStatus.PROCESSING).build());

    ResponseEntity<CalculationRunResponse> res = controller.triggerCalculation(request(), null);

    assertThat(res.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
    assertThat(res.getBody().getId()).isEqualTo("r3");
    assertThat(res.getBody().getStatus()).isEqualTo(CalculationStatus.PROCESSING);
  }
}
