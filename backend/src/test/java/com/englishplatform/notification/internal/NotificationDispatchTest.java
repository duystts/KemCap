package com.englishplatform.notification.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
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
  private final DispatchService service =
      new DispatchService(
          dispatches,
          mock(NotificationRepository.class),
          sender,
          userDirectory,
          templates,
          Clock.fixed(T0, ZoneOffset.UTC));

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

  @Test
  void backsOffThenFailsAfterThreeRetries() {
    NotificationDispatch d =
        new NotificationDispatch("k", null, "a@test.local", "s", "<p>x</p>", T0);

    d.markFailed(T0, "lỗi 1");
    assertThat(d.getStatus()).isEqualTo(NotificationDispatch.Status.PENDING);
    assertThat(d.getNextAttemptAt()).isEqualTo(T0.plus(Duration.ofMinutes(1)));

    d.markFailed(T0, "lỗi 2");
    assertThat(d.getNextAttemptAt()).isEqualTo(T0.plus(Duration.ofMinutes(5)));

    d.markFailed(T0, "lỗi 3");
    assertThat(d.getNextAttemptAt()).isEqualTo(T0.plus(Duration.ofMinutes(15)));
    assertThat(d.getBodyHtml()).isEqualTo("<p>x</p>");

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
    d.markFailed(T0, "lỗi");
    d.markSent(T0.plus(Duration.ofMinutes(1)));

    assertThat(d.getStatus()).isEqualTo(NotificationDispatch.Status.SENT);
    assertThat(d.getAttempts()).isEqualTo((short) 2);
    assertThat(d.getNextAttemptAt()).isNull();
    assertThat(d.getError()).isNull();
    assertThat(d.getBodyHtml()).isEqualTo(NotificationDispatch.SCRUBBED_BODY);
    assertThat(d.getSubject()).isEqualTo(NotificationDispatch.SCRUBBED_BODY);
  }
}
