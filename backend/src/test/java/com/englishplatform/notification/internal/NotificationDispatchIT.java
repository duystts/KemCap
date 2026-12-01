package com.englishplatform.notification.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.englishplatform.identity.PasswordResetRequested;
import com.englishplatform.identity.Role;
import com.englishplatform.identity.StudentAnonymized;
import com.englishplatform.identity.UserStatus;
import com.englishplatform.identity.internal.PasswordResetService;
import com.englishplatform.identity.internal.UserAccount;
import com.englishplatform.identity.internal.UserAccountRepository;
import com.englishplatform.support.PostgresContainerConfig;
import com.englishplatform.support.TestClockConfig;
import com.englishplatform.support.TestClockConfig.MutableClock;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Gửi email tin cậy (NFR-REL-06): thử lại theo backoff, chống gửi trùng; và không để token thô nằm
 * lại trong DB sau khi xử lý (NFR-SEC-03).
 */
@SpringBootTest
@ActiveProfiles("test")
@RecordApplicationEvents
@Import({PostgresContainerConfig.class, TestClockConfig.class})
class NotificationDispatchIT {

  @Autowired DispatchService dispatchService;
  @Autowired RetryDispatchJob retryJob;
  @Autowired NotificationDispatchRepository dispatches;
  @Autowired FakeEmailSender emailSender;
  @Autowired PasswordResetService passwordResets;
  @Autowired UserAccountRepository users;
  @Autowired PasswordEncoder passwordEncoder;
  @Autowired JdbcTemplate jdbc;
  @Autowired MutableClock clock;
  @Autowired ApplicationEvents events;
  @Autowired ApplicationEventPublisher publisher;
  @Autowired PlatformTransactionManager txManager;
  @Autowired DataSource dataSource;

  @BeforeEach
  void clearOutbox() {
    emailSender.clear();
  }

  @AfterEach
  void resetClock() {
    clock.reset();
    emailSender.clear();
  }

  @Test
  void retriesWithBackoffThenFails() {
    String key = "test:" + UUID.randomUUID();
    emailSender.failNext(4);
    notify(key);
    assertThat(dispatch(key).getAttempts()).isEqualTo((short) 1);

    for (Duration wait : NotificationDispatch.BACKOFF) {
      // chưa tới giờ thử lại → job bỏ qua
      clock.advance(wait.minusSeconds(1));
      retryJob.run();
      short before = dispatch(key).getAttempts();
      clock.advance(Duration.ofSeconds(1));
      retryJob.run();
      assertThat(dispatch(key).getAttempts()).isEqualTo((short) (before + 1));
    }

    NotificationDispatch failed = dispatch(key);
    assertThat(failed.getStatus()).isEqualTo(NotificationDispatch.Status.FAILED);
    assertThat(failed.getAttempts()).isEqualTo((short) 4);
    assertThat(failed.getBodyHtml()).isEqualTo(NotificationDispatch.SCRUBBED_BODY);
    assertThat(emailSender.sent()).isEmpty();
  }

  @Test
  void retrySucceedsAfterTransientFailure() {
    String key = "test:" + UUID.randomUUID();
    emailSender.failNext(1);
    notify(key);
    assertThat(dispatch(key).getStatus()).isEqualTo(NotificationDispatch.Status.PENDING);

    clock.advance(Duration.ofMinutes(1));
    retryJob.run();

    assertThat(dispatch(key).getStatus()).isEqualTo(NotificationDispatch.Status.SENT);
    assertThat(emailSender.sent()).hasSize(1);
  }

  @Test
  void sameDedupeKeyIsSentOnce() {
    String key = "test:" + UUID.randomUUID();
    notify(key);
    notify(key);

    assertThat(
            jdbc.queryForObject(
                "select count(*) from notification_dispatch where dedupe_key = ?", Long.class, key))
        .isEqualTo(1L);
    assertThat(emailSender.sent()).hasSize(1);
  }

