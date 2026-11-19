package com.englishplatform.shared.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import com.englishplatform.support.TestClockConfig.MutableClock;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** Cửa sổ trượt trong bộ nhớ (002 R-05, nfr P-7, NFR-SEC-05/SEC-12). */
class InMemoryRateLimiterTest {

  private static final Instant T0 = Instant.parse("2026-11-20T00:00:00Z");
  private static final Duration HOUR = Duration.ofHours(1);

  private final MutableClock clock = new MutableClock(T0);
  private final InMemoryRateLimiter limiter = new InMemoryRateLimiter(clock, 100_000);

  @Test
  void allowsExactlyLimitWithinWindowThenRejects() {
    for (int i = 0; i < 3; i++) {
      assertThat(limiter.tryAcquire("forgot-email", "a@test.local", 3, HOUR)).isTrue();
      clock.advance(Duration.ofMinutes(1));
    }
    assertThat(limiter.tryAcquire("forgot-email", "a@test.local", 3, HOUR)).isFalse();
  }

  @Test
  void allowsAgainAfterOldestHitLeavesWindow() {
    limiter.tryAcquire("b", "k", 2, HOUR);
    clock.advance(Duration.ofMinutes(10));
    limiter.tryAcquire("b", "k", 2, HOUR);
    assertThat(limiter.tryAcquire("b", "k", 2, HOUR)).isFalse();

    clock.advance(Duration.ofMinutes(50).plusSeconds(1));
    assertThat(limiter.tryAcquire("b", "k", 2, HOUR)).isTrue();
    assertThat(limiter.tryAcquire("b", "k", 2, HOUR)).isFalse();
  }

  @Test
  void bucketsAndKeysCountIndependently() {
    assertThat(limiter.tryAcquire("b1", "k", 1, HOUR)).isTrue();
    assertThat(limiter.tryAcquire("b1", "k", 1, HOUR)).isFalse();
    assertThat(limiter.tryAcquire("b2", "k", 1, HOUR)).isTrue();
    assertThat(limiter.tryAcquire("b1", "other", 1, HOUR)).isTrue();
  }

  @Test
  void retryAfterIsSecondsUntilOldestHitLeavesWindow() {
    limiter.tryAcquire("b", "k", 2, HOUR);
    clock.advance(Duration.ofMinutes(20));
    limiter.tryAcquire("b", "k", 2, HOUR);
    clock.advance(Duration.ofMinutes(5));

    assertThat(limiter.retryAfter("b", "k", 2, HOUR)).isEqualTo(Duration.ofMinutes(35));
  }

  @Test
  void retryAfterIsAtLeastOneSecond() {
    limiter.tryAcquire("b", "k", 1, Duration.ofSeconds(60));
    clock.advance(Duration.ofMillis(59_900));

    assertThat(limiter.retryAfter("b", "k", 1, Duration.ofSeconds(60)))
        .isEqualTo(Duration.ofSeconds(1));
  }

  @Test
  void retryAfterIsZeroWhenNotLimited() {
    assertThat(limiter.retryAfter("b", "k", 1, HOUR)).isEqualTo(Duration.ZERO);
  }

  @Test
  void minIntervalBlocksSecondCallWithin60Seconds() {
    Duration interval = Duration.ofSeconds(60);
    assertThat(limiter.tryAcquire("forgot-interval", "a", 1, interval)).isTrue();
    clock.advance(Duration.ofSeconds(59));
    assertThat(limiter.tryAcquire("forgot-interval", "a", 1, interval)).isFalse();
    clock.advance(Duration.ofSeconds(2));
    assertThat(limiter.tryAcquire("forgot-interval", "a", 1, interval)).isTrue();
  }

  @Test
  void acquireOrThrowRaisesRateLimitedWithRetryAfterSeconds() {
    limiter.acquireOrThrow("b", "k", 1, Duration.ofSeconds(60));
    clock.advance(Duration.ofSeconds(18));

    assertThatThrownBy(() -> limiter.acquireOrThrow("b", "k", 1, Duration.ofSeconds(60)))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> {
              assertThat(e.code()).isEqualTo(ErrorCode.RATE_LIMITED);
              assertThat(e.details()).containsEntry("retryAfterSeconds", 42L);
            });
  }

  @Test
  void keyCountIsCappedAndOldestKeyIsEvicted() {
    InMemoryRateLimiter small = new InMemoryRateLimiter(clock, 100_000);
    assertThatCode(
            () -> {
              for (int i = 0; i < 200_000; i++) {
                small.tryAcquire("register-ip", "10.0." + i, 5, HOUR);
              }
            })
        .doesNotThrowAnyException();

    assertThat(small.keyCount()).isLessThanOrEqualTo(100_000);
    // khóa cũ nhất đã bị loại nên được tính lại từ đầu; khóa mới nhất vẫn giữ bộ đếm
    for (int i = 0; i < 5; i++) {
      assertThat(small.tryAcquire("register-ip", "10.0.0", 5, HOUR)).isTrue();
    }
    for (int i = 0; i < 4; i++) {
      assertThat(small.tryAcquire("register-ip", "10.0.199999", 5, HOUR)).isTrue();
    }
    assertThat(small.tryAcquire("register-ip", "10.0.199999", 5, HOUR)).isFalse();
  }

  @Test
  void evictExpiredRemovesKeysWhoseHitsLeftTheWindow() {
    limiter.tryAcquire("b", "old", 1, Duration.ofMinutes(1));
    limiter.tryAcquire("b", "long", 1, HOUR);
    clock.advance(Duration.ofMinutes(5));

    limiter.evictExpired();

    assertThat(limiter.keyCount()).isEqualTo(1);
  }

  @Test
  void clearForgetsEverything() {
    limiter.tryAcquire("b", "k", 1, HOUR);
    limiter.clear();
    assertThat(limiter.keyCount()).isZero();
    assertThat(limiter.tryAcquire("b", "k", 1, HOUR)).isTrue();
  }
}
