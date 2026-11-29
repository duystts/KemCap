package com.englishplatform.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.englishplatform.support.TestClockConfig.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * Tuổi dưới 16 tính theo lúc đăng ký, không theo lúc bấm link xác thực (002 FR-S04, T251): người
 * đăng ký khi còn 15 tuổi rồi qua sinh nhật 16 trước khi xác thực vẫn cần đồng ý của người giám hộ.
 */
class GuardianConsentAgeAtRegistrationTest {

  // 2026-12-01 theo giờ Việt Nam tròn 16 tuổi
  private static final LocalDate DOB = LocalDate.of(2010, 12, 1);

  private MutableClock clock;
  private InvitationService invitations;

  @BeforeEach
  void setUp() {
    clock = new MutableClock(Instant.parse("2026-11-30T03:00:00Z"));
    invitations =
        new InvitationService(
            mock(UserAccountRepository.class),
            mock(AuthTokenRepository.class),
            mock(PolicyConsentRepository.class),
            mock(GuardianConsentRepository.class),
            new PrivacyProperties("2026-11", 16),
            new BCryptPasswordEncoder(4),
            mock(ApplicationEventPublisher.class),
            clock);
  }

  private UserAccount registerNow() {
    return UserAccount.selfRegistered(
        "be@test.local", "Bé", DOB, null, "Asia/Ho_Chi_Minh", "hash", clock.instant());
  }

  @Test
  void registeredAt15StillNeedsConsentAfterTurning16BeforeVerifying() {
    UserAccount user = registerNow();

    clock.advance(Duration.ofDays(2)); // 2026-12-02: đã 16 tuổi lúc bấm link
    assertThat(user.ageAt(clock.instant())).isEqualTo(16);

    assertThat(invitations.needsGuardianConsent(user)).isTrue();
  }

  @Test
  void registeredAfterTurning16DoesNotNeedConsent() {
    clock.advance(Duration.ofDays(2));
    UserAccount user = registerNow();

    assertThat(invitations.needsGuardianConsent(user)).isFalse();
  }

  @Test
  void reRegisteringWhilePendingMovesTheRegistrationTime() {
    UserAccount user = registerNow();
    clock.advance(Duration.ofDays(2));

    user.overwritePendingRegistration("Bé", DOB, null, "hash2", clock.instant());

    assertThat(invitations.needsGuardianConsent(user)).isFalse();
  }
}
