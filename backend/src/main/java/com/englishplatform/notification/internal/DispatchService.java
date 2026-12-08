package com.englishplatform.notification.internal;

import com.englishplatform.identity.UserDirectory;
import com.englishplatform.notification.EmailSender;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

/**
 * Render email Thymeleaf ({@code templates/email/*.html}), ghi {@code notification_dispatch} (bỏ
 * qua nếu {@code dedupe_key} đã có), tạo thông báo trong hệ thống; email chỉ được gửi sau khi
 * transaction ghi commit (T149, U5 R5). Lỗi gửi chỉ ghi lại để {@link RetryDispatchJob} thử tiếp —
 * không làm hỏng nghiệp vụ đã commit.
 *
 * <p>Mỗi lần gửi ({@link #deliver}): transaction 1 nhận bản ghi ({@code SENDING}, giữ chỗ {@link
 * #SEND_LEASE}) và commit; gửi ngoài transaction; transaction 2 ghi {@code SENT} hoặc lịch thử lại.
 * Hai lượt cùng nhận một bản thì {@code @Version} để chỉ một bên thắng. App chết sau khi nhận thì
 * bản ghi nằm ở {@code SENDING}: không gửi lại, quá hạn giữ chỗ thì {@link #abandonIfStuck} chuyển
 * {@code FAILED} — chấp nhận mất tối đa một email thay vì gửi trùng (NFR-REL-05).
 */
@Service
public class DispatchService {

  private static final Logger log = LoggerFactory.getLogger(DispatchService.class);

  private static final String ANONYMIZED_EMAIL_SUFFIX = "@invalid";

  /**
   * Thời gian giữ chỗ một lần gửi; dư nhiều so với timeout SMTP (3 × 10 giây) để lượt gửi chậm vẫn
   * kịp ghi kết quả trước khi bị coi là bỏ dở.
   */
  static final Duration SEND_LEASE = Duration.ofMinutes(10);

  private final NotificationDispatchRepository dispatches;
  private final NotificationRepository notifications;
  private final EmailSender emailSender;
  private final UserDirectory userDirectory;
  private final TemplateEngine templateEngine;
  private final Clock clock;
  private final TransactionTemplate newTransaction;

  DispatchService(
      NotificationDispatchRepository dispatches,
      NotificationRepository notifications,
      EmailSender emailSender,
      UserDirectory userDirectory,
      TemplateEngine templateEngine,
      Clock clock,
      PlatformTransactionManager txManager) {
    this.dispatches = dispatches;
    this.notifications = notifications;
    this.emailSender = emailSender;
    this.userDirectory = userDirectory;
    this.templateEngine = templateEngine;
    this.clock = clock;
    // transaction riêng: gọi từ afterCommit thì không được nhập vào transaction vừa commit
    this.newTransaction = new TransactionTemplate(txManager);
    this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  }

  /**
   * Thông tin thông báo trong hệ thống; {@code null} nếu chỉ gửi email. {@code aboutStudentId}: học
   * viên được nhắc tới khi người nhận là GV/admin (để xóa khi ẩn danh hóa).
   */
  public record InApp(String type, String title, String body, String link, UUID aboutStudentId) {

    public InApp(String type, String title, String body, String link) {
      this(type, title, body, link, null);
    }
  }

  @Transactional
  public void notify(
      String dedupeKey,
      UUID userId,
      String email,
      String subject,
      String templateName,
      Map<String, Object> model,
      InApp inApp) {
    notify(dedupeKey, userId, email, subject, templateName, model, inApp, false);
  }

  /**
   * Như {@link #notify(String, UUID, String, String, String, Map, InApp)}; {@code essential=true}
   * chỉ bỏ điều kiện "chờ đồng ý người giám hộ" — dành riêng cho email xác thực của người tự đăng
   * ký (002 NFR-SEC-10, có test quét mã nguồn giới hạn chỗ dùng). Địa chỉ đã ẩn danh hóa và {@code
   * dedupeKey} vẫn được tôn trọng.
   */
  @Transactional
  public void notify(
      String dedupeKey,
      UUID userId,
      String email,
      String subject,
      String templateName,
      Map<String, Object> model,
      InApp inApp,
      boolean essential) {
    // ẩn danh hóa: địa chỉ đã bị ghi đè (FR-031); trẻ chưa có đồng ý: chưa được liên lạc (FR-030)
    if (email.endsWith(ANONYMIZED_EMAIL_SUFFIX)
        || (!essential && userId != null && userDirectory.isAwaitingGuardianConsent(userId))
        || dispatches.existsByDedupeKey(dedupeKey)) {
      return;
    }
    Context context = new Context();
    context.setVariables(model);
    context.setVariable("subject", subject);
    String html = templateEngine.process("email/" + templateName, context);
    UUID id = UUID.randomUUID();
    if (dispatches.insertIfAbsent(id, dedupeKey, email, userId, subject, html, clock.instant())
        == 0) {
      return; // transaction song song đã ghi cùng khóa
    }
    NotificationDispatch dispatch = dispatches.findById(id).orElseThrow();
    if (inApp != null && inApp.aboutStudentId() != null) {
      dispatch.mentionStudent(inApp.aboutStudentId());
    }
    if (inApp != null && userId != null) {
      notifications.save(
          new Notification(
              userId,
              inApp.type(),
              inApp.title(),
              inApp.body(),
              inApp.link(),
              inApp.aboutStudentId()));
    }
    sendAfterCommit(id);
  }