  @Test
  void rawResetTokenIsNotKeptInDatabase() {
    UserAccount user =
        new UserAccount(
            "r" + UUID.randomUUID().toString().substring(0, 8) + "@test.local",
            "Người dùng thử",
            Role.TEACHER,
            null,
            UserStatus.INVITED);
    user.activate(passwordEncoder.encode("Matkhau123"));
    users.save(user);

    passwordResets.requestReset(user.getEmail());
    PasswordResetRequested event =
        events.stream(PasswordResetRequested.class)
            .filter(e -> e.userId().equals(user.getId()))
            .findFirst()
            .orElseThrow();
    String key = "user:" + user.getId() + ":reset:" + event.tokenId();
    String like = "%" + event.resetToken() + "%";

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () -> {
              assertThat(dispatches.findByDedupeKey(key))
                  .get()
                  .extracting(NotificationDispatch::getStatus)
                  .isEqualTo(NotificationDispatch.Status.SENT);
              assertThat(
                      jdbc.queryForObject(
                          "select count(*) from event_publication where serialized_event like ?",
                          Long.class,
                          like))
                  .isZero();
            });
    assertThat(emailSender.sent())
        .anySatisfy(m -> assertThat(m.html()).contains(event.resetToken()));
    assertThat(
            jdbc.queryForObject(
                "select count(*) from notification_dispatch"
                    + " where body_html like ? or dedupe_key like ?",
                Long.class,
                like,
                like))
        .isZero();
  }

  /**
   * T149: email chỉ rời ứng dụng khi dòng dispatch đã commit — đọc từ một kết nối khác đúng lúc gửi
   * thấy bản ghi ở trạng thái SENDING; còn trong transaction ghi thì chưa gửi gì.
   */
  @Test
  void emailLeavesOnlyAfterDispatchRowIsCommitted() {
    String key = "test:" + UUID.randomUUID();
    List<String> statusAtSend = new CopyOnWriteArrayList<>();
    emailSender.onSend(m -> statusAtSend.add(committedStatus(key)));

    new TransactionTemplate(txManager)
        .executeWithoutResult(
            s -> {
              notify(key);
              assertThat(emailSender.sent()).isEmpty();
            });

    assertThat(statusAtSend).containsExactly("SENDING");
    assertThat(dispatch(key).getStatus()).isEqualTo(NotificationDispatch.Status.SENT);
    assertThat(emailSender.sent()).hasSize(1);
  }

  /** T149: transaction ghi dispatch bị rollback thì không email nào được gửi. */
  @Test
  void rolledBackDispatchSendsNothing() {
    String key = "test:" + UUID.randomUUID();

    new TransactionTemplate(txManager)
        .executeWithoutResult(
            s -> {
              notify(key);
              s.setRollbackOnly();
            });

    assertThat(emailSender.sent()).isEmpty();
    assertThat(dispatches.findByDedupeKey(key)).isEmpty();
  }

  /**
   * T149: app chết sau khi đã nhận bản ghi (SENDING đã commit) và có thể đã gửi, trước khi ghi
   * SENT. Event phát lại và job gửi lại đều không gửi lần hai; quá hạn giữ chỗ thì kết thúc FAILED
   * "không rõ kết quả" để vận hành kiểm tra (NFR-REL-05: tối đa 1 lần).
   */
  @Test
  void dispatchClaimedBeforeCrashIsNotResent() {
    String key = "test:" + UUID.randomUUID();
    emailSender.failNext(1);
    notify(key);
    clock.advance(Duration.ofMinutes(1));
    // trạng thái để lại khi app chết giữa lúc gửi lại: đã nhận, chưa ghi kết quả
    jdbc.update(
        "update notification_dispatch set status = 'SENDING', attempts = 2, next_attempt_at = ?"
            + " where dedupe_key = ?",
        Timestamp.from(clock.instant().plus(DispatchService.SEND_LEASE)),
        key);
    emailSender.clear();

    notify(key); // event phát lại sau khi khởi động lại
    retryJob.run();
    assertThat(emailSender.sent()).isEmpty();
    assertThat(dispatch(key).getStatus()).isEqualTo(NotificationDispatch.Status.SENDING);

    clock.advance(DispatchService.SEND_LEASE);
    retryJob.run();
    NotificationDispatch abandoned = dispatch(key);
    assertThat(abandoned.getStatus()).isEqualTo(NotificationDispatch.Status.FAILED);
    assertThat(abandoned.getError()).isEqualTo(NotificationDispatch.OUTCOME_UNKNOWN);
    assertThat(abandoned.getBodyHtml()).isEqualTo(NotificationDispatch.SCRUBBED_BODY);

    clock.advance(Duration.ofHours(1));
    retryJob.run();
    assertThat(emailSender.sent()).isEmpty();
  }

  /** Đọc trạng thái bằng kết nối riêng (không dùng transaction đang gắn với luồng). */
  private String committedStatus(String key) {
    try (Connection c = dataSource.getConnection();
        PreparedStatement ps =
            c.prepareStatement("select status from notification_dispatch where dedupe_key = ?")) {
      ps.setString(1, key);
      try (ResultSet rs = ps.executeQuery()) {
        return rs.next() ? rs.getString(1) : "NONE";
      }
    } catch (SQLException e) {
      throw new IllegalStateException(e);
    }
  }

  /** FR-031 (review U5 R2): email mời/đặt lại mật khẩu cũng bị che sau ẩn danh hóa. */
  @Test
  void anonymizationMasksIdentityEmailsOfStudent() {
    UserAccount student =
        new UserAccount(
            "s" + UUID.randomUUID().toString().substring(0, 8) + "@test.local",
            "Học viên thử",
            Role.STUDENT,
            java.time.LocalDate.of(2000, 1, 1),
            UserStatus.INVITED);
    student.activate(passwordEncoder.encode("Matkhau123"));
    users.save(student);
    emailSender.failNext(1); // để lại một lỗi SMTP có thể chứa email trong cột error
    passwordResets.requestReset(student.getEmail());
    await().atMost(Duration.ofSeconds(10)).until(() -> countByRecipient(student.getEmail()) == 1L);

    new TransactionTemplate(txManager)
        .executeWithoutResult(
            s -> publisher.publishEvent(new StudentAnonymized(student.getId(), UUID.randomUUID())));

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> assertThat(countByRecipient(student.getEmail())).isZero());
    assertThat(
            jdbc.queryForObject(
                "select count(*) from notification_dispatch where user_id = ?"
                    + " and (recipient <> 'anonymized' or error is not null or status = 'PENDING')",
                Long.class,
                student.getId()))
        .isZero();
  }

  private long countByRecipient(String email) {
    return jdbc.queryForObject(
        "select count(*) from notification_dispatch where recipient = ?", Long.class, email);
  }

  private void notify(String key) {
    dispatchService.notify(
        key,
        null,
        "a@test.local",
        "Thử",
        "reset-password",
        Map.of("link", "http://localhost/reset"),
        null);
  }

  private NotificationDispatch dispatch(String key) {
    return dispatches.findByDedupeKey(key).orElseThrow();
  }
}
