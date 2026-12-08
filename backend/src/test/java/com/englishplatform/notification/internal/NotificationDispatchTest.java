package com.englishplatform.notification.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.englishplatform.identity.UserDirectory;
import com.englishplatform.notification.EmailSender;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.IContext;

/**
 * Backoff 1 → 5 → 15 phút sau lần gửi đầu, rồi {@code FAILED} (NFR-REL-06). Cờ {@code essential}
 * của {@link DispatchService#notify} chỉ bỏ điều kiện chờ đồng ý người giám hộ (002 NFR-SEC-10).
 */
class NotificationDispatchTest {

  static final Instant T0 = Instant.parse("2026-11-01T00:00:00Z");

  private final NotificationDispatchRepository dispatches =
      mock(NotificationDispatchRepository.class);
  private final EmailSender sender = mock(EmailSender.class);
  private final UserDirectory userDirectory = mock(UserDirectory.class);
  private final TemplateEngine templates = mock(TemplateEngine.class);
  private final PlatformTransactionManager txManager = mock(PlatformTransactionManager.class);
  private final TransactionStatus txStatus = mock(TransactionStatus.class);
  private final DispatchService service = serviceAt(T0);

  private DispatchService serviceAt(Instant now) {
    return new DispatchService(
        dispatches,
        mock(NotificationRepository.class),
        sender,
        userDirectory,
        templates,
        Clock.fixed(now, ZoneOffset.UTC),
        txManager);
  }

  private final UUID minor = UUID.randomUUID();

  private void minorAwaitingConsent() {
    when(userDirectory.isAwaitingGuardianConsent(minor)).thenReturn(true);
    when(templates.process(anyString(), any(IContext.class))).thenReturn("<p>link</p>");
    when(dispatches.insertIfAbsent(any(), anyString(), anyString(), eq(minor), any(), any(), any()))
        .thenReturn(1);
    when(dispatches.findById(any()))
        .thenAnswer(
            inv ->
                Optional.of(
                    new NotificationDispatch(
                        "k", minor, "tre.em@test.local", "Xác thực email", "<p>link</p>", T0)));
  }

  private void send(String email, boolean essential) {
    service.notify(
        "user:" + minor + ":verify:1",
        minor,
        email,
        "Xác thực email",
        "verify-email",
        Map.of(),
        null,
        essential);
  }

  @Test
  void essentialEmailReachesUserAwaitingGuardianConsent() {
    minorAwaitingConsent();

    send("tre.em@test.local", true);

    verify(sender).send(any());
  }

  @Test
  void legacyOverloadStillBlocksUserAwaitingGuardianConsent() {
    minorAwaitingConsent();

    service.notify(
        "k-legacy", minor, "tre.em@test.local", "Tiêu đề", "verify-email", Map.of(), null);

    verify(sender, never()).send(any());
    verify(dispatches, never())
        .insertIfAbsent(any(), anyString(), anyString(), any(), any(), any(), any());
  }

  @Test
  void essentialStillSkipsAnonymizedAddress() {
    minorAwaitingConsent();

    send("anonymized-" + minor + "@invalid", true);

    verify(sender, never()).send(any());
    verify(dispatches, never())
        .insertIfAbsent(any(), anyString(), anyString(), any(), any(), any(), any());
  }

  @Test
  void essentialStillRespectsDedupeKey() {
    minorAwaitingConsent();
    when(dispatches.existsByDedupeKey("user:" + minor + ":verify:1")).thenReturn(true);

    send("tre.em@test.local", true);

    verify(sender, never()).send(any());
  }

  /**
   * T149: nhận bản ghi (SENDING) trong transaction riêng và commit trước khi gửi; kết quả ghi trong
   * transaction riêng sau khi gửi.
   */
  @Test
  void deliverCommitsClaimBeforeSendingThenRecordsOutcome() {
    when(txManager.getTransaction(any())).thenReturn(txStatus);
    NotificationDispatch d =
        new NotificationDispatch("k", null, "a@test.local", "s", "<p>x</p>", T0);
    UUID id = UUID.randomUUID();
    when(dispatches.findById(id)).thenReturn(Optional.of(d));
    doAnswer(
            inv -> {
              assertThat(d.getStatus()).isEqualTo(NotificationDispatch.Status.SENDING);
              return null;
            })
        .when(sender)
        .send(any());

    service.deliver(id);

    InOrder order = inOrder(txManager, sender);
    order.verify(txManager).getTransaction(any());
    order.verify(txManager).commit(txStatus);
    order.verify(sender).send(any());
    order.verify(txManager).getTransaction(any());
    order.verify(txManager).commit(txStatus);
    assertThat(d.getStatus()).isEqualTo(NotificationDispatch.Status.SENT);
    assertThat(d.getAttempts()).isEqualTo((short) 1);
  }

