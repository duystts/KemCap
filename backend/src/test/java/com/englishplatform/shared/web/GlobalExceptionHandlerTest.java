package com.englishplatform.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/** Xung đột {@code @Version} (hai người sửa cùng lúc) → 409 {@code CONCURRENT_MODIFICATION}. */
class GlobalExceptionHandlerTest {

  private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

  @Test
  void optimisticLockMapsTo409() {
    ProblemDetail pd =
        handler.handleOptimisticLock(
            new ObjectOptimisticLockingFailureException(Object.class, "enrollment-id"));
    assertThat(pd.getStatus()).isEqualTo(409);
    assertThat(pd.getProperties()).containsEntry("code", "CONCURRENT_MODIFICATION");
  }

  /** 002 NFR-SEC-05: vượt ngưỡng → 429 kèm header {@code Retry-After} (giây). */
  @Test
  void rateLimitedSetsRetryAfterHeader() {
    ResponseEntity<ProblemDetail> response =
        handler.handleBusiness(
            new BusinessException(ErrorCode.RATE_LIMITED).withDetail("retryAfterSeconds", 42));

    assertThat(response.getStatusCode().value()).isEqualTo(429);
    assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("42");
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().getStatus()).isEqualTo(429);
    assertThat(response.getBody().getProperties()).containsEntry("code", "RATE_LIMITED");
  }

  @Test
  void otherBusinessErrorsHaveNoRetryAfter() {
    ResponseEntity<ProblemDetail> response =
        handler.handleBusiness(
            new BusinessException(ErrorCode.RETAKE_NOT_YET)
                .withDetail("nextAllowedAt", "2026-12-01T00:00:00Z"));

    assertThat(response.getHeaders().containsHeader(HttpHeaders.RETRY_AFTER)).isFalse();
    assertThat(response.getBody().getProperties())
        .containsEntry("nextAllowedAt", "2026-12-01T00:00:00Z");
  }

  @Test
  void maxUploadSizeMapsTo413FileTooLarge() {
    ProblemDetail pd = handler.handleMaxUpload(new MaxUploadSizeExceededException(20_971_520L));

    assertThat(pd.getStatus()).isEqualTo(413);
    assertThat(pd.getProperties()).containsEntry("code", "FILE_TOO_LARGE");
  }

  static java.util.stream.Stream<Arguments> newCodes() {
    return Map.ofEntries(
            Map.entry("RATE_LIMITED", 429),
            Map.entry("EMAIL_NOT_VERIFIED", 403),
            Map.entry("GUARDIAN_CONSENT_PENDING", 403),
            Map.entry("TOKEN_INVALID", 410),
            Map.entry("SELF_ENROLLMENT_PENDING_EXISTS", 409),
            Map.entry("PACKAGE_NOT_OPEN", 422),
            Map.entry("ENROLLMENT_NOT_CANCELLABLE", 409),
            Map.entry("ENROLLMENT_TEACHER_REQUIRED", 409),
            Map.entry("CONSULTATION_OPEN_EXISTS", 409),
            Map.entry("TEST_INVALID", 422),
            Map.entry("TEST_NOT_EDITABLE", 409),
            Map.entry("FILE_TYPE_NOT_ALLOWED", 422),
            Map.entry("FILE_TOO_LARGE", 413),
            Map.entry("PLACEMENT_UNAVAILABLE", 404),
            Map.entry("RETAKE_NOT_YET", 409),
            Map.entry("ATTEMPT_CLOSED", 409),
            Map.entry("POINTS_OUT_OF_RANGE", 422),
            Map.entry("PLAY_LIMIT_REACHED", 409),
            Map.entry("REVEAL_NOT_ALLOWED", 422),
            Map.entry("TOPIC_NAME_TAKEN", 409),
            Map.entry("TEACHER_MISMATCH", 409),
            Map.entry("ACCOUNT_DEACTIVATED", 403))
        .entrySet()
        .stream()
        .map(e -> Arguments.of(e.getKey(), e.getValue()));
  }

  /**
   * Mã mới của 002 (contracts/rest-api.md, Mã lỗi mới và bổ sung 2026-11-25) trả đúng HTTP status.
   */
  @ParameterizedTest(name = "{0} -> {1}")
  @MethodSource("newCodes")
  void newErrorCodesMapToContractStatus(String name, int status) {
    ErrorCode code = ErrorCode.valueOf(name);
    ResponseEntity<ProblemDetail> response = handler.handleBusiness(new BusinessException(code));

    assertThat(response.getStatusCode().value()).isEqualTo(status);
    assertThat(response.getBody().getStatus()).isEqualTo(status);
    assertThat(response.getBody().getProperties()).containsEntry("code", name);
    assertThat(code.defaultMessage()).isNotBlank();
  }
}
