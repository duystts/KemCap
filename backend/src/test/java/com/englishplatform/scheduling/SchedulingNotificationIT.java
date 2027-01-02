package com.englishplatform.scheduling;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.identity.Role;
import com.englishplatform.identity.StudentAnonymized;
import com.englishplatform.notification.EmailSender.EmailMessage;
import com.englishplatform.notification.internal.DispatchService;
import com.englishplatform.notification.internal.FakeEmailSender;
import com.englishplatform.notification.internal.NotificationDispatch;
import com.englishplatform.notification.internal.NotificationDispatchRepository;
import com.englishplatform.notification.internal.NotificationRepository;
import com.englishplatform.scheduling.SchedulingEvents.ReminderWindow;
import com.englishplatform.scheduling.SchedulingEvents.SessionReminderDue;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * U5 với U2/U3 thật: thông báo đi đúng người, không trùng (NFR-REL-05), SMTP lỗi không làm hỏng đặt
 * lịch (NFR-REL-06), đổi giáo viên chỉ một thông báo gộp (FR-006), ẩn danh hóa dọn thông báo
 * (FR-031).
 */
class SchedulingNotificationIT extends SchedulingTestSupport {

  @Autowired FakeEmailSender emailSender;
  @Autowired NotificationRepository notifications;
  @Autowired NotificationDispatchRepository dispatches;
  @Autowired ApplicationEventPublisher publisher;
  @Autowired JdbcTemplate jdbc;
  @Autowired DispatchService dispatchService;

  @BeforeEach
  @AfterEach
  void clearOutbox() {
    emailSender.clear();
  }

  @Test
  void bookingSucceedsWhenSmtpIsDownAndEmailIsRetriedLater() throws Exception {
    Setup s = setup(4);
    emailSender.failNext(1000); // SMTP sập

    String body =
        book(s.student(), s.enrollmentId(), at(2, 10, 0))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    UUID sessionId = UUID.fromString(JsonPath.read(body, "$.id"));

    String key = "session:" + sessionId + ":booked:" + s.student().id();
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () ->
                assertThat(dispatches.findByDedupeKey(key))
                    .get()
                    .extracting(NotificationDispatch::getError)
                    .isNotNull());
    assertThat(to(s.student().email())).isEmpty();

