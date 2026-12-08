package com.englishplatform.notification.internal;

import com.englishplatform.identity.EmailVerificationRequested;
import com.englishplatform.identity.GuardianConsentPending;
import com.englishplatform.identity.PasswordResetRequested;
import com.englishplatform.identity.SelfSignupActivated;
import com.englishplatform.identity.SignupAttemptOnExistingAccount;
import com.englishplatform.identity.UserDirectory;
import com.englishplatform.identity.UserInvited;
import com.englishplatform.identity.UserView;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Email mời kích hoạt, đặt lại mật khẩu và luồng tự đăng ký (002 U2). Đọc lại người nhận thay vì
 * tin email/tên trong event: event có thể tới sau lúc ẩn danh hóa, khi địa chỉ cũ không còn được
 * dùng (FR-031).
 */
@Component
class IdentityNotificationListener {

  /** Khóa chống trùng theo giờ (UTC) cho email "có người đăng ký bằng email của bạn" (M-5). */
  private static final DateTimeFormatter HOUR =
      DateTimeFormatter.ofPattern("yyyyMMddHH").withZone(ZoneOffset.UTC);

  private static final String GUARDIAN_PENDING_LINK =
      "/admin/users?status=AWAITING_GUARDIAN_CONSENT";

  private final DispatchService dispatchService;
  private final UserDirectory userDirectory;
  private final String frontendUrl;
  private final Clock clock;

  IdentityNotificationListener(
      DispatchService dispatchService,
      UserDirectory userDirectory,
      @Value("${app.frontend-url}") String frontendUrl,
      Clock clock) {
    this.dispatchService = dispatchService;
    this.userDirectory = userDirectory;
    this.frontendUrl = frontendUrl;
    this.clock = clock;
  }

  @ApplicationModuleListener
  void on(UserInvited event) {
    UserView user = userDirectory.find(event.userId()).orElse(null);
    if (user == null) {
      return;
    }
    String link = frontendUrl + "/accept-invite?token=" + encode(event.inviteToken());
    dispatchService.notify(
        "user:" + event.userId() + ":invite:" + event.tokenId(),
        event.userId(),
        user.email(),
        "Mời kích hoạt tài khoản English 1-1",
        "invite",
        Map.of("fullName", user.fullName(), "link", link),
        null);
  }

  @ApplicationModuleListener
  void on(PasswordResetRequested event) {
    UserView user = userDirectory.find(event.userId()).orElse(null);
    if (user == null) {
      return;
    }
    String link = frontendUrl + "/reset-password?token=" + encode(event.resetToken());
    dispatchService.notify(
        "user:" + event.userId() + ":reset:" + event.tokenId(),
        event.userId(),
        user.email(),
        "Đặt lại mật khẩu English 1-1",
        "reset-password",
        Map.of("link", link),
        null);
  }

  /**
   * Email xác thực là lời gọi {@code essential=true} duy nhất (NFR-SEC-10): người dưới 16 tuổi tự
   * đăng ký vẫn phải nhận được link, dù chưa có đồng ý của người giám hộ.
   */
  @ApplicationModuleListener
  void on(EmailVerificationRequested event) {
    UserView user = userDirectory.find(event.userId()).orElse(null);
    if (user == null) {
      return;
    }
    String link = frontendUrl + "/verify-email?token=" + encode(event.rawToken());
    dispatchService.notify(
        "user:" + event.userId() + ":verify:" + event.tokenId(),
        event.userId(),
        user.email(),
        "Xác thực email đăng ký English 1-1",
        "verify-email",
        Map.of("fullName", user.fullName(), "link", link),
        null,
        true);
  }

  @ApplicationModuleListener
  void on(SignupAttemptOnExistingAccount event) {
    UserView user = userDirectory.find(event.userId()).orElse(null);
    if (user == null) {
      return;
    }
    dispatchService.notify(
        "user:" + event.userId() + ":signup-existing:" + HOUR.format(clock.instant()),
        event.userId(),
        user.email(),
        "Có người vừa đăng ký bằng email của bạn",
        "signup-attempt-existing",
        Map.of("loginLink", frontendUrl + "/login", "forgotLink", frontendUrl + "/forgot-password"),
        null);
  }

  @ApplicationModuleListener
  void on(GuardianConsentPending event) {
    UserView student = userDirectory.find(event.userId()).orElse(null);
    if (student == null) {
      return;
    }
    for (UserView admin : userDirectory.findAdmins()) {
      dispatchService.notify(
          "user:" + admin.id() + ":guardian-pending:" + event.userId(),
          admin.id(),
          admin.email(),
          "Học viên tự đăng ký chờ đồng ý người giám hộ",
          "guardian-pending-admin",
          Map.of("studentName", student.fullName(), "link", frontendUrl + GUARDIAN_PENDING_LINK),
          new DispatchService.InApp(
              "GUARDIAN_CONSENT_PENDING",
              "Chờ đồng ý người giám hộ",
              student.fullName() + " (dưới 16 tuổi) vừa tự đăng ký và xác thực email.",
              GUARDIAN_PENDING_LINK,
              event.userId()));
    }
  }

  @ApplicationModuleListener
  void on(SelfSignupActivated event) {
    if (!event.viaGuardianConsent()) {
      return;
    }
    UserView user = userDirectory.find(event.userId()).orElse(null);
    if (user == null) {
      return;
    }
    dispatchService.notify(
        "user:" + event.userId() + ":self-signup-ready",
        event.userId(),
        user.email(),
        "Tài khoản English 1-1 đã sẵn sàng",
        "self-signup-ready",
        Map.of("fullName", user.fullName(), "link", frontendUrl + "/login"),
        null);
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }
}
