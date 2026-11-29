package com.englishplatform.notification.internal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.englishplatform.identity.Role;
import com.englishplatform.identity.UserDirectory;
import com.englishplatform.identity.UserStatus;
import com.englishplatform.identity.UserView;
import com.englishplatform.learning.LearningEvents;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LearningNotificationListenerTest {

  private DispatchService dispatchService;
  private UserDirectory userDirectory;
  private LearningNotificationListener listener;

  private final UUID studentId = UUID.randomUUID();
  private final UUID teacherId = UUID.randomUUID();
  private final UUID sessionId = UUID.randomUUID();
  private final UUID assignmentId = UUID.randomUUID();

  @BeforeEach
  void setUp() {
    dispatchService = mock(DispatchService.class);
    userDirectory = mock(UserDirectory.class);
    listener =
        new LearningNotificationListener(dispatchService, userDirectory, "http://localhost:5173");

    UserView student =
        new UserView(
            studentId,
            "student@test.local",
            "Học Viên",
            Role.STUDENT,
            UserStatus.ACTIVE,
            "Asia/Ho_Chi_Minh");
    UserView teacher =
        new UserView(
            teacherId,
            "teacher@test.local",
            "Giáo Viên",
            Role.TEACHER,
            UserStatus.ACTIVE,
            "Asia/Ho_Chi_Minh");

    when(userDirectory.find(studentId)).thenReturn(Optional.of(student));
    when(userDirectory.find(teacherId)).thenReturn(Optional.of(teacher));
  }

  @Test
  void onSessionReportOverdue_notifiesTeacher() {
    listener.on(new LearningEvents.SessionReportOverdue(sessionId, teacherId, Instant.now()));

    verify(dispatchService)
        .notify(
            eq("learning:report-overdue:" + sessionId + ":" + teacherId),
            eq(teacherId),
            any(),
            any(),
            eq("session-report-overdue"),
            anyMap(),
            any());
  }

  @Test
  void onSessionReportSubmitted_notifiesStudent() {
    listener.on(new LearningEvents.SessionReportSubmitted(sessionId, studentId));

    verify(dispatchService)
        .notify(
            eq("learning:report-submitted:" + sessionId),
            eq(studentId),
            any(),
            any(),
            eq("session-report-submitted"),
            anyMap(),
            any());
  }

  @Test
  void onAssignmentSubmitted_notifiesTeacher() {
    listener.on(new LearningEvents.AssignmentSubmitted(assignmentId, studentId, teacherId));

    verify(dispatchService)
        .notify(
            eq("learning:assignment-submitted:" + assignmentId + ":" + teacherId),
            eq(teacherId),
            any(),
            any(),
            eq("assignment-submitted"),
            anyMap(),
            any());
  }

  @Test
  void onAssignmentGraded_notifiesStudent() {
    listener.on(new LearningEvents.AssignmentGraded(assignmentId, studentId, 10));

    verify(dispatchService)
        .notify(
            eq("learning:assignment-graded:" + assignmentId),
            eq(studentId),
            any(),
            any(),
            eq("assignment-graded"),
            anyMap(),
            any());
  }

  // ---- 002 U5 (T117): giao chấm và kết quả hoàn tất

  @Test
  void onEssayGradingRequested_notifiesGrader() {
    UUID attemptId = UUID.randomUUID();
    listener.on(new LearningEvents.EssayGradingRequested(attemptId, teacherId));

    verify(dispatchService)
        .notify(
            eq("attempt:" + attemptId + ":grader:" + teacherId),
            eq(teacherId),
            eq("teacher@test.local"),
            any(),
            eq("essay-grading-requested"),
            anyMap(),
            org.mockito.ArgumentMatchers.argThat(
                inApp -> inApp.link().endsWith("/teacher/grading/" + attemptId)));
  }

  @Test
  void onTestAttemptCompletedWithEssay_notifiesStudentByEmailAndInApp() {
    UUID attemptId = UUID.randomUUID();
    listener.on(new LearningEvents.TestAttemptCompleted(attemptId, studentId, "PLACEMENT", true));

    verify(dispatchService)
        .notify(
            eq("attempt:" + attemptId + ":completed"),
            eq(studentId),
            eq("student@test.local"),
            any(),
            eq("test-result-ready"),
            anyMap(),
            org.mockito.ArgumentMatchers.argThat(
                inApp ->
                    inApp.link().endsWith("/student/attempts/" + attemptId + "/result")
                        && studentId.equals(inApp.aboutStudentId())));
  }

  /**
   * T255: chấm lại làm đổi điểm → báo "kết quả đã cập nhật" (email + trong hệ thống); khóa chống
   * trùng có mốc chấm lại nên không gộp với thông báo hoàn tất lần đầu hay lần cập nhật trước.
   */
  @Test
  void onTestAttemptResultUpdated_notifiesStudentWithDistinctDedupeKey() {
    UUID attemptId = UUID.randomUUID();
    Instant first = Instant.parse("2026-11-29T10:00:00Z");
    Instant second = Instant.parse("2026-11-29T11:00:00Z");
    listener.on(
        new LearningEvents.TestAttemptResultUpdated(attemptId, studentId, "ASSIGNMENT", first));
    listener.on(
        new LearningEvents.TestAttemptResultUpdated(attemptId, studentId, "ASSIGNMENT", second));

    for (Instant at : new Instant[] {first, second}) {
      verify(dispatchService)
          .notify(
              eq("attempt:" + attemptId + ":updated:" + at.toEpochMilli()),
              eq(studentId),
              eq("student@test.local"),
              eq("Kết quả bài kiểm tra của bạn đã được cập nhật"),
              eq("test-result-updated"),
              anyMap(),
              org.mockito.ArgumentMatchers.argThat(
                  inApp ->
                      "TEST_RESULT_UPDATED".equals(inApp.type())
                          && inApp.link().endsWith("/student/attempts/" + attemptId + "/result")
                          && studentId.equals(inApp.aboutStudentId())));
    }
  }

  @Test
  void onTestAttemptResultUpdated_skipsAnonymizedStudent() {
    UUID anonymized = UUID.randomUUID();
    when(userDirectory.find(anonymized))
        .thenReturn(
            Optional.of(
                new UserView(
                    anonymized,
                    "anon@test.local",
                    "Ẩn danh",
                    Role.STUDENT,
                    UserStatus.INACTIVE,
                    "Asia/Ho_Chi_Minh",
                    true)));
    listener.on(
        new LearningEvents.TestAttemptResultUpdated(
            UUID.randomUUID(), anonymized, "PLACEMENT", Instant.now()));

    org.mockito.Mockito.verifyNoInteractions(dispatchService);
  }

  /**
   * Review B3b F10: câu "test thử" chỉ có với lượt PLACEMENT; bài được giao dùng câu trung tính.
   */
  @Test
  void onTestAttemptCompleted_placementWordingOnlyForPlacement() {
    UUID placement = UUID.randomUUID();
    UUID assignment = UUID.randomUUID();
    listener.on(new LearningEvents.TestAttemptCompleted(placement, studentId, "PLACEMENT", true));
    listener.on(new LearningEvents.TestAttemptCompleted(assignment, studentId, "ASSIGNMENT", true));

    verify(dispatchService)
        .notify(
            eq("attempt:" + placement + ":completed"),
            any(),
            any(),
            eq("Kết quả test thử trình độ của bạn đã hoàn tất"),
            eq("test-result-ready"),
            org.mockito.ArgumentMatchers.argThat(m -> Boolean.TRUE.equals(m.get("placement"))),
            any());
    verify(dispatchService)
        .notify(
            eq("attempt:" + assignment + ":completed"),
            any(),
            any(),
            eq("Kết quả bài kiểm tra của bạn đã hoàn tất"),
            eq("test-result-ready"),
            org.mockito.ArgumentMatchers.argThat(m -> Boolean.FALSE.equals(m.get("placement"))),
            any());
  }

  @Test
  void testResultReadyTemplate_mentionsTestThuOnlyForPlacement() {
    var resolver = new org.thymeleaf.templateresolver.ClassLoaderTemplateResolver();
    resolver.setPrefix("templates/email/");
    resolver.setSuffix(".html");
    resolver.setTemplateMode(org.thymeleaf.templatemode.TemplateMode.HTML);
    resolver.setCharacterEncoding("UTF-8");
    var engine = new org.thymeleaf.spring6.SpringTemplateEngine();
    engine.setTemplateResolver(resolver);
    java.util.function.Function<Boolean, String> render =
        placement -> {
          var ctx = new org.thymeleaf.context.Context();
          ctx.setVariable("fullName", "Học Viên");
          ctx.setVariable("link", "http://x/result");
          ctx.setVariable("placement", placement);
          return engine.process("test-result-ready", ctx);
        };
    org.assertj.core.api.Assertions.assertThat(render.apply(true))
        .contains("test thử")
        .contains("chưa phải kiểm tra đầu vào chính thức");
    org.assertj.core.api.Assertions.assertThat(render.apply(false))
        .doesNotContain("test thử")
        .doesNotContain("đầu vào")
        .contains("Phần tự luận trong bài làm của bạn đã được chấm");
  }

  // ---- 002 U8 (T186): giao bài kiểm tra

  @Test
  void onTestAssigned_notifiesStudentWithDueAtInStudentTimezone() {
    UUID id = UUID.randomUUID();
    listener.on(
        new LearningEvents.TestAssigned(
            id, studentId, "Kiểm tra Unit 3", Instant.parse("2026-12-01T11:00:00Z")));

    verify(dispatchService)
        .notify(
            eq("assignment:" + id),
            eq(studentId),
            eq("student@test.local"),
            eq("Bạn được giao bài kiểm tra: Kiểm tra Unit 3"),
            eq("test-assigned"),
            org.mockito.ArgumentMatchers.argThat(
                m ->
                    "18:00, 01/12/2026 (GMT+7)".equals(m.get("dueAt"))
                        && "Kiểm tra Unit 3".equals(m.get("testTitle"))
                        && "http://localhost:5173/student/tests".equals(m.get("link"))),
            org.mockito.ArgumentMatchers.argThat(
                inApp ->
                    "TEST_ASSIGNED".equals(inApp.type())
                        && inApp.link().endsWith("/student/tests")
                        && inApp.body().contains("18:00, 01/12/2026")
                        && studentId.equals(inApp.aboutStudentId())));
  }

  @Test
  void onTestAssigned_withoutDueAt() {
    UUID id = UUID.randomUUID();
    listener.on(new LearningEvents.TestAssigned(id, studentId, "Bài nghe", null));

    verify(dispatchService)
        .notify(
            eq("assignment:" + id),
            eq(studentId),
            any(),
            any(),
            eq("test-assigned"),
            org.mockito.ArgumentMatchers.argThat(m -> m.get("dueAt") == null),
            org.mockito.ArgumentMatchers.argThat(inApp -> !inApp.body().contains("hạn làm")));
  }

  @Test
  void onTestAssigned_unknownStudent_sendsNothing() {
    listener.on(new LearningEvents.TestAssigned(UUID.randomUUID(), UUID.randomUUID(), "X", null));
    org.mockito.Mockito.verifyNoInteractions(dispatchService);
  }

  @Test
  void testAssignedTemplate_showsDueAtOnlyWhenPresent() {
    var engine = templates();
    java.util.function.Function<String, String> render =
        due -> {
          var ctx = new org.thymeleaf.context.Context();
          ctx.setVariable("fullName", "Học Viên");
          ctx.setVariable("testTitle", "Kiểm tra Unit 3");
          ctx.setVariable("dueAt", due);
          ctx.setVariable("link", "http://x/student/tests");
          return engine.process("test-assigned", ctx);
        };
    org.assertj.core.api.Assertions.assertThat(render.apply("18:00, 01/12/2026 (GMT+7)"))
        .contains("Kiểm tra Unit 3")
        .contains("Hạn làm")
        .contains("18:00, 01/12/2026 (GMT+7)")
        .contains("http://x/student/tests");
    org.assertj.core.api.Assertions.assertThat(render.apply(null))
        .doesNotContain("Hạn làm:")
        .contains("không có hạn làm");
  }

  @Test
  void testResultReadyTemplate_assignmentMentionsScore10NotDiagnosis() {
    var ctx = new org.thymeleaf.context.Context();
    ctx.setVariable("fullName", "Học Viên");
    ctx.setVariable("link", "http://x/result");
    ctx.setVariable("placement", false);
    org.assertj.core.api.Assertions.assertThat(templates().process("test-result-ready", ctx))
        .contains("thang 0–10")
        .doesNotContain("chẩn đoán");
  }

  private static org.thymeleaf.spring6.SpringTemplateEngine templates() {
    var resolver = new org.thymeleaf.templateresolver.ClassLoaderTemplateResolver();
    resolver.setPrefix("templates/email/");
    resolver.setSuffix(".html");
    resolver.setTemplateMode(org.thymeleaf.templatemode.TemplateMode.HTML);
    resolver.setCharacterEncoding("UTF-8");
    var engine = new org.thymeleaf.spring6.SpringTemplateEngine();
    engine.setTemplateResolver(resolver);
    return engine;
  }

  @Test
  void onTestAttemptCompletedWithoutEssay_sendsNothing() {
    listener.on(
        new LearningEvents.TestAttemptCompleted(UUID.randomUUID(), studentId, "PLACEMENT", false));

    org.mockito.Mockito.verifyNoInteractions(dispatchService);
  }
}