    // SMTP hoạt động lại → lượt gửi lại của job gửi được
    emailSender.clear();
    dispatchService.retry(dispatches.findByDedupeKey(key).orElseThrow().getId());
    assertThat(dispatches.findByDedupeKey(key).orElseThrow().getStatus())
        .isEqualTo(NotificationDispatch.Status.SENT);
    assertThat(to(s.student().email())).hasSize(1);
  }

  @Test
  void sameReminderTwiceSendsOneEmailPerPerson() throws Exception {
    Setup s = setup(4);
    UUID sessionId = bookOk(s.student(), s.enrollmentId(), at(1, 9, 0));
    awaitEmails(s.student().email(), 1);
    awaitEmails(s.teacher().email(), 1);
    emailSender.clear();

    SessionReminderDue due =
        new SessionReminderDue(
            sessionId, s.teacher().id(), s.student().id(), at(1, 9, 0), ReminderWindow.H1);
    inTx(() -> publisher.publishEvent(due));
    inTx(() -> publisher.publishEvent(due));

    awaitEmails(s.student().email(), 1);
    awaitEmails(s.teacher().email(), 1);
    Thread.sleep(500);
    assertThat(emailSender.sent())
        .filteredOn(m -> m.subject().startsWith("Nhắc lịch"))
        .extracting(EmailMessage::to)
        .containsExactlyInAnyOrder(s.student().email(), s.teacher().email());
  }

  @Test
  void teacherReassignmentSendsOneAggregatedEmailInsteadOfOnePerCancelledSession()
      throws Exception {
    Setup s = setup(6);
    bookOk(s.student(), s.enrollmentId(), at(2, 10, 0));
    bookOk(s.student(), s.enrollmentId(), at(4, 10, 0));
    TestUser newTeacher = user(Role.TEACHER);
    awaitEmails(s.student().email(), 2);
    awaitEmails(s.teacher().email(), 2);
    emailSender.clear();

    call(
            put("/api/v1/enrollments/" + s.enrollmentId() + "/teacher"),
            s.admin(),
            "{\"teacherId\":\"" + newTeacher.id() + "\",\"reason\":\"GV nghỉ dài hạn\"}")
        .andExpect(status().isOk());

    awaitEmails(s.student().email(), 1);
    awaitEmails(s.teacher().email(), 1);
    awaitEmails(newTeacher.email(), 1);
    Thread.sleep(500);
    List<EmailMessage> toStudent = to(s.student().email());
    assertThat(toStudent).hasSize(1);
    assertThat(toStudent.get(0).subject()).isEqualTo("Đổi giáo viên phụ trách");
    assertThat(toStudent.get(0).html()).contains("Các buổi đã đặt với giáo viên cũ đã được hủy");
    for (TestUser u : List.of(s.student(), s.teacher(), newTeacher)) {
      assertThat(reassignNotices(u.id())).as("in-app %s", u.role()).isEqualTo(1);
      assertThat(reassignDispatches(u.id())).as("dispatch %s", u.role()).isEqualTo(1);
      assertThat(to(u.email())).as("email %s", u.role()).hasSize(1);
    }
  }

  /**
   * T243: đổi giáo viên theo học viên có 2 gói → mỗi người nhận (học viên, GV cũ, GV mới) đúng một
   * thông báo trong hệ thống và một email cho lần đổi này, liệt kê gói và buổi đã hủy; không có
   * email hủy từng buổi.
   */
  @Test
  void studentLevelTeacherChangeSendsExactlyOneNoticePerRecipient() throws Exception {
    Setup s = setup(6);
    UUID second = enroll(s.student().id(), s.teacher().id(), s.admin().id(), 4);
    UUID first1 = bookOk(s.student(), s.enrollmentId(), at(2, 10, 0));
    UUID first2 = bookOk(s.student(), s.enrollmentId(), at(3, 10, 0));
    UUID second1 = bookOk(s.student(), second, at(4, 10, 0));
    TestUser newTeacher = user(Role.TEACHER);
    awaitEmails(s.student().email(), 3);
    awaitEmails(s.teacher().email(), 3);
    emailSender.clear();

    call(
            put("/api/v1/students/" + s.student().id() + "/teacher"),
            s.admin(),
            "{\"teacherId\":\"" + newTeacher.id() + "\",\"reason\":\"GV nghỉ dài hạn\"}")
        .andExpect(status().isOk());

    for (TestUser u : List.of(s.student(), s.teacher(), newTeacher)) {
      await()
          .atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> assertThat(reassignNotices(u.id())).isEqualTo(1));
    }
    awaitEmails(s.student().email(), 1);
    awaitEmails(s.teacher().email(), 1);
    awaitEmails(newTeacher.email(), 1);
    Thread.sleep(800); // chờ thêm: nếu còn listener phát trùng thì lộ ra ở đây

    for (TestUser u : List.of(s.student(), s.teacher(), newTeacher)) {
      assertThat(reassignNotices(u.id())).as("in-app %s", u.role()).isEqualTo(1);
      assertThat(reassignDispatches(u.id())).as("dispatch %s", u.role()).isEqualTo(1);
      assertThat(to(u.email())).as("email %s", u.role()).hasSize(1);
    }
    assertThat(List.of(first1, first2, second1))
        .allMatch(
            id ->
                sessions.findById(id).orElseThrow().getStatus() == SessionStatus.CANCELLED_SYSTEM);
    assertThat(enrollment(s.enrollmentId()).sessionsReserved()).isZero();
    assertThat(enrollment(second).sessionsReserved()).isZero();
    // không có email hủy từng buổi (chỉ xét 3 người nhận của test này để tránh rò async từ test trước)
    Set<String> recipients = Set.of(s.student().email(), s.teacher().email(), newTeacher.email());
    assertThat(emailSender.sent())
        .filteredOn(m -> recipients.contains(m.to()))
        .extracting(EmailMessage::subject)
        .noneMatch(subject -> subject.startsWith("Buổi học lúc"));
    String html = to(s.student().email()).get(0).html();
    assertThat(html).contains("Các buổi đã đặt với giáo viên cũ đã được hủy");
    assertThat(html.split("<li", -1)).hasSizeGreaterThanOrEqualTo(1 + 3 + 2); // 3 buổi + 2 gói
  }

  @Test
  void anonymizationDeletesStudentNotificationsAndMasksRecipient() throws Exception {
    Setup s = setup(4);
    bookOk(s.student(), s.enrollmentId(), at(3, 10, 0));
    awaitEmails(s.student().email(), 1);
    assertThat(notifications.countByUserIdAndReadAtIsNull(s.teacher().id())).isEqualTo(1);

    // phát 2 lần: listener idempotent (F5)
    inTx(() -> publisher.publishEvent(new StudentAnonymized(s.student().id(), UUID.randomUUID())));
    inTx(() -> publisher.publishEvent(new StudentAnonymized(s.student().id(), UUID.randomUUID())));

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () -> {
              assertThat(notifications.countByUserIdAndReadAtIsNull(s.student().id())).isZero();
              // thông báo GV nhắc tới học viên cũng bị xóa
              assertThat(
                      jdbc.queryForObject(
                          "select count(*) from notification where about_student_id = ?",
                          Long.class,
                          s.student().id()))
                  .isZero();
              assertThat(
                      jdbc.queryForObject(
                          "select count(*) from notification_dispatch"
                              + " where user_id = ? and recipient <> 'anonymized'",
                          Long.class,
                          s.student().id()))
                  .isZero();
            });
  }

  /** Email chờ gửi lại cho GV có tên học viên: thôi gửi, xóa nội dung, giữ địa chỉ GV (R3). */
  @Test
  void anonymizationScrubsPendingEmailToTeacherMentioningStudent() throws Exception {
    Setup s = setup(4);
    emailSender.failNext(1000); // SMTP sập, bản ghi còn PENDING kèm nội dung
    UUID sessionId = bookOk(s.student(), s.enrollmentId(), at(3, 10, 0));
    String key = "session:" + sessionId + ":booked:" + s.teacher().id();
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () ->
                assertThat(dispatches.findByDedupeKey(key))
                    .get()
                    .extracting(NotificationDispatch::getError)
                    .isNotNull());
    emailSender.clear();

    inTx(() -> publisher.publishEvent(new StudentAnonymized(s.student().id(), UUID.randomUUID())));

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () -> {
              NotificationDispatch d = dispatches.findByDedupeKey(key).orElseThrow();
              assertThat(d.getStatus()).isEqualTo(NotificationDispatch.Status.FAILED);
              assertThat(d.getSubject()).isEqualTo("[đã xóa sau khi xử lý]");
              assertThat(d.getBodyHtml()).isEqualTo("[đã xóa sau khi xử lý]");
              assertThat(d.getError()).isNull();
              assertThat(d.getNextAttemptAt()).isNull();
              assertThat(d.getRecipient()).isEqualTo(s.teacher().email());
            });
    // GV vẫn nhận email hủy buổi (không nêu tên HV), nhưng email cũ có tên HV không gửi lại
    assertThat(to(s.teacher().email()))
        .extracting(EmailMessage::subject)
        .noneMatch(subject -> subject.startsWith("Xác nhận buổi học"));
  }

  private long reassignNotices(UUID userId) {
    return jdbc.queryForObject(
        "select count(*) from notification where user_id = ? and type = 'TEACHER_REASSIGNED'",
        Long.class,
        userId);
  }

  private long reassignDispatches(UUID userId) {
    return jdbc.queryForObject(
        "select count(*) from notification_dispatch where user_id = ?"
            + " and dedupe_key like '%:teacher-change:%'",
        Long.class, userId);
  }

  private void awaitEmails(String email, int count) {
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> assertThat(to(email)).hasSizeGreaterThanOrEqualTo(count));
  }

  private List<EmailMessage> to(String email) {
    return emailSender.sent().stream().filter(m -> m.to().equals(email)).toList();
  }
}
