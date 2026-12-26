package com.englishplatform.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.identity.internal.InvitationService;
import com.englishplatform.identity.internal.PolicyConsent;
import com.englishplatform.identity.internal.PolicyConsentRepository;
import com.englishplatform.identity.internal.UserAccount;
import com.englishplatform.identity.internal.UserAccountRepository;
import com.englishplatform.shared.ratelimit.RateLimiter;
import com.englishplatform.support.PostgresContainerConfig;
import com.englishplatform.support.TestClockConfig;
import com.englishplatform.support.TestClockConfig.MutableClock;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Luồng xác thực trọng yếu (constitution IV, NFR-SEC-03/04/10): đăng nhập, xoay vòng refresh, đăng
 * xuất, lời mời + đồng ý chính sách, đặt lại mật khẩu, consent gate, chặn tài khoản ngừng kích
 * hoạt, ma trận vai trò tối thiểu cho endpoint identity.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@RecordApplicationEvents
@Import({PostgresContainerConfig.class, TestClockConfig.class})
class AuthFlowIT {

  static final String PASSWORD = "Matkhau123";
  static final String POLICY = "2026-11";

  @Autowired MockMvc mvc;
  @Autowired JwtEncoder jwtEncoder;
  @Autowired UserAccountRepository users;
  @Autowired PolicyConsentRepository consents;
  @Autowired InvitationService invitations;
  @Autowired PasswordEncoder passwordEncoder;
  @Autowired MutableClock clock;
  @Autowired ApplicationEvents events;
  @Autowired RateLimiter rateLimiter;

  @AfterEach
  void resetClock() {
    clock.reset();
  }

  /** 002: đăng nhập có giới hạn tần suất; bộ đếm dùng chung cả context. */
  @BeforeEach
  void clearRateLimits() {
    rateLimiter.clear();
  }

  // ---- 002 U2: tài khoản tự đăng ký chưa ACTIVE (NFR-SEC-04, NFR-SEC-07) ----

  private UserAccount selfAccount(LocalDate dob, boolean verified) {
    UserAccount user =
        UserAccount.selfRegistered(
            email(),
            "Tự đăng ký",
            dob,
            null,
            "Asia/Ho_Chi_Minh",
            passwordEncoder.encode(PASSWORD),
            clock.instant());
    if (verified) {
      user.verifyEmail(dob.isAfter(LocalDate.now().minusYears(16)));
    }
    users.save(user);
    consents.save(new PolicyConsent(user.getId(), POLICY, Instant.now()));
    return user;
  }

  @Test
  void pendingEmailVerificationGets403WithoutAnyToken() throws Exception {
    UserAccount user = selfAccount(LocalDate.of(2000, 1, 1), false);
    MvcResult result =
        login(user.getEmail(), PASSWORD)
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"))
            .andExpect(jsonPath("$.accessToken").doesNotExist())
            .andReturn();
    assertThat(result.getResponse().getHeader("Set-Cookie")).isNull();
    assertThat(result.getResponse().getCookie("refresh_token")).isNull();
  }

