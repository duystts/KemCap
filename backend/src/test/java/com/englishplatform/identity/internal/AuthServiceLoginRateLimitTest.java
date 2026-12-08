package com.englishplatform.identity.internal;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.englishplatform.shared.ratelimit.RateLimitProperties;
import com.englishplatform.shared.ratelimit.RateLimiter;
import com.englishplatform.shared.security.SecurityProperties;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import com.englishplatform.support.TestClockConfig.MutableClock;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * Giới hạn đăng nhập theo IP chạy trước mọi truy vấn DB (002 contract {@code /auth/login}, R-05).
 * IT nới ngưỡng IP vì mọi request MockMvc cùng một địa chỉ nên ngưỡng thật kiểm ở đây.
 */
class AuthServiceLoginRateLimitTest {

  private UserAccountRepository users;
  private RateLimiter rateLimiter;
  private AuthService service;

  @BeforeEach
  void setUp() {
    users = mock(UserAccountRepository.class);
    // acquireOrThrow là default method: chạy thật trên tryAcquire/retryAfter đã stub
    rateLimiter = mock(RateLimiter.class, org.mockito.Mockito.CALLS_REAL_METHODS);
    RateLimitProperties limits = new RateLimitProperties(0, 0, 0, 0, null, 0, null, 0, 0, 0);
    service =
        new AuthService(
            users,
            mock(AuthTokenRepository.class),
            new BCryptPasswordEncoder(4),
            mock(AccessTokenIssuer.class),
            new SecurityProperties("x".repeat(40), 15, 7),
            rateLimiter,
            limits,
            new MutableClock(Instant.parse("2026-11-20T00:00:00Z")));
  }

  @Test
  void ipOverThirtyPer15MinutesIsRejectedBeforeAnyQuery() {
    when(rateLimiter.tryAcquire(eq("login-ip"), eq("1.2.3.4"), eq(30), any(Duration.class)))
        .thenReturn(false);
    when(rateLimiter.retryAfter(anyString(), anyString(), anyInt(), any(Duration.class)))
        .thenReturn(Duration.ofSeconds(90));

    assertThatThrownBy(() -> service.login("a@test.local", "Matkhau123", "1.2.3.4"))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e ->
                org.assertj.core.api.Assertions.assertThat(e.code())
                    .isEqualTo(ErrorCode.RATE_LIMITED));
    verifyNoInteractions(users);
  }
}
