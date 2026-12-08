package com.englishplatform.notification.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.englishplatform.identity.EmailVerificationRequested;
import com.englishplatform.identity.GuardianConsentPending;
import com.englishplatform.identity.Role;
import com.englishplatform.identity.SelfSignupActivated;
import com.englishplatform.identity.SignupAttemptOnExistingAccount;
import com.englishplatform.identity.UserDirectory;
import com.englishplatform.identity.UserStatus;
import com.englishplatform.identity.UserView;
import com.englishplatform.support.TestClockConfig.MutableClock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Email của luồng tự đăng ký (002 U2, NFR-REL-08, NFR-SEC-10). */
class IdentityNotificationListenerTest {

  private static final String FRONTEND = "http://localhost:5173";

  private DispatchService dispatchService;
  private UserDirectory userDirectory;
  private IdentityNotificationListener listener;
  private final MutableClock clock = new MutableClock(Instant.parse("2026-11-20T03:15:00Z"));

  private final UUID userId = UUID.randomUUID();
  private final UUID admin1 = UUID.randomUUID();
  private final UUID admin2 = UUID.randomUUID();

  @BeforeEach
  void setUp() {
    dispatchService = mock(DispatchService.class);
    userDirectory = mock(UserDirectory.class);
    listener = new IdentityNotificationListener(dispatchService, userDirectory, FRONTEND, clock);
    when(userDirectory.find(userId))
        .thenReturn(
            Optional.of(
                new UserView(
                    userId,
                    "hocvien@test.local",
                    "Bé Na",
                    Role.STUDENT,
                    UserStatus.PENDING_EMAIL_VERIFICATION,
                    "Asia/Ho_Chi_Minh")));
    when(userDirectory.findAdmins())
        .thenReturn(
            List.of(
                new UserView(
                    admin1,
                    "a1@test.local",
                    "Giáo vụ 1",
                    Role.ADMIN,
                    UserStatus.ACTIVE,
                    "Asia/Ho_Chi_Minh"),
                new UserView(
                    admin2,
                    "a2@test.local",
                    "Giáo vụ 2",
                    Role.ADMIN,
                    UserStatus.ACTIVE,
                    "Asia/Ho_Chi_Minh")));
  }

  @Test
  @SuppressWarnings("unchecked")
  void emailVerificationIsEssentialAndLinksToVerifyPage() {
    UUID tokenId = UUID.randomUUID();
    listener.on(
        new EmailVerificationRequested(userId, "hocvien@test.local", "Bé Na", tokenId, "abc-_1"));

    ArgumentCaptor<Map<String, Object>> model = ArgumentCaptor.forClass(Map.class);
    verify(dispatchService)
        .notify(
            eq("user:" + userId + ":verify:" + tokenId),
            eq(userId),
            eq("hocvien@test.local"),
            anyString(),
            eq("verify-email"),
            model.capture(),
            eq(null),
            eq(true));
    assertThat(model.getValue())
        .containsEntry("link", FRONTEND + "/verify-email?token=abc-_1")
        .containsEntry("fullName", "Bé Na");
  }

  @Test
  void signupAttemptOnExistingAccountIsDedupedPerHour() {
    listener.on(new SignupAttemptOnExistingAccount(userId));

    verify(dispatchService)
        .notify(
            eq("user:" + userId + ":signup-existing:2026112003"),
            eq(userId),
            eq("hocvien@test.local"),
            anyString(),
            eq("signup-attempt-existing"),
            anyMap(),
            eq(null));
  }

  @Test
  void guardianConsentPendingNotifiesEveryAdminInApp() {
    listener.on(new GuardianConsentPending(userId));

    ArgumentCaptor<UUID> recipients = ArgumentCaptor.forClass(UUID.class);
    ArgumentCaptor<DispatchService.InApp> inApp =
        ArgumentCaptor.forClass(DispatchService.InApp.class);
    verify(dispatchService, times(2))
        .notify(
            anyString(),
            recipients.capture(),
            anyString(),
            anyString(),
            eq("guardian-pending-admin"),
            anyMap(),
            inApp.capture());
    assertThat(recipients.getAllValues()).containsExactly(admin1, admin2);
    assertThat(inApp.getAllValues())
        .allSatisfy(
            n -> {
              assertThat(n).isNotNull();
              assertThat(n.aboutStudentId()).isEqualTo(userId);
              assertThat(n.link()).isEqualTo("/admin/users?status=AWAITING_GUARDIAN_CONSENT");
            });
  }

  @Test
  void selfSignupActivatedViaGuardianConsentTellsTheUser() {
    listener.on(new SelfSignupActivated(userId, true));

    verify(dispatchService)
        .notify(
            eq("user:" + userId + ":self-signup-ready"),
            eq(userId),
            eq("hocvien@test.local"),
            anyString(),
            eq("self-signup-ready"),
            anyMap(),
            eq(null));
  }

  @Test
  void selfSignupActivatedByEmailAloneSendsNothing() {
    listener.on(new SelfSignupActivated(userId, false));

    verifyNoInteractions(dispatchService);
  }

  @Test
  void unknownUserSendsNothing() {
    UUID ghost = UUID.randomUUID();
    when(userDirectory.find(ghost)).thenReturn(Optional.empty());

    listener.on(new EmailVerificationRequested(ghost, "x@test.local", "X", UUID.randomUUID(), "t"));
    listener.on(new SignupAttemptOnExistingAccount(ghost));

    verify(dispatchService, never())
        .notify(any(), any(), any(), any(), any(), anyMap(), any(), anyBoolean());
    verify(dispatchService, never()).notify(any(), any(), any(), any(), any(), anyMap(), any());
  }
}
