package com.englishplatform.identity.internal.web;

import com.englishplatform.identity.Role;
import com.englishplatform.identity.UserStatus;
import com.englishplatform.identity.internal.AuthService;
import com.englishplatform.identity.internal.ConsentService;
import com.englishplatform.identity.internal.EmailVerificationService;
import com.englishplatform.identity.internal.InvitationService;
import com.englishplatform.identity.internal.PasswordResetService;
import com.englishplatform.identity.internal.RegistrationService;
import com.englishplatform.shared.ratelimit.RateLimitProperties;
import com.englishplatform.shared.ratelimit.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** {@code /api/v1/auth/*} — contracts/rest-api.md nhóm identity. */
@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

  static final String REFRESH_COOKIE = "refresh_token";
  static final String COOKIE_PATH = "/api/v1/auth";

  private final AuthService authService;
  private final InvitationService invitationService;
  private final PasswordResetService passwordResetService;
  private final ConsentService consentService;
  private final RegistrationService registrationService;
  private final EmailVerificationService emailVerificationService;
  private final RateLimiter rateLimiter;
  private final RateLimitProperties limits;

  AuthController(
      AuthService authService,
      InvitationService invitationService,
      PasswordResetService passwordResetService,
      ConsentService consentService,
      RegistrationService registrationService,
      EmailVerificationService emailVerificationService,
      RateLimiter rateLimiter,
      RateLimitProperties limits) {
    this.authService = authService;
    this.invitationService = invitationService;
    this.passwordResetService = passwordResetService;
    this.consentService = consentService;
    this.registrationService = registrationService;
    this.emailVerificationService = emailVerificationService;
    this.rateLimiter = rateLimiter;
    this.limits = limits;
  }

  record PolicyResponse(String currentPolicyVersion) {}

  /** Public: trang chấp nhận lời mời cần phiên bản chính sách hiện hành trước khi đăng nhập. */
  @GetMapping("/policy")
  PolicyResponse policy() {
    return new PolicyResponse(consentService.currentPolicyVersion());
  }

  record LoginRequest(
      @NotBlank @Size(max = 254) String email, @NotBlank @Size(max = 200) String password) {}

  record UserSummary(UUID id, String email, String fullName, Role role, String timezone) {}

  record TokenResponse(String accessToken, UserSummary user) {}

  record AcceptInviteRequest(
      @NotBlank @Size(max = 200) String token,
      @NotBlank @Size(max = 200) String password,
      @Size(max = 50) String acceptedPolicyVersion) {}

  record ForgotPasswordRequest(@Size(max = 254) String email) {}

  record ResetPasswordRequest(
      @NotBlank @Size(max = 200) String token, @NotBlank @Size(max = 200) String newPassword) {}

  record RegisterRequest(
      @NotBlank @Size(max = 150) String fullName,
      @NotBlank @Email @Size(max = 254) String email,
      @NotNull LocalDate dateOfBirth,
      @NotBlank @Size(max = 200) String password,
      @Size(max = 20)
          @Pattern(
              regexp = "^$|^(0|\\+84)\\d{9,10}$",
              message = "Số điện thoại gồm 10–11 chữ số, bắt đầu bằng 0 hoặc +84")
          String phone,
      @NotBlank @Size(max = 50) String acceptedPolicyVersion,
      @Size(max = 50) String timezone) {}

  record VerifyEmailRequest(@NotBlank @Size(max = 200) String token) {}

  record VerifyEmailResponse(UserStatus status) {}

  record ResendVerificationRequest(@NotBlank @Email @Size(max = 254) String email) {}

  /**
   * IP lấy từ {@code getRemoteAddr()}; chạy sau reverse proxy thì bật {@code
   * server.forward-headers-strategy: framework} để có IP thật (002 R-05).
   */
  @PostMapping("/login")
  TokenResponse login(
      @Valid @RequestBody LoginRequest request,
      HttpServletRequest http,
      HttpServletResponse response) {
    return respond(
        authService.login(request.email(), request.password(), http.getRemoteAddr()), response);
  }

  /** 002: luôn 202, thân rỗng, ở mọi nhánh (NFR-SEC-04). */
  @PostMapping("/register")
  @ResponseStatus(HttpStatus.ACCEPTED)
  void register(@Valid @RequestBody RegisterRequest r, HttpServletRequest http) {
    registrationService.register(
        new RegistrationService.RegisterCommand(
            r.fullName(),
            r.email(),
            r.dateOfBirth(),
            r.password(),
            r.phone(),
            r.acceptedPolicyVersion(),
            r.timezone()),
        http.getRemoteAddr());
  }

  /** 002: 410 {@code TOKEN_INVALID} khi link hết hạn, đã dùng, bị thay hoặc sai. */
  @PostMapping("/verify-email")
  VerifyEmailResponse verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
    return new VerifyEmailResponse(emailVerificationService.verify(request.token()));
  }

  /** 002: luôn 202; giới hạn tần suất theo IP và theo email. */
  @PostMapping("/resend-verification")
  @ResponseStatus(HttpStatus.ACCEPTED)
  void resendVerification(
      @Valid @RequestBody ResendVerificationRequest request, HttpServletRequest http) {
    emailVerificationService.resend(request.email(), http.getRemoteAddr());
  }

  @PostMapping("/refresh")
  TokenResponse refresh(
      @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken,
      HttpServletResponse response) {
    return respond(authService.refresh(refreshToken), response);
  }

  @PostMapping("/logout")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void logout(
      @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken,
      HttpServletResponse response) {
    authService.logout(refreshToken);
    setRefreshCookie(response, "", Duration.ZERO);
  }

  @PostMapping("/accept-invite")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void acceptInvite(@Valid @RequestBody AcceptInviteRequest request) {
    invitationService.acceptInvite(
        request.token(), request.password(), request.acceptedPolicyVersion());
  }

  /**
   * Luôn 202 để không lộ email có tồn tại hay không (NFR-SEC-10). Giới hạn tần suất theo email đã
   * chuẩn hóa, kiểm trước khi tra DB nên email không tồn tại cũng bị đếm (002 NFR-SEC-05, R-05):
   * cách nhau ít nhất {@code forgot-min-interval} và tối đa {@code forgot-per-email-hour} lần/giờ.
   */
  @PostMapping("/forgot-password")
  @ResponseStatus(HttpStatus.ACCEPTED)
  void forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
    String email = request.email() == null ? "" : request.email().trim().toLowerCase(Locale.ROOT);
    if (!email.isEmpty()) {
      rateLimiter.acquireOrThrow("forgot-interval", email, 1, limits.forgotMinInterval());
      rateLimiter.acquireOrThrow(
          "forgot-email", email, limits.forgotPerEmailHour(), Duration.ofHours(1));
    }
    passwordResetService.requestReset(request.email());
  }

  @PostMapping("/reset-password")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
    passwordResetService.resetPassword(request.token(), request.newPassword());
  }

  private TokenResponse respond(AuthService.Session session, HttpServletResponse response) {
    setRefreshCookie(response, session.refreshToken(), authService.refreshTokenLifetime());
    var u = session.user();
    return new TokenResponse(
        session.accessToken(),
        new UserSummary(u.getId(), u.getEmail(), u.getFullName(), u.getRole(), u.getTimezone()));
  }

  private static void setRefreshCookie(
      HttpServletResponse response, String value, Duration maxAge) {
    ResponseCookie cookie =
        ResponseCookie.from(REFRESH_COOKIE, value)
            .httpOnly(true)
            .secure(true)
            .sameSite("Strict")
            .path(COOKIE_PATH)
            .maxAge(maxAge)
            .build();
    response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
  }
}
