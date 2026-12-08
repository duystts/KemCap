package com.englishplatform.identity.internal;

import com.englishplatform.identity.SignupAttemptOnExistingAccount;
import com.englishplatform.identity.SignupSource;
import com.englishplatform.identity.UserStatus;
import com.englishplatform.shared.ratelimit.RateLimitProperties;
import com.englishplatform.shared.ratelimit.RateLimiter;
import com.englishplatform.shared.web.BusinessException;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Tự đăng ký (002 FR-S01–S03). Thứ tự cố định để không lộ email đã tồn tại (NFR-SEC-04): giới hạn
 * tần suất theo IP và theo email → kiểm dữ liệu → luôn đúng một lần BCrypt → ghi theo nhánh. Mọi
 * nhánh trả về như nhau; email gửi bất đồng bộ sau commit.
 *
 * <p>Phần ghi chạy trong {@link TransactionTemplate} riêng thay vì {@code @Transactional} cả phương
 * thức: request song song cùng email mới làm vi phạm {@code user_account_email_uq} lúc flush, giao
 * dịch đó phải rollback trọn vẹn rồi mới bắt lỗi và trả như thường được.
 */
@Service
public class RegistrationService {

  static final String EMAIL_UNIQUE_INDEX = "user_account_email_uq";

  private final UserAccountRepository users;
  private final PolicyConsentRepository consents;
  private final EmailVerificationService verification;
  private final PrivacyProperties privacy;
  private final PasswordEncoder passwordEncoder;
  private final RateLimiter rateLimiter;
  private final RateLimitProperties limits;
  private final ApplicationEventPublisher events;
  private final TransactionTemplate tx;
  private final Clock clock;

  RegistrationService(
      UserAccountRepository users,
      PolicyConsentRepository consents,
      EmailVerificationService verification,
      PrivacyProperties privacy,
      PasswordEncoder passwordEncoder,
      RateLimiter rateLimiter,
      RateLimitProperties limits,
      ApplicationEventPublisher events,
      PlatformTransactionManager transactionManager,
      Clock clock) {
    this.users = users;
    this.consents = consents;
    this.verification = verification;
    this.privacy = privacy;
    this.passwordEncoder = passwordEncoder;
    this.rateLimiter = rateLimiter;
    this.limits = limits;
    this.events = events;
    this.tx = new TransactionTemplate(transactionManager);
    this.clock = clock;
  }

  public record RegisterCommand(
      String fullName,
      String email,
      LocalDate dateOfBirth,
      String password,
      String phone,
      String acceptedPolicyVersion,
      String timezone) {}

  public void register(RegisterCommand command, String ip) {
    String email = command.email().trim().toLowerCase(Locale.ROOT);
    Duration hour = Duration.ofHours(1);
    rateLimiter.acquireOrThrow(
        "register-ip", ip == null ? "" : ip, limits.registerPerIpHour(), hour);
    rateLimiter.acquireOrThrow("register-email", email, limits.registerPerEmailHour(), hour);
    // chung bộ đếm với gửi lại link: tổng thư gửi tới một email không vượt resend-per-email-hour
    rateLimiter.acquireOrThrow(
        EmailVerificationService.VERIFY_MAIL_BUCKET, email, limits.resendPerEmailHour(), hour);
    validate(command);
    // luôn một lần BCrypt ở mọi nhánh, kể cả khi email đã có (giống dummyHash ở AuthService)
    String passwordHash = passwordEncoder.encode(command.password());
    try {
      tx.executeWithoutResult(status -> write(command, email, passwordHash));
    } catch (DataIntegrityViolationException e) {
      if (!isEmailUniqueViolation(e)) {
        throw e;
      }
      // request song song vừa tạo cùng email: request kia đã gửi email, phản hồi như thường
    }
  }

  private void write(RegisterCommand command, String email, String passwordHash) {
    Optional<UserAccount> found = users.findByEmailIgnoreCase(email);
    if (found.isEmpty()) {
      UserAccount user =
          UserAccount.selfRegistered(
              email,
              command.fullName(),
              command.dateOfBirth(),
              command.phone(),
              command.timezone(),
              passwordHash,
              clock.instant());
      users.saveAndFlush(user);
      recordConsent(user);
      verification.issue(user);
      return;
    }
    UserAccount existing = found.get();
    if (existing.getSignupSource() == SignupSource.SELF
        && existing.getStatus() == UserStatus.PENDING_EMAIL_VERIFICATION) {
      UserAccount locked = users.findForUpdate(existing.getId()).orElseThrow();
      if (locked.getStatus() == UserStatus.PENDING_EMAIL_VERIFICATION) {
        locked.overwritePendingRegistration(
            command.fullName(),
            command.dateOfBirth(),
            command.phone(),
            passwordHash,
            clock.instant());
        recordConsent(locked);
        verification.issue(locked);
        return;
      }
    }
    // tài khoản đã có ở trạng thái khác: không đổi gì, chỉ báo chủ email (spec M-5)
    events.publishEvent(new SignupAttemptOnExistingAccount(existing.getId()));
  }

  /** Giữ bản đồng ý cũ, thêm bản mới nếu phiên bản đổi (NFR-PRIV-01). */
  private void recordConsent(UserAccount user) {
    if (!consents.existsByUserIdAndPolicyVersion(user.getId(), privacy.policyVersion())) {
      consents.save(new PolicyConsent(user.getId(), privacy.policyVersion(), clock.instant()));
    }
  }

  private void validate(RegisterCommand command) {
    if (!Objects.equals(command.acceptedPolicyVersion(), privacy.policyVersion())) {
      throw BusinessException.validation(
          "acceptedPolicyVersion",
          "Phiên bản chính sách không còn hiệu lực, vui lòng tải lại trang");
    }
    PasswordPolicy.check("password", command.password());
    LocalDate today = today();
    if (command.dateOfBirth() == null || !command.dateOfBirth().isBefore(today)) {
      throw BusinessException.validation("dateOfBirth", "Ngày sinh phải trước hôm nay");
    }
    if (command.timezone() != null) {
      try {
        ZoneId.of(command.timezone());
      } catch (DateTimeException e) {
        throw BusinessException.validation("timezone", "Múi giờ không hợp lệ");
      }
    }
  }

  private LocalDate today() {
    Instant now = clock.instant();
    return now.atZone(ZoneId.of(UserAccount.DEFAULT_TIMEZONE)).toLocalDate();
  }

  private static boolean isEmailUniqueViolation(DataIntegrityViolationException e) {
    String message = e.getMostSpecificCause().getMessage();
    return message != null && message.contains(EMAIL_UNIQUE_INDEX);
  }
}