  /** T149: bản đang được gửi (đã nhận) không bị lượt khác gửi lại. */
  @Test
  void deliverSkipsDispatchAlreadyClaimed() {
    NotificationDispatch d =
        new NotificationDispatch("k", null, "a@test.local", "s", "<p>x</p>", T0);
    d.claim(T0, DispatchService.SEND_LEASE);
    UUID id = UUID.randomUUID();
    when(dispatches.findById(id)).thenReturn(Optional.of(d));

    service.deliver(id);

    verify(sender, never()).send(any());
    assertThat(d.getStatus()).isEqualTo(NotificationDispatch.Status.SENDING);
  }

  /**
   * T149: app chết sau khi nhận bản ghi — quá hạn giữ chỗ thì kết thúc {@code FAILED} với lỗi
   * "không rõ kết quả", không gửi lại (NFR-REL-05 tối đa 1 lần).
   */
  @Test
  void stuckClaimEndsFailedWithUnknownOutcomeWithoutResending() {
    NotificationDispatch d =
        new NotificationDispatch("k", null, "a@test.local", "s", "<p>x</p>", T0);
    d.claim(T0, DispatchService.SEND_LEASE);
    UUID id = UUID.randomUUID();
    when(dispatches.findById(id)).thenReturn(Optional.of(d));

    service.abandonIfStuck(id); // chưa hết hạn giữ chỗ
    assertThat(d.getStatus()).isEqualTo(NotificationDispatch.Status.SENDING);

    serviceAt(T0.plus(DispatchService.SEND_LEASE)).abandonIfStuck(id);

    verify(sender, never()).send(any());
    assertThat(d.getStatus()).isEqualTo(NotificationDispatch.Status.FAILED);
    assertThat(d.getError()).isEqualTo(NotificationDispatch.OUTCOME_UNKNOWN);
    assertThat(d.getNextAttemptAt()).isNull();
    assertThat(d.getBodyHtml()).isEqualTo(NotificationDispatch.SCRUBBED_BODY);
  }

  @Test
  void backsOffThenFailsAfterThreeRetries() {
    NotificationDispatch d =
        new NotificationDispatch("k", null, "a@test.local", "s", "<p>x</p>", T0);

    d.claim(T0, DispatchService.SEND_LEASE);
    assertThat(d.getStatus()).isEqualTo(NotificationDispatch.Status.SENDING);
    assertThat(d.getNextAttemptAt()).isEqualTo(T0.plus(DispatchService.SEND_LEASE));
    d.markFailed(T0, "lỗi 1");
    assertThat(d.getStatus()).isEqualTo(NotificationDispatch.Status.PENDING);
    assertThat(d.getNextAttemptAt()).isEqualTo(T0.plus(Duration.ofMinutes(1)));

    d.claim(T0, DispatchService.SEND_LEASE);
    d.markFailed(T0, "lỗi 2");
    assertThat(d.getNextAttemptAt()).isEqualTo(T0.plus(Duration.ofMinutes(5)));

    d.claim(T0, DispatchService.SEND_LEASE);
    d.markFailed(T0, "lỗi 3");
    assertThat(d.getNextAttemptAt()).isEqualTo(T0.plus(Duration.ofMinutes(15)));
    assertThat(d.getBodyHtml()).isEqualTo("<p>x</p>");

    d.claim(T0, DispatchService.SEND_LEASE);
    d.markFailed(T0, "lỗi 4");
    assertThat(d.getStatus()).isEqualTo(NotificationDispatch.Status.FAILED);
    assertThat(d.getAttempts()).isEqualTo((short) 4);
    assertThat(d.getNextAttemptAt()).isNull();
    assertThat(d.getError()).isEqualTo("lỗi 4");
    assertThat(d.getBodyHtml()).isEqualTo(NotificationDispatch.SCRUBBED_BODY);
    assertThat(d.getSubject()).isEqualTo(NotificationDispatch.SCRUBBED_BODY);
  }

  @Test
  void sentClearsBodyAndSchedule() {
    NotificationDispatch d =
        new NotificationDispatch("k", null, "a@test.local", "s", "<p>token</p>", T0);
    d.claim(T0, DispatchService.SEND_LEASE);
    d.markFailed(T0, "lỗi");
    d.claim(T0, DispatchService.SEND_LEASE);
    d.markSent(T0.plus(Duration.ofMinutes(1)));

    assertThat(d.getStatus()).isEqualTo(NotificationDispatch.Status.SENT);
    assertThat(d.getAttempts()).isEqualTo((short) 2);
    assertThat(d.getNextAttemptAt()).isNull();
    assertThat(d.getError()).isNull();
    assertThat(d.getBodyHtml()).isEqualTo(NotificationDispatch.SCRUBBED_BODY);
    assertThat(d.getSubject()).isEqualTo(NotificationDispatch.SCRUBBED_BODY);
  }
}
