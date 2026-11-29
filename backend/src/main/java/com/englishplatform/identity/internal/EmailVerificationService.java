package com.englishplatform.identity.internal;

import com.englishplatform.identity.EmailVerificationRequested;
import com.englishplatform.identity.GuardianConsentPending;
import com.englishplatform.identity.UserStatus;
import com.englishplatform.shared.ratelimit.RateLimitProperties;
import com.englishplatform.shared.ratelimit.RateLimiter;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Xác thực email của tài khoản tự đăng ký (002 FR-S02, NFR-SEC-06): token 256 bit, chỉ lưu SHA-256,
 * hạn {@code app.auth.email-verify-ttl}; cấp token mới thì thu hồi token cũ; dùng token bằng cập
 * nhật có điều kiện nên hai request song song chỉ một bên thắng.
 */
@Service
public class EmailVerificationService {

  private final UserAccountRepository users;
  private final AuthTokenRepository tokens;
  private final InvitationService invitations;
  private final RateLimiter rateLimiter;
  private final RateLimitProperties limits;
  private final ApplicationEventPublisher events;
  private final Clock clock;
  private final Duration ttl;

  EmailVerificationService(
      UserAccountRepository users,
      AuthTokenRepository tokens,
      InvitationService invitations,
      RateLimiter rateLimiter,
      RateLimitProperties limits,
      ApplicationEventPublisher events,
      Clock clock,
      @Value("${app.auth.email-verify-ttl:PT24H}") Duration ttl) {
    this.users = users;
    this.tokens = tokens;
    this.invitations = invitations;
    this.rateLimiter = rateLimiter;
    this.limits = limits;
    this.events = events;
    this.clock = clock;
    this.ttl = ttl;
  }

  /** Thu hồi link cũ, cấp link mới và phát {@link EmailVerificationRequested}. */
  @Transactional
  public void issue(UserAccount user) {
    Instant now = clock.instant();
    tokens.revokeAll(user.getId(), AuthToken.Type.EMAIL_VERIFY, now);
    String raw = TokenHasher.newToken();
    AuthToken token =
        tokens.save(
            new AuthToken(
                user.getId(), AuthToken.Type.EMAIL_VERIFY, TokenHasher.hash(raw), now.plus(ttl)));
    events.publishEvent(
        new EmailVerificationRequested(
            user.getId(), user.getEmail(), user.getFullName(), token.getId(), raw));
  }

  /**
   * Dùng token: trả trạng thái mới ({@code ACTIVE} hoặc {@code AWAITING_GUARDIAN_CONSENT}). Hết
   * hạn, đã dùng, bị thay hoặc sai → 410 {@code TOKEN_INVALID}.
   */
  @Transactional(noRollbackFor = BusinessException.class)
  public UserStatus verify(String rawToken) {
    if (rawToken == null || rawToken.isBlank()) {
      throw invalid();
    }
    Instant now = clock.instant();
    AuthToken token =
        tokens
            .findByTokenHashAndType(TokenHasher.hash(rawToken), AuthToken.Type.EMAIL_VERIFY)
            .filter(t -> t.isUsable(now))
            .orElseThrow(EmailVerificationService::invalid);
    UserAccount user =
        users
            .findForUpdate(token.getUserId())
            .filter(u -> u.getStatus() == UserStatus.PENDING_EMAIL_VERIFICATION)
            .orElseThrow(EmailVerificationService::invalid);
    if (tokens.markUsedIfUnused(token.getId(), now) != 1) {
      throw invalid();
    }
    boolean needsGuardian = invitations.needsGuardianConsent(user);
    user.verifyEmail(needsGuardian);
    if (needsGuardian) {
      events.publishEvent(new GuardianConsentPending(user.getId()));
    }
    return user.getStatus();
  }

  /**
   * Bộ đếm theo email dùng chung cho đăng ký và gửi lại link (T250): một email nhận tối đa {@code
   * resend-per-email-hour} thư mỗi giờ dù đến từ đường nào.
   */
  public static final String VERIFY_MAIL_BUCKET = "verify-mail-email";

  /**
   * Gửi lại link: giới hạn theo IP, rồi theo email (khoảng cách tối thiểu + số lần/giờ, bộ đếm
   * chung với đăng ký) trước khi tra DB; chỉ cấp lại khi tài khoản còn chờ xác thực. Không lộ email
   * có tồn tại hay không (NFR-SEC-04).
   */
  @Transactional
  public void resend(String email, String ip) {
    Duration hour = Duration.ofHours(1);
    rateLimiter.acquireOrThrow("resend-ip", ip == null ? "" : ip, limits.resendPerIpHour(), hour);
    String normalized = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    if (normalized.isEmpty()) {
      return;
    }
    rateLimiter.acquireOrThrow("resend-interval", normalized, 1, limits.resendMinInterval());
    rateLimiter.acquireOrThrow(VERIFY_MAIL_BUCKET, normalized, limits.resendPerEmailHour(), hour);
    users
        .findByEmailIgnoreCase(normalized)
        .filter(u -> u.getStatus() == UserStatus.PENDING_EMAIL_VERIFICATION)
        .ifPresent(this::issue);
  }

  private static BusinessException invalid() {
    return new BusinessException(ErrorCode.TOKEN_INVALID);
  }
}
