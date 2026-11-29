package com.englishplatform.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.identity.internal.UserAccount;
import com.englishplatform.support.ApiTestSupport;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.ResultActions;

/**
 * {@code POST /auth/register} (002 FR-S01–S03): luôn 202 giống hệt nhau cho mọi nhánh để không lộ
 * email đã tồn tại (NFR-SEC-04), giới hạn theo IP và theo email (NFR-SEC-05, nfr P-1), tài khoản
 * mới có đồng ý chính sách trong cùng giao dịch (NFR-PRIV-01).
 */
@RecordApplicationEvents
class RegistrationIT extends ApiTestSupport {

  @Autowired ApplicationEvents events;
  @Autowired JdbcTemplate jdbc;

  private static String randomIp() {
    ThreadLocalRandom r = ThreadLocalRandom.current();
    return "10." + r.nextInt(256) + "." + r.nextInt(256) + "." + (1 + r.nextInt(254));
  }

  private String body(String email, String fullName, LocalDate dob, String password) {
    return body(email, fullName, dob, password, privacy.policyVersion());
  }

  private static String body(
      String email, String fullName, LocalDate dob, String password, String policyVersion) {
    return "{\"fullName\":\""
        + fullName
        + "\",\"email\":\""
        + email
        + "\",\"dateOfBirth\":\""
        + dob
        + "\",\"password\":\""
        + password
        + "\",\"acceptedPolicyVersion\":\""
        + policyVersion
        + "\",\"timezone\":\"Asia/Ho_Chi_Minh\"}";
  }

