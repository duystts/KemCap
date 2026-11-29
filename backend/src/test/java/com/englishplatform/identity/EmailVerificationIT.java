package com.englishplatform.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.support.ApiTestSupport;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Token xác thực email một lần (002 FR-S02, NFR-SEC-06): đúng → {@code ACTIVE} hoặc chờ người giám
 * hộ, dùng lại / sai / hết hạn / bị thay → 410, song song chỉ một bên thắng, chỉ lưu SHA-256.
 */
@RecordApplicationEvents
class EmailVerificationIT extends ApiTestSupport {

  @Autowired ApplicationEvents events;
  @Autowired JdbcTemplate jdbc;

  private int ipCounter;

  private String registerAndGetToken(String email, LocalDate dob) throws Exception {
    String ip = "10.9.0." + (++ipCounter);
    mvc.perform(
            post("/api/v1/auth/register")
                .with(
                    r -> {
                      r.setRemoteAddr(ip);
                      return r;
                    })
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"fullName\":\"Người Mới\",\"email\":\""
                        + email
                        + "\",\"dateOfBirth\":\""
                        + dob
                        + "\",\"password\":\""
                        + PASSWORD
                        + "\",\"acceptedPolicyVersion\":\""
                        + privacy.policyVersion()
                        + "\",\"timezone\":\"Asia/Ho_Chi_Minh\"}"))
        .andExpect(status().isAccepted());
    return latestToken(email);
  }

  private String latestToken(String email) {
    return events.stream(EmailVerificationRequested.class)
        .filter(e -> e.email().equalsIgnoreCase(email))
        .reduce((a, b) -> b)
        .orElseThrow()
        .rawToken();
  }

  private ResultActions verify(String token) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/verify-email")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"token\":\"" + token + "\"}"));
  }

  private ResultActions resend(String email) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/resend-verification")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"" + email + "\"}"));
  }

  private static LocalDate adult() {
    return LocalDate.now().minusYears(20);
  }

  @Test
  void validTokenActivatesAdultOnceThenIsGone() throws Exception {
    String email = uniqueEmail();
    String token = registerAndGetToken(email, adult());

    verify(token).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
    assertThat(users.findByEmailIgnoreCase(email).orElseThrow().getStatus())
        .isEqualTo(UserStatus.ACTIVE);

    verify(token).andExpect(status().isGone()).andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
  }

  @Test
  void underageUserAwaitsGuardianConsentAfterVerification() throws Exception {
    String email = uniqueEmail();
    String token = registerAndGetToken(email, LocalDate.now().minusYears(14));

    verify(token)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("AWAITING_GUARDIAN_CONSENT"));
    assertThat(users.findByEmailIgnoreCase(email).orElseThrow().getStatus())
        .isEqualTo(UserStatus.AWAITING_GUARDIAN_CONSENT);
    assertThat(
            events.stream(GuardianConsentPending.class)
                .filter(
                    e ->
                        e.userId()
                            .equals(users.findByEmailIgnoreCase(email).orElseThrow().getId())))
        .hasSize(1);
  }

  @Test
  void unknownTokenIsGone() throws Exception {
    verify("khong-ton-tai-" + UUID.randomUUID())
        .andExpect(status().isGone())
        .andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
  }

  @Test
  void tokenExpiresAfter24Hours() throws Exception {
    String email = uniqueEmail();
    String token = registerAndGetToken(email, adult());

    clock.advance(Duration.ofHours(24).plusSeconds(1));
    verify(token).andExpect(status().isGone()).andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
    assertThat(users.findByEmailIgnoreCase(email).orElseThrow().getStatus())
        .isEqualTo(UserStatus.PENDING_EMAIL_VERIFICATION);
  }

  @Test
  void resendingRevokesThePreviousLink() throws Exception {
    String email = uniqueEmail();
    String oldToken = registerAndGetToken(email, adult());

    resend(email).andExpect(status().isAccepted());
    String newToken = latestToken(email);
    assertThat(newToken).isNotEqualTo(oldToken);

    verify(oldToken).andExpect(status().isGone());
    verify(newToken).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
  }

  @Test
  void concurrentUseOfOneTokenHasExactlyOneWinner() throws Exception {
    String token = registerAndGetToken(uniqueEmail(), adult());
    CountDownLatch start = new CountDownLatch(1);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      List<Future<Integer>> results = new ArrayList<>();
      for (int i = 0; i < 2; i++) {
        results.add(
            pool.submit(
                () -> {
                  start.await();
                  return verify(token).andReturn().getResponse().getStatus();
                }));
      }
      start.countDown();
      List<Integer> statuses = new ArrayList<>();
      for (Future<Integer> f : results) {
        statuses.add(f.get(30, TimeUnit.SECONDS));
      }
      assertThat(statuses).containsExactlyInAnyOrder(200, 410);
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void resendAlwaysAcceptsButIsRateLimited() throws Exception {
    String unknown = uniqueEmail();
    resend(unknown).andExpect(status().isAccepted());
    resend(unknown)
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("RATE_LIMITED"));

    // đăng ký và gửi lại dùng chung bộ đếm theo email (T250): đăng ký đã tính một lần
    String email = uniqueEmail();
    registerAndGetToken(email, adult());
    clock.advance(Duration.ofSeconds(61));
    for (int i = 0; i < 2; i++) {
      resend(email).andExpect(status().isAccepted());
      clock.advance(Duration.ofSeconds(61));
    }
    resend(email).andExpect(status().isTooManyRequests());
  }

  @Test
  void registerAndResendShareThePerEmailLimit() throws Exception {
    String email = uniqueEmail();
    registerAndGetToken(email, adult());
    clock.advance(Duration.ofSeconds(61));
    resend(email).andExpect(status().isAccepted());
    clock.advance(Duration.ofSeconds(61));
    // lần đăng ký lại cùng email (IP khác) cũng tính vào bộ đếm chung
    registerAndGetToken(email, adult());
    clock.advance(Duration.ofSeconds(61));
    resend(email)
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
    long sent =
        events.stream(EmailVerificationRequested.class)
            .filter(e -> e.email().equalsIgnoreCase(email))
            .count();
    assertThat(sent).isEqualTo(3);
  }

  @Test
  void resendIsRateLimitedPerIpAcrossEmails() throws Exception {
    // mặc định 10 lần/giờ mỗi IP, mỗi lần một email khác nên giới hạn theo email không chạm
    for (int i = 0; i < 10; i++) {
      resendFrom("10.77.0.1", uniqueEmail()).andExpect(status().isAccepted());
    }
    resendFrom("10.77.0.1", uniqueEmail())
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("RATE_LIMITED"))
        .andExpect(header().exists("Retry-After"));
    // IP khác không bị ảnh hưởng
    resendFrom("10.77.0.2", uniqueEmail()).andExpect(status().isAccepted());
  }

  private ResultActions resendFrom(String ip, String email) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/resend-verification")
            .with(
                r -> {
                  r.setRemoteAddr(ip);
                  return r;
                })
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"" + email + "\"}"));
  }

  @Test
  void databaseStoresOnlySha256OfToken() throws Exception {
    String email = uniqueEmail();
    String token = registerAndGetToken(email, adult());
    UUID userId = users.findByEmailIgnoreCase(email).orElseThrow().getId();

    List<String> hashes =
        jdbc.queryForList(
            "select token_hash from auth_token where user_id = ? and type = 'EMAIL_VERIFY'",
            String.class,
            userId);
    String expected =
        HexFormat.of()
            .formatHex(
                MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
    assertThat(hashes).containsExactly(expected);
    assertThat(token.length()).isGreaterThanOrEqualTo(43); // 32 byte base64url = 256 bit
  }
}
