package com.englishplatform.learning.internal.path.draft;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.englishplatform.learning.LearningEvents.TestAttemptCompleted;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

/**
 * Nhánh thử lại của listener tự sinh bản nháp (003 P-1, NFR-REL-03, review-U2 F2): va chạm unique
 * index hoặc khóa lạc quan → gọi lại đúng một lần; lỗi lần hai lan ra để publication được giữ lại
 * và phát lại; lượt không phải test đầu vào → không gọi.
 */
class PathDraftListenerTest {

  private PathDraftService service;
  private PathDraftListener listener;
  private final UUID attemptId = UUID.randomUUID();
  private final TestAttemptCompleted placement =
      new TestAttemptCompleted(attemptId, UUID.randomUUID(), "PLACEMENT", false);

  @BeforeEach
  void setUp() {
    service = mock(PathDraftService.class);
    listener = new PathDraftListener(service);
  }

  @Test
  void generatesOnceWhenNoConflict() {
    when(service.generateFromAttempt(attemptId, null)).thenReturn(Optional.empty());

    listener.on(placement);

    verify(service, times(1)).generateFromAttempt(attemptId, null);
  }

  @Test
  void uniqueViolationIsRetriedOnce() {
    when(service.generateFromAttempt(attemptId, null))
        .thenThrow(new DataIntegrityViolationException("learning_path_one_draft_uq"))
        .thenReturn(Optional.empty());

    listener.on(placement);

    verify(service, times(2)).generateFromAttempt(attemptId, null);
  }

  @Test
  void optimisticLockIsRetriedOnce() {
    when(service.generateFromAttempt(attemptId, null))
        .thenThrow(new ObjectOptimisticLockingFailureException("LearningPath", UUID.randomUUID()))
        .thenReturn(Optional.empty());

    listener.on(placement);

    verify(service, times(2)).generateFromAttempt(attemptId, null);
  }

  @Test
  void failingTwicePropagates() {
    when(service.generateFromAttempt(attemptId, null))
        .thenThrow(new DataIntegrityViolationException("lần 1"))
        .thenThrow(new DataIntegrityViolationException("lần 2"));

    assertThatThrownBy(() -> listener.on(placement))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("lần 2");
    verify(service, times(2)).generateFromAttempt(attemptId, null);
  }

  @Test
  void otherErrorsAreNotRetried() {
    when(service.generateFromAttempt(attemptId, null)).thenThrow(new IllegalStateException("x"));

    assertThatThrownBy(() -> listener.on(placement)).isInstanceOf(IllegalStateException.class);
    verify(service, times(1)).generateFromAttempt(attemptId, null);
  }

  @Test
  void nonPlacementAttemptIsIgnored() {
    listener.on(new TestAttemptCompleted(attemptId, UUID.randomUUID(), "ASSIGNMENT", false));

    verify(service, never()).generateFromAttempt(any(), any());
  }
}
