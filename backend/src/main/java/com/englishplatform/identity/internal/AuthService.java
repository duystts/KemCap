package com.englishplatform.identity.internal;

import com.englishplatform.identity.SignupSource;
import com.englishplatform.identity.UserStatus;
import com.englishplatform.shared.ratelimit.RateLimitProperties;
import com.englishplatform.shared.ratelimit.RateLimiter;
import com.englishplatform.shared.security.SecurityProperties;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Đăng nhập, xoay vòng refresh token, đăng xuất. Refresh token 32 byte ngẫu nhiên, lưu SHA-256, hạn
 * 7 ngày; dùng lại token cũ thì thu hồi mọi refresh token của người dùng (NFR-SEC-04). Token vừa
 * xoay trong {@link #REUSE_GRACE} (nhiều tab refresh cùng lúc) chỉ trả 401, không thu hồi.
 */
@Service
public class AuthService {

  static final Duration REUSE_GRACE = Duration.ofSeconds(30);

  /** BCrypt giới hạn 72 byte. */
  static final int MAX_PASSWORD_BYTES = 72;

  /** Cửa sổ giới hạn đăng nhập (002 R-05). */
  static final Duration LOGIN_WINDOW = Duration.ofMinutes(15);

  private final UserAccountRepository users;
  private final AuthTokenRepository tokens;
  private final PasswordEncoder passwordEncoder;
  private final AccessTokenIssuer accessTokens;
  private final SecurityProperties properties;
  private final RateLimiter rateLimiter;
  private final RateLimitProperties limits;
  private final Clock clock;

  /** So khớp giả khi không có hash thật, để thời gian phản hồi không lộ email tồn tại. */
  private final String dummyHash;

  AuthService(
      UserAccountRepository users,
      AuthTokenRepository tokens,
      PasswordEncoder passwordEncoder,
      AccessTokenIssuer accessTokens,
      SecurityProperties properties,
      RateLimiter rateLimiter,
      RateLimitProperties limits,
      Clock clock) {
    this.users = users;
    this.tokens = tokens;
    this.passwordEncoder = passwordEncoder;
    this.accessTokens = accessTokens;
    this.properties = properties;
    this.rateLimiter = rateLimiter;
    this.limits = limits;
    this.clock = clock;
    this.dummyHash = passwordEncoder.encode(TokenHasher.newToken());
  }

  public record Session(String accessToken, String refreshToken, UserAccount user) {}

  /**
   * Đăng nhập (002 NFR-SEC-07): giới hạn theo IP trước mọi truy vấn; email đã sai mật khẩu quá
   * {@code login-failed-per-email-15m} lần thì 429 kể cả khi lần này đúng (không dò tiếp được). Chỉ
   * sau khi mật khẩu đúng mới xét trạng thái chờ để trả 403; không cấp token cho tài khoản không
   * {@code ACTIVE}.
   */
  @Transactional
  public Session login(String email, String password, String ip) {
    rateLimiter.acquireOrThrow(
        "login-ip", ip == null ? "" : ip, limits.loginPerIp15m(), LOGIN_WINDOW);
    String normalized = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    Duration blocked =
        rateLimiter.retryAfter(
            "login-failed-email", normalized, limits.loginFailedPerEmail15m(), LOGIN_WINDOW);
    if (blocked.isPositive()) {
      throw new BusinessException(ErrorCode.RATE_LIMITED)
          .withDetail("retryAfterSeconds", blocked.toSeconds());
    }
    Optional<UserAccount> found = users.findByEmailIgnoreCase(normalized);
    String hash = found.map(UserAccount::getPasswordHash).orElse(null);
    // luôn chạy BCrypt đúng một lần, kể cả khi email không tồn tại (NFR-SEC-10)
    boolean matches = passwordEncoder.matches(candidate(password), hash != null ? hash : dummyHash);
    if (found.isEmpty() || hash == null || !matches) {
      rateLimiter.tryAcquire(
          "login-failed-email", normalized, limits.loginFailedPerEmail15m(), LOGIN_WINDOW);
      throw invalidCredentials();
    }
    UserAccount user = found.get();
    if (user.getStatus() == UserStatus.PENDING_EMAIL_VERIFICATION) {
      throw new BusinessException(ErrorCode.EMAIL_NOT_VERIFIED);
    }
    if (user.getStatus() == UserStatus.AWAITING_GUARDIAN_CONSENT
        && user.getSignupSource() == SignupSource.SELF) {
      throw new BusinessException(ErrorCode.GUARDIAN_CONSENT_PENDING);
    }
    // BUG-CRS-001: chỉ người đã đúng mật khẩu mới biết tài khoản bị giáo vụ ngừng kích hoạt
    if (user.getStatus() == UserStatus.INACTIVE && !user.isAnonymized()) {
      throw new BusinessException(ErrorCode.ACCOUNT_DEACTIVATED);
    }
    if (!user.isActive()) {
      throw invalidCredentials();
    }
    // 0 dòng: hồ sơ vừa bị ẩn danh hóa sau lúc đọc ở trên, không tạo phiên mới
    if (users.recordLogin(user.getId(), clock.instant()) == 0) {
      throw invalidCredentials();
    }
    return newSession(user);
  }

  private static BusinessException invalidCredentials() {
    return new BusinessException(ErrorCode.UNAUTHENTICATED, "Email hoặc mật khẩu không đúng");
  }

  @Transactional(noRollbackFor = BusinessException.class)
  public Session refresh(String refreshToken) {
    if (refreshToken == null || refreshToken.isBlank()) {
      throw new BusinessException(ErrorCode.UNAUTHENTICATED);
    }
    Instant now = clock.instant();
    AuthToken token =
        tokens
            .findByTokenHashAndType(TokenHasher.hash(refreshToken), AuthToken.Type.REFRESH)
            .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED));
    if (token.getUsedAt() != null) {
      // refresh token bị dùng lại sau cửa sổ ân hạn: coi như lộ, thu hồi toàn bộ
      if (!token.getUsedAt().isAfter(now.minus(REUSE_GRACE))) {
        tokens.revokeAll(token.getUserId(), AuthToken.Type.REFRESH, now);
      }
      throw new BusinessException(ErrorCode.UNAUTHENTICATED);
    }
    if (!token.isUsable(now)) {
      throw new BusinessException(ErrorCode.UNAUTHENTICATED);
    }
    UserAccount user =
        users
            .findById(token.getUserId())
            .filter(UserAccount::isActive)
            .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED));
    // update có điều kiện: hai request đồng thời cùng token chỉ một bên nhận phiên mới
    if (tokens.markUsedIfUnused(token.getId(), now) != 1) {
      throw new BusinessException(ErrorCode.UNAUTHENTICATED);
    }
    return newSession(user);
  }

  @Transactional
  public void logout(String refreshToken) {
    if (refreshToken == null || refreshToken.isBlank()) {
      return;
    }
    tokens
        .findByTokenHashAndType(TokenHasher.hash(refreshToken), AuthToken.Type.REFRESH)
        .filter(t -> t.getUsedAt() == null)
        .ifPresent(t -> t.markUsed(clock.instant()));
  }

  /** Thu hồi mọi refresh token (khi ngừng kích hoạt / ẩn danh hóa). */
  @Transactional
  public void revokeAll(UUID userId) {
    tokens.revokeAll(userId, AuthToken.Type.REFRESH, clock.instant());
  }

  /**
   * Đổi mật khẩu khi đang đăng nhập: xác thực mật khẩu hiện tại (sai trả 400 {@code
   * VALIDATION_FAILED} để không làm mất phiên ở web client), kiểm chính sách mật khẩu mới, thu hồi
   * mọi refresh token cũ rồi cấp lại một refresh token mới cho thiết bị hiện tại.
   */
  @Transactional
  public String changePassword(UUID userId, String currentPassword, String newPassword) {
    UserAccount user =
        users
            .findById(userId)
            .filter(UserAccount::isActive)
            .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED));
    if (user.getPasswordHash() == null
        || !passwordEncoder.matches(candidate(currentPassword), user.getPasswordHash())) {
      throw BusinessException.validation("currentPassword", "Mật khẩu hiện tại không đúng");
    }
    PasswordPolicy.check("newPassword", newPassword);
    if (passwordEncoder.matches(candidate(newPassword), user.getPasswordHash())) {
      throw BusinessException.validation("newPassword", "Mật khẩu mới phải khác mật khẩu hiện tại");
    }
    user.changePassword(passwordEncoder.encode(newPassword));
    Instant now = clock.instant();
    tokens.revokeAll(user.getId(), AuthToken.Type.REFRESH, now);
    String refresh = TokenHasher.newToken();
    tokens.save(
        new AuthToken(
            user.getId(),
            AuthToken.Type.REFRESH,
            TokenHasher.hash(refresh),
            now.plus(refreshTokenLifetime())));
    return refresh;
  }

  public Duration refreshTokenLifetime() {
    return Duration.ofDays(properties.refreshTokenDays());
  }

  /** Mật khẩu quá 72 byte không thể khớp; vẫn so khớp chuỗi rỗng để giữ thời gian như nhau. */
  private static String candidate(String password) {
    if (password == null || password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
      return "";
    }
    return password;
  }

  private Session newSession(UserAccount user) {
    String refresh = TokenHasher.newToken();
    tokens.save(
        new AuthToken(
            user.getId(),
            AuthToken.Type.REFRESH,
            TokenHasher.hash(refresh),
            clock.instant().plus(refreshTokenLifetime())));
    return new Session(accessTokens.issue(user), refresh, user);
  }
}