  /** Gửi sau khi transaction hiện tại commit; rollback thì không gửi gì. */
  private void sendAfterCommit(UUID dispatchId) {
    if (!TransactionSynchronizationManager.isSynchronizationActive()) {
      deliver(dispatchId); // gọi ngoài transaction (test đơn vị): dòng đã ghi, gửi luôn
      return;
    }
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCommit() {
            try {
              deliver(dispatchId);
            } catch (RuntimeException e) {
              // bản ghi vẫn PENDING hoặc SENDING — job gửi lại hoặc dọn sẽ xử lý
              log.warn("Gửi email {} sau commit lỗi: {}", dispatchId, e.getClass().getSimpleName());
            }
          }
        });
  }

  /** Gửi lại một bản PENDING đã tới hạn — dùng bởi {@link RetryDispatchJob}. */
  public void retry(UUID dispatchId) {
    deliver(dispatchId);
  }

  /**
   * Gửi một bản {@code PENDING} (job đã lọc theo hạn thử lại): nhận và commit, gửi, rồi ghi kết quả
   * — mỗi bước một transaction riêng nên một bản xung đột version (vừa bị ẩn danh hóa hoặc lượt
   * khác đã nhận) chỉ hỏng chính nó. Bản đang {@code SENDING} hoặc đã kết thúc thì bỏ qua.
   */
  void deliver(UUID dispatchId) {
    NotificationDispatch claimed;
    try {
      claimed = newTransaction.execute(s -> claim(dispatchId));
    } catch (OptimisticLockingFailureException e) {
      log.info("Bỏ qua email {} vì lượt khác vừa nhận hoặc vừa thay đổi", dispatchId);
      return;
    }
    if (claimed == null) {
      return;
    }
    EmailSender.EmailMessage message =
        new EmailSender.EmailMessage(
            claimed.getRecipient(), claimed.getSubject(), claimed.getBodyHtml());
    String failure = null;
    try {
      emailSender.send(message);
    } catch (RuntimeException e) {
      // không log message: lỗi SMTP thường nhắc địa chỉ người nhận (NFR-PRIV-02)
      log.warn("Gửi email {} lỗi: {}", claimed.getDedupeKey(), e.getClass().getSimpleName());
      failure = e.getMessage();
    }
    String error = failure;
    newTransaction.executeWithoutResult(s -> recordOutcome(dispatchId, error));
  }

  private NotificationDispatch claim(UUID dispatchId) {
    return dispatches
        .findById(dispatchId)
        .filter(d -> d.getStatus() == NotificationDispatch.Status.PENDING)
        .map(
            d -> {
              d.claim(clock.instant(), SEND_LEASE);
              dispatches.flush(); // xung đột version lộ ra ở đây, trước khi gửi
              return d;
            })
        .orElse(null);
  }

  /** Chỉ ghi khi bản ghi vẫn do lượt này giữ; bị ẩn danh hóa giữa chừng thì giữ nguyên. */
  private void recordOutcome(UUID dispatchId, String error) {
    dispatches
        .findById(dispatchId)
        .filter(d -> d.getStatus() == NotificationDispatch.Status.SENDING)
        .ifPresent(
            d -> {
              if (error == null) {
                d.markSent(clock.instant());
              } else {
                d.markFailed(clock.instant(), error);
              }
            });
  }

  /**
   * Bản {@code SENDING} quá hạn giữ chỗ: app đã chết giữa lúc gửi, không biết email đã đi chưa —
   * kết thúc {@code FAILED} "không rõ kết quả", không gửi lại.
   */
  @Transactional
  public void abandonIfStuck(UUID dispatchId) {
    dispatches
        .findById(dispatchId)
        .filter(d -> d.getStatus() == NotificationDispatch.Status.SENDING)
        .filter(d -> d.getNextAttemptAt() != null && !d.getNextAttemptAt().isAfter(clock.instant()))
        .ifPresent(
            d -> {
              log.warn("Email {} bỏ dở giữa lúc gửi, kết thúc không rõ kết quả", d.getDedupeKey());
              d.abandon();
            });
  }
}