  @Test
  void selfSignupAwaitingGuardianGets403GuardianConsentPending() throws Exception {
    UserAccount user = selfAccount(LocalDate.now().minusYears(14), true);
    assertThat(user.getStatus()).isEqualTo(UserStatus.AWAITING_GUARDIAN_CONSENT);
    MvcResult result =
        login(user.getEmail(), PASSWORD)
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("GUARDIAN_CONSENT_PENDING"))
            .andReturn();
    assertThat(result.getResponse().getHeader("Set-Cookie")).isNull();
  }

  @Test
  void wrongPasswordOnPendingAccountGetsTheGeneric401() throws Exception {
    UserAccount pending = selfAccount(LocalDate.of(2000, 1, 1), false);
    UserAccount awaiting = selfAccount(LocalDate.now().minusYears(14), true);
    for (UserAccount u : List.of(pending, awaiting)) {
      login(u.getEmail(), "SaiMatKhau1")
          .andExpect(status().isUnauthorized())
          .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }
  }

  @Test
  void eleventhFailedLoginForSameEmailWithin15MinutesIsRateLimited() throws Exception {
    UserAccount user = activeUser(Role.TEACHER, true);
    for (int i = 0; i < 10; i++) {
      login(user.getEmail(), "SaiMatKhau" + i).andExpect(status().isUnauthorized());
    }
    login(user.getEmail(), "SaiMatKhau10")
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
    // đúng mật khẩu cũng bị chặn cho tới khi cửa sổ trôi: không dò tiếp được mật khẩu
    login(user.getEmail(), PASSWORD).andExpect(status().isTooManyRequests());

    clock.advance(Duration.ofMinutes(15).plusSeconds(1));
    login(user.getEmail(), PASSWORD).andExpect(status().isOk());
  }

  @Test
  void meExposesSignupSource() throws Exception {
    UserAccount admin = activeUser(Role.ADMIN, true);
    String token = accessToken(login(admin.getEmail(), PASSWORD).andReturn());
    mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.signupSource").value("ADMIN"));

    UserAccount self = selfAccount(LocalDate.of(2000, 1, 1), true);
    String selfToken = accessToken(login(self.getEmail(), PASSWORD).andReturn());
    mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + selfToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.signupSource").value("SELF"));
  }

  @Test
  void wrongPasswordIsRejected() throws Exception {
    UserAccount user = activeUser(Role.TEACHER, true);
    login(user.getEmail(), "SaiMatKhau1")
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
  }

  @Test
  void inactiveUserCannotLogin() throws Exception {
    UserAccount user = activeUser(Role.TEACHER, true);
    user.setStatus(UserStatus.INACTIVE);
    users.save(user);
    // BUG-CRS-001: đúng mật khẩu → báo rõ tài khoản bị ngừng, không cấp token
    MvcResult result =
        login(user.getEmail(), PASSWORD)
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("ACCOUNT_DEACTIVATED"))
            .andExpect(
                jsonPath("$.detail")
                    .value(
                        "Tài khoản của bạn đã bị ngừng kích hoạt. Vui lòng liên hệ giáo vụ để"
                            + " được hỗ trợ."))
            .andExpect(jsonPath("$.accessToken").doesNotExist())
            .andReturn();
    assertThat(result.getResponse().getCookie("refresh_token")).isNull();
  }

  @Test
  void wrongPasswordOnDeactivatedAccountGetsTheGeneric401() throws Exception {
    UserAccount user = activeUser(Role.STUDENT, true);
    user.setStatus(UserStatus.INACTIVE);
    users.save(user);
    // không lộ trạng thái tài khoản cho người không biết mật khẩu
    login(user.getEmail(), "SaiMatKhau1")
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    // lần sai vẫn được đếm vào giới hạn đăng nhập như cũ
    for (int i = 0; i < 9; i++) {
      login(user.getEmail(), "SaiMatKhau" + i).andExpect(status().isUnauthorized());
    }
    login(user.getEmail(), PASSWORD)
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
  }

  @Test
  void refreshTokenRotatesAndReuseRevokesAll() throws Exception {
    UserAccount user = activeUser(Role.STUDENT, true);
    Cookie first =
        refreshCookie(login(user.getEmail(), PASSWORD).andExpect(status().isOk()).andReturn());

    MvcResult rotated =
        mvc.perform(post("/api/v1/auth/refresh").cookie(first))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accessToken").isNotEmpty())
            .andReturn();
    Cookie second = refreshCookie(rotated);
    assertThat(second.getValue()).isNotEqualTo(first.getValue());

    // dùng lại token cũ sau cửa sổ ân hạn → 401 và thu hồi luôn token mới
    clock.advance(Duration.ofSeconds(31));
    mvc.perform(post("/api/v1/auth/refresh").cookie(first)).andExpect(status().isUnauthorized());
    mvc.perform(post("/api/v1/auth/refresh").cookie(second)).andExpect(status().isUnauthorized());
  }

  @Test
  void reuseWithinGraceWindowDoesNotLogOutOtherTabs() throws Exception {
    UserAccount user = activeUser(Role.STUDENT, true);
    Cookie first = refreshCookie(login(user.getEmail(), PASSWORD).andReturn());
    Cookie second =
        refreshCookie(
            mvc.perform(post("/api/v1/auth/refresh").cookie(first))
                .andExpect(status().isOk())
                .andReturn());

    // tab khác refresh bằng token vừa xoay: bị từ chối nhưng không thu hồi phiên của tab thắng
    mvc.perform(post("/api/v1/auth/refresh").cookie(first)).andExpect(status().isUnauthorized());
    mvc.perform(post("/api/v1/auth/refresh").cookie(second)).andExpect(status().isOk());
  }

  @Test
  void concurrentRefreshIssuesAtMostOneSession() throws Exception {
    UserAccount user = activeUser(Role.STUDENT, true);
    Cookie cookie = refreshCookie(login(user.getEmail(), PASSWORD).andReturn());
    CountDownLatch start = new CountDownLatch(1);
    ExecutorService pool = Executors.newFixedThreadPool(4);
    try {
      List<Future<Integer>> results = new ArrayList<>();
      for (int i = 0; i < 4; i++) {
        results.add(
            pool.submit(
                () -> {
                  start.await();
                  return mvc.perform(post("/api/v1/auth/refresh").cookie(cookie))
                      .andReturn()
                      .getResponse()
                      .getStatus();
                }));
      }
      start.countDown();
      List<Integer> statuses = new ArrayList<>();
      for (Future<Integer> f : results) {
        statuses.add(f.get(30, TimeUnit.SECONDS));
      }
      assertThat(statuses).containsOnly(200, 401);
      assertThat(statuses.stream().filter(code -> code == 200).count()).isEqualTo(1);
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void refreshCookieHasSecureFlags() throws Exception {
    UserAccount user = activeUser(Role.STUDENT, true);
    String header =
        login(user.getEmail(), PASSWORD).andReturn().getResponse().getHeader("Set-Cookie");
    assertThat(header)
        .startsWith("refresh_token=")
        .contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/v1/auth");
  }

  @Test
  void passwordsAreHashedWithBcryptCost10() {
    UserAccount user = activeUser(Role.TEACHER, true);
    assertThat(users.findById(user.getId()).orElseThrow().getPasswordHash()).startsWith("$2a$10$");
  }

  @Test
  void deactivatedUserLosesAccessImmediately() throws Exception {
    UserAccount user = activeUser(Role.TEACHER, true);
    MvcResult result = login(user.getEmail(), PASSWORD).andReturn();
    String token = accessToken(result);
    Cookie cookie = refreshCookie(result);

    user.setStatus(UserStatus.INACTIVE);
    users.save(user);

    mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    mvc.perform(post("/api/v1/auth/refresh").cookie(cookie)).andExpect(status().isUnauthorized());
  }

  @Test
  void logoutRevokesRefreshToken() throws Exception {
    UserAccount user = activeUser(Role.STUDENT, true);
    Cookie cookie = refreshCookie(login(user.getEmail(), PASSWORD).andReturn());
    mvc.perform(post("/api/v1/auth/logout").cookie(cookie)).andExpect(status().isNoContent());
    mvc.perform(post("/api/v1/auth/refresh").cookie(cookie)).andExpect(status().isUnauthorized());
  }

  @Test
  void expiredAccessTokenReturnsTokenExpired() throws Exception {
    UserAccount user = activeUser(Role.ADMIN, true);
    clock.set(Instant.now().minus(Duration.ofMinutes(20)));
    String token = accessToken(login(user.getEmail(), PASSWORD).andReturn());
    clock.reset();
    mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"));
  }

  /** R11: hạn token tính theo Clock của app — tua clock là token hết hạn. */
  @Test
  void accessTokenExpiresByApplicationClock() throws Exception {
    UserAccount user = activeUser(Role.ADMIN, true);
    String token = accessToken(login(user.getEmail(), PASSWORD).andReturn());
    mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk());

    clock.advance(Duration.ofMinutes(17));
    mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"));
  }

  /** R11: token ký đúng khóa nhưng sai issuer bị từ chối. */
  @Test
  void tokenWithForeignIssuerIsRejected() throws Exception {
    UserAccount user = activeUser(Role.ADMIN, true);
    Instant now = clock.instant();
    JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .issuer("someone-else")
            .subject(user.getId().toString())
            .issuedAt(now)
            .expiresAt(now.plus(Duration.ofMinutes(5)))
            .claim("role", "ADMIN")
            .build();
    String token =
        jwtEncoder
            .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
            .getTokenValue();
    mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
  }

  /** R13 (U5): token hợp lệ chữ ký nhưng không có hạn thì không được dùng mãi mãi. */
  @Test
  void tokenWithoutExpiryIsRejected() throws Exception {
    UserAccount user = activeUser(Role.TEACHER, true);
    JwtClaimsSet noExpiry =
        JwtClaimsSet.builder()
            .issuer(com.englishplatform.shared.security.CurrentUser.JWT_ISSUER)
            .subject(user.getId().toString())
            .claim("role", "TEACHER")
            .build();
    String token =
        jwtEncoder
            .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), noExpiry))
            .getTokenValue();
    mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
  }

  @Test
  void acceptInviteRequiresPolicyConsentThenActivates() throws Exception {
    UserAccount user =
        users.save(
            new UserAccount(
                email(),
                "Học viên mới",
                Role.STUDENT,
                LocalDate.of(2000, 1, 1),
                UserStatus.INVITED));
    invitations.issueInvite(user);
    String token = latestInviteToken(user.getId());

    mvc.perform(
            post("/api/v1/auth/accept-invite")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\",\"password\":\"" + PASSWORD + "\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

    mvc.perform(
            post("/api/v1/auth/accept-invite")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"token\":\""
                        + token
                        + "\",\"password\":\""
                        + PASSWORD
                        + "\",\"acceptedPolicyVersion\":\""
                        + POLICY
                        + "\"}"))
        .andExpect(status().isNoContent());

    assertThat(users.findById(user.getId()).orElseThrow().getStatus()).isEqualTo(UserStatus.ACTIVE);
    assertThat(consents.existsByUserIdAndPolicyVersion(user.getId(), POLICY)).isTrue();
    login(user.getEmail(), PASSWORD).andExpect(status().isOk());

    // token mời chỉ dùng một lần
    mvc.perform(
            post("/api/v1/auth/accept-invite")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"token\":\""
                        + token
                        + "\",\"password\":\""
                        + PASSWORD
                        + "\",\"acceptedPolicyVersion\":\""
                        + POLICY
                        + "\"}"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void inviteExpiresAfter72Hours() throws Exception {
    UserAccount user =
        users.save(
            new UserAccount(
                email(), "Học viên", Role.STUDENT, LocalDate.of(2000, 1, 1), UserStatus.INVITED));
    invitations.issueInvite(user);
    String token = latestInviteToken(user.getId());

    clock.advance(Duration.ofHours(72).plusMinutes(1));
    acceptInvite(token, PASSWORD).andExpect(status().isBadRequest());
    assertThat(users.findById(user.getId()).orElseThrow().getStatus())
        .isEqualTo(UserStatus.INVITED);
  }

  @Test
  void weakOrTooLongPasswordIsRejected() throws Exception {
    UserAccount user =
        users.save(
            new UserAccount(
                email(), "Học viên", Role.STUDENT, LocalDate.of(2000, 1, 1), UserStatus.INVITED));
    invitations.issueInvite(user);
    String token = latestInviteToken(user.getId());

    acceptInvite(token, "chiCoChu")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("password"));
    acceptInvite(token, "a1" + "x".repeat(71))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    // mật khẩu > 72 byte khi đăng nhập: 401 thường, không phải 500
    UserAccount active = activeUser(Role.TEACHER, true);
    login(active.getEmail(), "a1" + "x".repeat(100)).andExpect(status().isUnauthorized());
  }

  @Test
  void passwordResetTokenExpiresAfter30Minutes() throws Exception {
    UserAccount user = activeUser(Role.TEACHER, true);
    mvc.perform(
            post("/api/v1/auth/forgot-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + user.getEmail() + "\"}"))
        .andExpect(status().isAccepted());
    String token =
        events.stream(PasswordResetRequested.class)
            .filter(e -> e.userId().equals(user.getId()))
            .reduce((a, b) -> b)
            .orElseThrow()
            .resetToken();

    clock.advance(Duration.ofMinutes(31));
    mvc.perform(
            post("/api/v1/auth/reset-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\",\"newPassword\":\"MatKhauMoi9\"}"))
        .andExpect(status().isBadRequest());

    clock.reset();
    mvc.perform(
            post("/api/v1/auth/reset-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\",\"newPassword\":\"MatKhauMoi9\"}"))
        .andExpect(status().isNoContent());
    login(user.getEmail(), "MatKhauMoi9").andExpect(status().isOk());
  }

  @Test
  void forgotPasswordAlwaysReturns202() throws Exception {
    mvc.perform(
            post("/api/v1/auth/forgot-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"khong-ton-tai@demo.local\"}"))
        .andExpect(status().isAccepted());
  }

  @Test
  void consentGateBlocksUntilCurrentPolicyAccepted() throws Exception {
    UserAccount user = activeUser(Role.STUDENT, false);
    String token =
        accessToken(login(user.getEmail(), PASSWORD).andExpect(status().isOk()).andReturn());

    mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.consentRequired").value(true))
        .andExpect(jsonPath("$.currentPolicyVersion").value(POLICY));
    mvc.perform(
            patch("/api/v1/me")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"0900000000\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("CONSENT_REQUIRED"));

    mvc.perform(
            post("/api/v1/me/consents")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"policyVersion\":\"" + POLICY + "\"}"))
        .andExpect(status().isNoContent());
    mvc.perform(
            patch("/api/v1/me")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"0900000000\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.consentRequired").value(false));
    // BUG-ADM-002: tự sửa hồ sơ cũng kiểm định dạng số điện thoại; chuỗi rỗng = xóa số
    mvc.perform(
            patch("/api/v1/me")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"abc-invalid-phone\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
        .andExpect(jsonPath("$.errors[0].field").value("phone"));
    mvc.perform(
            patch("/api/v1/me")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.phone").isEmpty());
  }

  @Test
  void policyVersionChangeRequiresNewConsentAndKeepsHistory() throws Exception {
    UserAccount user = activeUser(Role.STUDENT, false);
    consents.save(new PolicyConsent(user.getId(), "2025-01", Instant.now()));
    String token = accessToken(login(user.getEmail(), PASSWORD).andReturn());

    mvc.perform(
            patch("/api/v1/me")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"0900000001\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("CONSENT_REQUIRED"));
    mvc.perform(
            post("/api/v1/me/consents")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"policyVersion\":\"" + POLICY + "\"}"))
        .andExpect(status().isNoContent());

    assertThat(consents.existsByUserIdAndPolicyVersion(user.getId(), "2025-01")).isTrue();
    assertThat(consents.existsByUserIdAndPolicyVersion(user.getId(), POLICY)).isTrue();
  }

  /** Ma trận vai trò tối thiểu cho endpoint identity hiện có (bản đầy đủ: T140). */
  @Test
  void identityEndpointsRequireAuthentication() throws Exception {
    mvc.perform(get("/api/v1/me"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    mvc.perform(patch("/api/v1/me").contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isUnauthorized());
    mvc.perform(
            post("/api/v1/me/consents")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"policyVersion\":\"" + POLICY + "\"}"))
        .andExpect(status().isUnauthorized());
    mvc.perform(get("/api/v1/auth/policy")).andExpect(status().isOk());
  }

  @Test
  void everyRoleCanReadOwnProfile() throws Exception {
    for (Role role : Role.values()) {
      UserAccount user = activeUser(role, true);
      String token = accessToken(login(user.getEmail(), PASSWORD).andReturn());
      mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.id").value(user.getId().toString()))
          .andExpect(jsonPath("$.role").value(role.name()));
    }
  }

  @Test
  void changePasswordRotatesRefreshTokenAndRevokesOtherSessions() throws Exception {
    UserAccount user = activeUser(Role.STUDENT, true);
    MvcResult firstLogin = login(user.getEmail(), PASSWORD).andExpect(status().isOk()).andReturn();
    String token = accessToken(firstLogin);
    Cookie oldCookie = refreshCookie(firstLogin);

    MvcResult changed =
        mvc.perform(
                post("/api/v1/me/change-password")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"currentPassword\":\""
                            + PASSWORD
                            + "\",\"newPassword\":\"MatKhauMoi9\"}"))
            .andExpect(status().isNoContent())
            .andReturn();
    Cookie newCookie = refreshCookie(changed);
    assertThat(newCookie.getValue()).isNotEqualTo(oldCookie.getValue());

    mvc.perform(post("/api/v1/auth/refresh").cookie(oldCookie))
        .andExpect(status().isUnauthorized());
    mvc.perform(post("/api/v1/auth/refresh").cookie(newCookie)).andExpect(status().isOk());

    login(user.getEmail(), PASSWORD).andExpect(status().isUnauthorized());
    login(user.getEmail(), "MatKhauMoi9").andExpect(status().isOk());
  }

  @Test
  void changePasswordValidatesCurrentAndNewPassword() throws Exception {
    UserAccount user = activeUser(Role.TEACHER, true);
    String token = accessToken(login(user.getEmail(), PASSWORD).andReturn());

    mvc.perform(
            post("/api/v1/me/change-password")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"SaiMatKhau1\",\"newPassword\":\"MatKhauMoi9\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
        .andExpect(jsonPath("$.errors[0].field").value("currentPassword"));

    mvc.perform(
            post("/api/v1/me/change-password")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"chiCoChu\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
        .andExpect(jsonPath("$.errors[0].field").value("newPassword"));

    mvc.perform(
            post("/api/v1/me/change-password")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"currentPassword\":\""
                        + PASSWORD
                        + "\",\"newPassword\":\""
                        + PASSWORD
                        + "\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
        .andExpect(jsonPath("$.errors[0].field").value("newPassword"));

    mvc.perform(
            post("/api/v1/me/change-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"a\",\"newPassword\":\"MatKhauMoi9\"}"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void frameworkClientErrorsAreNot500() throws Exception {
    mvc.perform(post("/api/v1/auth/login").contentType(MediaType.TEXT_PLAIN).content("x"))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    mvc.perform(get("/api/v1/auth/login"))
        .andExpect(status().isMethodNotAllowed())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  // ---- helpers ----

  private UserAccount activeUser(Role role, boolean consented) {
    LocalDate dob = role == Role.STUDENT ? LocalDate.of(1998, 5, 5) : null;
    UserAccount user = new UserAccount(email(), "Người dùng thử", role, dob, UserStatus.INVITED);
    user.activate(passwordEncoder.encode(PASSWORD));
    users.save(user);
    if (consented) {
      consents.save(new PolicyConsent(user.getId(), POLICY, Instant.now()));
    }
    return user;
  }

  private String latestInviteToken(UUID userId) {
    return events.stream(UserInvited.class)
        .filter(e -> e.userId().equals(userId))
        .reduce((a, b) -> b)
        .orElseThrow()
        .inviteToken();
  }

  private org.springframework.test.web.servlet.ResultActions acceptInvite(
      String token, String password) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/accept-invite")
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                "{\"token\":\""
                    + token
                    + "\",\"password\":\""
                    + password
                    + "\",\"acceptedPolicyVersion\":\""
                    + POLICY
                    + "\"}"));
  }

  private org.springframework.test.web.servlet.ResultActions login(String email, String password)
      throws Exception {
    return mvc.perform(
        post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
  }

  private static Cookie refreshCookie(MvcResult result) {
    Cookie cookie = result.getResponse().getCookie("refresh_token");
    assertThat(cookie).isNotNull();
    assertThat(cookie.isHttpOnly()).isTrue();
    return cookie;
  }

  private static String accessToken(MvcResult result) throws Exception {
    String body = result.getResponse().getContentAsString();
    return com.jayway.jsonpath.JsonPath.read(body, "$.accessToken");
  }

  private static String email() {
    return "u" + UUID.randomUUID().toString().substring(0, 8) + "@test.local";
  }
}
