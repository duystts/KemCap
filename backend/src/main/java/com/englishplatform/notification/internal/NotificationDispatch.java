package com.englishplatform.notification.internal;

import com.englishplatform.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Một email cần gửi. {@code dedupe_key} unique chống gửi trùng; lỗi thì thử lại tối đa 3 lần sau
 * lần gửi đầu với backoff 1 → 5 → 15 phút rồi {@code FAILED} (NFR-REL-06). Nội dung và tiêu đề (có
 * thể chứa token một lần và họ tên) bị xóa ngay khi bản ghi kết thúc ở {@code SENT}/{@code FAILED}
 * (NFR-SEC-03); chỉ bản {@code PENDING} giữ nội dung trong cửa sổ thử lại ≤ ~21 phút.
 *
 * <p>T149 (U5 R5): trước mỗi lần gửi, bản ghi được nhận ({@code SENDING}, {@code next_attempt_at} =
 * hạn giữ chỗ) và commit; bản {@code SENDING} không ai gửi lại. App chết giữa lúc gửi thì quá hạn
 * giữ chỗ bản ghi kết thúc {@code FAILED} "không rõ kết quả" — gửi tối đa một lần (NFR-REL-05).
 */
@Entity
@Table(name = "notification_dispatch")
public class NotificationDispatch extends BaseEntity {

  static final String SCRUBBED_BODY = "[đã xóa sau khi xử lý]";

  /** Lỗi ghi cho bản bị bỏ dở giữa lúc gửi: có thể đã gửi hoặc chưa, vận hành cần kiểm tra. */
  static final String OUTCOME_UNKNOWN =
      "Không rõ kết quả: ứng dụng dừng giữa lúc gửi, không gửi lại để tránh trùng";

  static final List<Duration> BACKOFF =
      List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15));

  public enum Status {
    PENDING,
    /** Đã nhận để gửi; {@code next_attempt_at} là hạn giữ chỗ. */
    SENDING,
    SENT,
    FAILED
  }

  @Column(name = "dedupe_key", nullable = false)
  private String dedupeKey;

  @Column(nullable = false)
  private String channel = "EMAIL";

  @Column(nullable = false)
  private String recipient;

  /** Người nhận (null với email gửi trước khi có tài khoản rõ ràng). */
  @Column(name = "user_id")
  private UUID userId;

  /** Học viên được nhắc tới khi người nhận là GV/admin (để xóa nội dung khi ẩn danh hóa). */
  @Column(name = "about_student_id")
  private UUID aboutStudentId;

  @Column(nullable = false)
  private String subject;

  @Column(name = "body_html", nullable = false)
  private String bodyHtml;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private Status status = Status.PENDING;

  @Column(nullable = false)
  private short attempts;

  @Column(name = "next_attempt_at")
  private Instant nextAttemptAt;

  private String error;

  @Column(name = "sent_at")
  private Instant sentAt;

  /** Job gửi lại không ghi đè bản vừa bị ẩn danh hóa (cập nhật hàng loạt tăng version). */
  @Version private long version;

  protected NotificationDispatch() {}

  NotificationDispatch(
      String dedupeKey,
      UUID userId,
      String recipient,
      String subject,
      String bodyHtml,
      Instant now) {
    this.dedupeKey = dedupeKey;
    this.userId = userId;
    this.recipient = recipient;
    this.subject = subject;
    this.bodyHtml = bodyHtml;
    this.nextAttemptAt = now;
  }

  void mentionStudent(UUID studentId) {
    this.aboutStudentId = studentId;
  }

  /** Nhận bản ghi để gửi; gọi trong transaction riêng và commit trước khi gửi. */
  void claim(Instant now, Duration lease) {
    status = Status.SENDING;
    nextAttemptAt = now.plus(lease);
  }

  /**
   * Quá hạn giữ chỗ mà chưa ghi kết quả: không biết đã gửi hay chưa nên dừng hẳn, không gửi lại.
   */
  void abandon() {
    status = Status.FAILED;
    error = OUTCOME_UNKNOWN;
    nextAttemptAt = null;
    scrub();
  }

  void markSent(Instant now) {
    attempts++;
    status = Status.SENT;
    sentAt = now;
    nextAttemptAt = null;
    error = null;
    scrub();
  }

  void markFailed(Instant now, String message) {
    attempts++;
    error = message;
    int retriesDone = attempts - 1;
    if (retriesDone >= BACKOFF.size()) {
      status = Status.FAILED;
      nextAttemptAt = null;
      scrub();
    } else {
      status = Status.PENDING;
      nextAttemptAt = now.plus(BACKOFF.get(retriesDone));
    }
  }

  private void scrub() {
    bodyHtml = SCRUBBED_BODY;
    subject = SCRUBBED_BODY;
  }

  public UUID getUserId() {
    return userId;
  }

  public String getDedupeKey() {
    return dedupeKey;
  }

  public String getRecipient() {
    return recipient;
  }

  public String getSubject() {
    return subject;
  }

  public String getBodyHtml() {
    return bodyHtml;
  }

  public Status getStatus() {
    return status;
  }

  public String getError() {
    return error;
  }

  public short getAttempts() {
    return attempts;
  }

  public Instant getNextAttemptAt() {
    return nextAttemptAt;
  }
}
