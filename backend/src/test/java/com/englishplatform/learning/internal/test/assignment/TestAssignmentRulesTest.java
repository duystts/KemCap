package com.englishplatform.learning.internal.test.assignment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.englishplatform.learning.internal.test.authoring.TestPurpose;
import com.englishplatform.learning.internal.test.authoring.TestStatus;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** U8 (T190, FR-S25, M-2): bài nào giao được, khi nào được cho xem đáp án; hủy lần giao. */
class TestAssignmentRulesTest {

  private static final Instant NOW = Instant.parse("2026-11-27T02:00:00Z");
  private static final UUID VERSION = UUID.randomUUID();

  private static ErrorCode code(
      TestPurpose purpose, TestStatus status, UUID version, boolean reveal, Instant dueAt) {
    try {
      TestAssignment.requireAssignable(purpose, status, version, reveal, dueAt, NOW);
      return null;
    } catch (BusinessException e) {
      return e.code();
    }
  }

  @Test
  void publishedTeachingOrBothTestIsAssignable() {
    assertThatCode(
            () ->
                TestAssignment.requireAssignable(
                    TestPurpose.TEACHING, TestStatus.PUBLISHED, VERSION, true, null, NOW))
        .doesNotThrowAnyException();
    assertThatCode(
            () ->
                TestAssignment.requireAssignable(
                    TestPurpose.BOTH,
                    TestStatus.PUBLISHED,
                    VERSION,
                    false,
                    NOW.plusSeconds(3600),
                    NOW))
        .doesNotThrowAnyException();
  }

  @Test
  void draftUnpublishedOrPlacementTestIsRejectedWith400() {
    assertThat(code(TestPurpose.TEACHING, TestStatus.DRAFT, null, false, null))
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
    assertThat(code(TestPurpose.TEACHING, TestStatus.UNPUBLISHED, VERSION, false, null))
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
    assertThat(code(TestPurpose.PLACEMENT, TestStatus.PUBLISHED, VERSION, false, null))
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
    assertThat(ErrorCode.VALIDATION_FAILED.status().value()).isEqualTo(400);
  }

  @Test
  void revealOnlyForTeachingPurpose() {
    assertThat(code(TestPurpose.BOTH, TestStatus.PUBLISHED, VERSION, true, null))
        .isEqualTo(ErrorCode.REVEAL_NOT_ALLOWED);
    assertThat(code(TestPurpose.TEACHING, TestStatus.PUBLISHED, VERSION, true, null)).isNull();
    assertThat(ErrorCode.REVEAL_NOT_ALLOWED.status().value()).isEqualTo(422);
  }

  @Test
  void dueAtMustBeInTheFuture() {
    assertThat(code(TestPurpose.TEACHING, TestStatus.PUBLISHED, VERSION, false, NOW))
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
    assertThat(code(TestPurpose.TEACHING, TestStatus.PUBLISHED, VERSION, false, NOW.plusSeconds(1)))
        .isNull();
  }

  @Test
  void cancelKeepsFirstCancellationTime() {
    TestAssignment a =
        new TestAssignment(
            UUID.randomUUID(), VERSION, UUID.randomUUID(), UUID.randomUUID(), null, false);
    assertThat(a.isCancelled()).isFalse();
    a.cancel(NOW);
    a.cancel(NOW.plusSeconds(60));
    assertThat(a.getCancelledAt()).isEqualTo(NOW);
  }
}