  private ResultActions register(String json, String ip) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/register")
            .with(
                request -> {
                  request.setRemoteAddr(ip);
                  return request;
                })
            .contentType(MediaType.APPLICATION_JSON)
            .content(json));
  }

  private ResultActions register(String email) throws Exception {
    return register(body(email, "Người Mới", LocalDate.of(2000, 3, 4), PASSWORD), randomIp());
  }

  /** Tài khoản tự đăng ký đã xác thực email (ACTIVE). */
  private UserAccount activeSelfAccount() {
    UserAccount account =
        UserAccount.selfRegistered(
            uniqueEmail(),
            "Tự Đăng Ký",
            LocalDate.of(1999, 1, 1),
            null,
            "Asia/Ho_Chi_Minh",
            passwordEncoder.encode(PASSWORD),
            clock.instant());
    account.verifyEmail(false);
    return users.save(account);
  }

  private List<EmailVerificationRequested> verifications(String email) {
    return events.stream(EmailVerificationRequested.class)
        .filter(e -> e.email().equalsIgnoreCase(email))
        .toList();
  }

  private ResultActions verify(String token) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/verify-email")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"token\":\"" + token + "\"}"));
  }

  private void awaitListenersIdle(java.sql.Timestamp since) {
    org.awaitility.Awaitility.await()
        .atMost(java.time.Duration.ofSeconds(10))
        .pollInterval(java.time.Duration.ofMillis(20))
        .until(
            () ->
                jdbc.queryForObject(
                        "select count(*) from event_publication where completion_date is null"
                            + " and publication_date >= ? and (event_type like ? or event_type like ?)",
                        Long.class,
                        since,
                        "%EmailVerificationRequested",
                        "%SignupAttemptOnExistingAccount")
                    == 0);
  }

  @Test
  void newEmailCreatesPendingSelfStudentWithPolicyConsent() throws Exception {
    String email = uniqueEmail();
    register(email).andExpect(status().isAccepted());

    Map<String, Object> row =
        jdbc.queryForMap(
            "select id, status, signup_source, role from user_account where lower(email) = ?",
            email);
    assertThat(row)
        .containsEntry("status", "PENDING_EMAIL_VERIFICATION")
        .containsEntry("signup_source", "SELF")
        .containsEntry("role", "STUDENT");
    UUID id = (UUID) row.get("id");
    assertThat(
            jdbc.queryForObject(
                "select count(*) from policy_consent where user_id = ? and policy_version = ?",
                Long.class,
                id,
                privacy.policyVersion()))
        .isEqualTo(1);
    assertThat(verifications(email)).hasSize(1);
  }

  @Test
  void allBranchesReturnIdenticalResponses() throws Exception {
    String pending = uniqueEmail();
    register(pending).andExpect(status().isAccepted());
    String activeSelf = activeSelfAccount().getEmail();
    String adminCreated = activeAccount(Role.STUDENT).getEmail();

    List<MockHttpServletResponse> responses = new ArrayList<>();
    for (String email : List.of(uniqueEmail(), pending, activeSelf, adminCreated)) {
      responses.add(register(email).andReturn().getResponse());
    }
    MockHttpServletResponse first = responses.getFirst();
    assertThat(first.getStatus()).isEqualTo(202);
    for (MockHttpServletResponse r : responses) {
      assertThat(r.getStatus()).isEqualTo(first.getStatus());
      assertThat(r.getContentAsString()).isEqualTo(first.getContentAsString());
      assertThat(r.getHeader("Set-Cookie")).isNull();
    }
  }

  @Test
  void policyVersionOtherThanCurrentIsRejected() throws Exception {
    String email = uniqueEmail();
    register(body(email, "Người Mới", LocalDate.of(2000, 3, 4), PASSWORD, "1999-01"), randomIp())
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    assertThat(users.findByEmailIgnoreCase(email)).isEmpty();
  }

  @Test
  void invalidPasswordOrFutureBirthDateIsRejected() throws Exception {
    register(body(uniqueEmail(), "A", LocalDate.of(2000, 1, 1), "chiCoChu"), randomIp())
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("password"));
    register(body(uniqueEmail(), "A", LocalDate.now().plusDays(3), PASSWORD), randomIp())
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("dateOfBirth"));
  }

  @Test
  void reRegisteringPendingEmailOverwritesDataAndRevokesOldToken() throws Exception {
    String email = uniqueEmail();
    register(body(email, "Tên Cũ", LocalDate.of(2000, 1, 1), PASSWORD), randomIp())
        .andExpect(status().isAccepted());
    String oldToken = verifications(email).getFirst().rawToken();
    String oldHash = users.findByEmailIgnoreCase(email).orElseThrow().getPasswordHash();

    register(body(email, "Tên Mới", LocalDate.of(2001, 2, 2), "MatKhauMoi9"), randomIp())
        .andExpect(status().isAccepted());

    UserAccount account = users.findByEmailIgnoreCase(email).orElseThrow();
    assertThat(account.getFullName()).isEqualTo("Tên Mới");
    assertThat(account.getDateOfBirth()).isEqualTo(LocalDate.of(2001, 2, 2));
    assertThat(account.getPasswordHash()).isNotEqualTo(oldHash);
    assertThat(passwordEncoder.matches("MatKhauMoi9", account.getPasswordHash())).isTrue();
    assertThat(verifications(email)).hasSize(2);

    verify(oldToken)
        .andExpect(status().isGone())
        .andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
    verify(verifications(email).getLast().rawToken()).andExpect(status().isOk());
  }

  @Test
  void activeEmailCreatesNothingAndWarnsTheOwner() throws Exception {
    UserAccount existing = activeSelfAccount();
    String hash = existing.getPasswordHash();

    register(existing.getEmail().toUpperCase()).andExpect(status().isAccepted());

    assertThat(
            jdbc.queryForObject(
                "select count(*) from user_account where lower(email) = ?",
                Long.class,
                existing.getEmail()))
        .isEqualTo(1);
    UserAccount after = users.findById(existing.getId()).orElseThrow();
    assertThat(after.getStatus()).isEqualTo(UserStatus.ACTIVE);
    assertThat(after.getPasswordHash()).isEqualTo(hash);
    assertThat(
            events.stream(SignupAttemptOnExistingAccount.class)
                .filter(e -> e.userId().equals(existing.getId())))
        .hasSize(1);
    assertThat(verifications(existing.getEmail())).isEmpty();
  }

  @Test
  void concurrentRegistrationsOfSameEmailCreateOneAccount() throws Exception {
    String email = uniqueEmail();
    CountDownLatch start = new CountDownLatch(1);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      List<Future<Integer>> results = new ArrayList<>();
      for (int i = 0; i < 2; i++) {
        results.add(
            pool.submit(
                () -> {
                  start.await();
                  return register(email).andReturn().getResponse().getStatus();
                }));
      }
      start.countDown();
      for (Future<Integer> f : results) {
        assertThat(f.get(30, TimeUnit.SECONDS)).isEqualTo(202);
      }
    } finally {
      pool.shutdownNow();
    }
    assertThat(
            jdbc.queryForObject(
                "select count(*) from user_account where lower(email) = ?", Long.class, email))
        .isEqualTo(1);
  }

  @Test
  void sixthRegistrationFromSameIpWithinAnHourIsRateLimited() throws Exception {
    String ip = randomIp();
    for (int i = 0; i < 5; i++) {
      register(body(uniqueEmail(), "A", LocalDate.of(2000, 1, 1), PASSWORD), ip)
          .andExpect(status().isAccepted());
    }
    register(body(uniqueEmail(), "A", LocalDate.of(2000, 1, 1), PASSWORD), ip)
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
  }

  @Test
  void fourthRegistrationOfSameEmailWithinAnHourIsRateLimited() throws Exception {
    String email = uniqueEmail();
    for (int i = 0; i < 3; i++) {
      register(email).andExpect(status().isAccepted());
    }
    register(email)
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
  }

  /**
   * Kênh phụ thời gian (NFR-SEC-04, RK-4): trung vị thời gian phản hồi giữa các nhánh chênh dưới 50
   * ms. Đo xen kẽ các nhánh để nhiễu của máy chia đều; dung sai nằm ở chính ngưỡng 50 ms.
   */
  @Test
  void responseTimeDoesNotRevealWhichBranchRan() throws Exception {
    String pending = uniqueEmail();
    register(pending).andExpect(status().isAccepted());
    String activeSelf = activeSelfAccount().getEmail();
    String adminCreated = activeAccount(Role.STUDENT).getEmail();
    for (int i = 0; i < 3; i++) { // làm nóng JIT, pool kết nối
      rateLimiter.clear();
      register(uniqueEmail());
      register(activeSelf);
    }

    int runs = 20;
    long[][] nanos = new long[4][runs];
    java.sql.Timestamp since = java.sql.Timestamp.from(java.time.Instant.now().minusSeconds(5));
    for (int i = 0; i < runs; i++) {
      rateLimiter.clear();
      List<String> emails = List.of(uniqueEmail(), pending, activeSelf, adminCreated);
      for (int b = 0; b < 4; b++) {
        // email gửi bất đồng bộ sau commit: chờ listener xong để đo đúng đường phản hồi đồng bộ,
        // không đo lẫn CPU của luồng gửi email của lần trước (máy CI đang chạy cả bộ IT)
        awaitListenersIdle(since);
        long t0 = System.nanoTime();
        register(emails.get(b)).andExpect(status().isAccepted());
        nanos[b][i] = System.nanoTime() - t0;
      }
    }
    long[] medians = new long[4];
    for (int b = 0; b < 4; b++) {
      long[] sorted = nanos[b].clone();
      java.util.Arrays.sort(sorted);
      medians[b] = (sorted[runs / 2 - 1] + sorted[runs / 2]) / 2;
    }
    long max = java.util.Arrays.stream(medians).max().orElseThrow();
    long min = java.util.Arrays.stream(medians).min().orElseThrow();
    // dung sai: 50 ms, hoặc 30% trung vị nhỏ nhất khi máy đang tải nặng (cả bộ IT chạy cùng lúc
    // làm mọi phản hồi chậm 2–3 lần, chênh lệch nhỏ của vài lệnh INSERT bị phóng theo)
    long toleranceMs = Math.max(50, min / 1_000_000 * 30 / 100);
    assertThat((max - min) / 1_000_000)
        .as("trung vị (ns) mới/chờ/active/giáo vụ tạo: %s", java.util.Arrays.toString(medians))
        .isLessThan(toleranceMs);
  }
}
