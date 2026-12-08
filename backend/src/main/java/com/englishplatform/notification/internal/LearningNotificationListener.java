package com.englishplatform.notification.internal;

import com.englishplatform.identity.UserDirectory;
import com.englishplatform.identity.UserView;
import com.englishplatform.learning.LearningEvents;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Thông báo phiếu đánh giá và bài tập (T134, FR-019); event do U6 phát. */
@Component
class LearningNotificationListener {

  private final DispatchService dispatchService;
  private final UserDirectory userDirectory;
  private final String frontendUrl;

  LearningNotificationListener(
      DispatchService dispatchService,
      UserDirectory userDirectory,
      @Value("${app.frontend-url}") String frontendUrl) {
    this.dispatchService = dispatchService;
    this.userDirectory = userDirectory;
    this.frontendUrl = frontendUrl;
  }

  @ApplicationModuleListener
  void on(LearningEvents.SessionReportOverdue event) {
    userDirectory
        .find(event.teacherId())
        .ifPresent(
            teacher -> {
              String link = frontendUrl + "/sessions/" + event.sessionId();
              Map<String, Object> model = new HashMap<>();
              model.put("fullName", teacher.fullName());
              model.put("link", link);

              dispatchService.notify(
                  "learning:report-overdue:" + event.sessionId() + ":" + teacher.id(),
                  teacher.id(),
                  teacher.email(),
                  "Nhắc nhở nộp phiếu đánh giá sau buổi học",
                  "session-report-overdue",
                  model,
                  new DispatchService.InApp(
                      "REPORT_OVERDUE",
                      "Nhắc nộp phiếu đánh giá",
                      "Buổi học đã kết thúc hơn 24h nhưng chưa có phiếu nhận xét.",
                      link));
            });
  }

  @ApplicationModuleListener
  void on(LearningEvents.SessionReportSubmitted event) {
    userDirectory
        .find(event.studentId())
        .ifPresent(
            student -> {
              String link = frontendUrl + "/sessions/" + event.sessionId();
              Map<String, Object> model = new HashMap<>();
              model.put("fullName", student.fullName());
              model.put("link", link);

              dispatchService.notify(
                  "learning:report-submitted:" + event.sessionId(),
                  student.id(),
                  student.email(),
                  "Đã có nhận xét cho buổi học vừa qua",
                  "session-report-submitted",
                  model,
                  new DispatchService.InApp(
                      "REPORT_SUBMITTED",
                      "Đã có nhận xét buổi học",
                      "Giáo viên đã gửi nhận xét và đánh giá kỹ năng cho buổi học của bạn.",
                      link));
            });
  }

  @ApplicationModuleListener
  void on(LearningEvents.AssignmentSubmitted event) {
    UserView teacher = userDirectory.find(event.teacherId()).orElse(null);
    UserView student = userDirectory.find(event.studentId()).orElse(null);
    if (teacher == null || student == null) return;

    String link = frontendUrl + "/teacher/students/" + student.id();
    Map<String, Object> model = new HashMap<>();
    model.put("fullName", teacher.fullName());
    model.put("studentName", student.fullName());
    model.put("link", link);

    dispatchService.notify(
        "learning:assignment-submitted:" + event.assignmentId() + ":" + teacher.id(),
        teacher.id(),
        teacher.email(),
        "Học viên " + student.fullName() + " đã nộp bài tập",
        "assignment-submitted",
        model,
        new DispatchService.InApp(
            "ASSIGNMENT_SUBMITTED",
            "Bài tập mới cần chấm",
            "Học viên " + student.fullName() + " vừa nộp bài tập.",
            link,
            student.id()));
  }

  /**
   * Giáo vụ giao chấm tự luận (002 FR-S18, R-16, M-11): báo giáo viên được giao. Không đưa tên
   * người làm vào thông báo; giáo viên xem trong trang chấm.
   */
  @ApplicationModuleListener
  void on(LearningEvents.EssayGradingRequested event) {
    userDirectory
        .find(event.graderId())
        .ifPresent(
            grader -> {
              String link = frontendUrl + "/teacher/grading/" + event.attemptId();
              Map<String, Object> model = new HashMap<>();
              model.put("fullName", grader.fullName());
              model.put("link", link);

              dispatchService.notify(
                  "attempt:" + event.attemptId() + ":grader:" + grader.id(),
                  grader.id(),
                  grader.email(),
                  "Bạn được giao chấm một bài kiểm tra",
                  "essay-grading-requested",
                  model,
                  new DispatchService.InApp(
                      "ESSAY_GRADING_REQUESTED",
                      "Bài cần chấm",
                      "Giáo vụ vừa giao bạn chấm phần tự luận của một bài kiểm tra.",
                      link));
            });
  }

  /**
   * Kết quả hoàn tất sau khi chấm tự luận (002 FR-S18, M-18): email + trong hệ thống cho người làm.
   * Hoàn tất ngay lúc nộp ({@code hadEssay=false}) thì người làm đã thấy kết quả, không gửi.
   */
  @ApplicationModuleListener
  void on(LearningEvents.TestAttemptCompleted event) {
    if (!event.hadEssay()) {
      return;
    }
    userDirectory
        .find(event.studentId())
        .ifPresent(
            student -> {
              String link = frontendUrl + "/student/attempts/" + event.attemptId() + "/result";
              // Câu "test thử … sơ bộ" chỉ đúng với test đầu vào; bài được giao dùng câu trung tính
              boolean placement = "PLACEMENT".equals(event.source());
              Map<String, Object> model = new HashMap<>();
              model.put("fullName", student.fullName());
              model.put("link", link);
              model.put("placement", placement);

              dispatchService.notify(
                  "attempt:" + event.attemptId() + ":completed",
                  student.id(),
                  student.email(),
                  placement
                      ? "Kết quả test thử trình độ của bạn đã hoàn tất"
                      : "Kết quả bài kiểm tra của bạn đã hoàn tất",
                  "test-result-ready",
                  model,
                  new DispatchService.InApp(
                      "TEST_RESULT_READY",
                      "Đã có kết quả bài kiểm tra",
                      "Phần tự luận đã được chấm. Bấm để xem kết quả đầy đủ.",
                      link,
                      student.id()));
            });
  }

  /**
   * Kết quả đã cập nhật sau khi chấm lại lượt đã hoàn tất mà điểm đổi (002 T255, Clarification
   * 2026-11-29): email + trong hệ thống cho người làm. Khóa chống trùng có mốc chấm lại nên không
   * gộp với thông báo hoàn tất hay lần cập nhật trước. Học viên đã ẩn danh thì không gửi.
   */
  @ApplicationModuleListener
  void on(LearningEvents.TestAttemptResultUpdated event) {
    userDirectory
        .find(event.studentId())
        .filter(student -> !student.anonymized())
        .ifPresent(
            student -> {
              String link = frontendUrl + "/student/attempts/" + event.attemptId() + "/result";
              boolean placement = "PLACEMENT".equals(event.source());
              Map<String, Object> model = new HashMap<>();
              model.put("fullName", student.fullName());
              model.put("link", link);
              model.put("placement", placement);

              dispatchService.notify(
                  "attempt:" + event.attemptId() + ":updated:" + event.updatedAt().toEpochMilli(),
                  student.id(),
                  student.email(),
                  placement
                      ? "Kết quả test thử trình độ của bạn đã được cập nhật"
                      : "Kết quả bài kiểm tra của bạn đã được cập nhật",
                  "test-result-updated",
                  model,
                  new DispatchService.InApp(
                      "TEST_RESULT_UPDATED",
                      "Kết quả bài kiểm tra đã được cập nhật",
                      "Phần tự luận vừa được chấm lại và điểm đã thay đổi. Bấm để xem kết quả mới.",
                      link,
                      student.id()));
            });
  }

  /**
   * Bài kiểm tra được giao (002 FR-S25, S-US5.2 AC1): email + trong hệ thống cho học viên, kèm hạn
   * làm theo múi giờ của học viên nếu có. Một thông báo mỗi lần giao.
   */
  @ApplicationModuleListener
  void on(LearningEvents.TestAssigned event) {
    userDirectory
        .find(event.studentId())
        .ifPresent(
            student -> {
              String link = frontendUrl + "/student/tests";
              String due =
                  event.dueAt() == null
                      ? null
                      : NotificationFormat.dateTime(event.dueAt(), student.timezone());
              Map<String, Object> model = new HashMap<>();
              model.put("fullName", student.fullName());
              model.put("testTitle", event.testTitle());
              model.put("dueAt", due);
              model.put("link", link);

              dispatchService.notify(
                  "assignment:" + event.assignmentId(),
                  student.id(),
                  student.email(),
                  "Bạn được giao bài kiểm tra: " + event.testTitle(),
                  "test-assigned",
                  model,
                  new DispatchService.InApp(
                      "TEST_ASSIGNED",
                      "Bài kiểm tra mới",
                      due == null
                          ? "Bạn được giao bài \"" + event.testTitle() + "\"."
                          : "Bạn được giao bài \"" + event.testTitle() + "\", hạn làm " + due + ".",
                      link,
                      student.id()));
            });
  }

  /**
   * Có bản nháp lộ trình từ test đầu vào (003 FR-P09, R-08, OQ-7): email + trong hệ thống cho giáo
   * viên phụ trách (nếu có) và mọi giáo vụ, mỗi người một link theo vai trò. Học viên không được
   * báo (FR-P10). Học viên đã ẩn danh thì không gửi.
   */
  @ApplicationModuleListener
  void on(LearningEvents.PathDraftReady event) {
    UserView student = userDirectory.find(event.studentId()).orElse(null);
    if (student == null || student.anonymized()) {
      return;
    }
    String title =
        "Có bản nháp lộ trình cho "
            + student.fullName()
            + (event.replaced() ? " (đã thay bản cũ)" : "");
    if (event.teacherId() != null) {
      userDirectory
          .find(event.teacherId())
          .ifPresent(
              teacher ->
                  notifyPathDraft(
                      event, teacher, student, title, "/teacher/students/" + student.id()));
    }
    for (UserView admin : userDirectory.findAdmins()) {
      notifyPathDraft(event, admin, student, title, "/admin/students/" + student.id());
    }
  }

  private void notifyPathDraft(
      LearningEvents.PathDraftReady event,
      UserView recipient,
      UserView student,
      String title,
      String profilePath) {
    String link = profilePath + "?tab=path";
    Map<String, Object> model = new HashMap<>();
    model.put("fullName", recipient.fullName());
    model.put("studentName", student.fullName());
    model.put("replaced", event.replaced());
    model.put("link", frontendUrl + link);

    dispatchService.notify(
        "path-draft:" + event.pathId() + ":" + recipient.id(),
        recipient.id(),
        recipient.email(),
        title,
        "path-draft-ready",
        model,
        new DispatchService.InApp(
            "PATH_DRAFT_READY",
            title,
            event.replaced()
                ? "Kết quả test đầu vào mới đã thay bản nháp cũ. Bấm để xem, sửa và duyệt."
                : "Hệ thống đã lập bản nháp từ kết quả test đầu vào. Bấm để xem, sửa và duyệt.",
            link,
            student.id()));
  }

  /**
   * Bản nháp lộ trình được duyệt (003 FR-P14, R-08): email + trong hệ thống cho học viên, link tới
   * trang lộ trình. Học viên đã ẩn danh thì không gửi.
   */
  @ApplicationModuleListener
  void on(LearningEvents.LearningPathApproved event) {
    UserView student = userDirectory.find(event.studentId()).orElse(null);
    if (student == null || student.anonymized()) {
      return;
    }
    String link = "/student/learning-path";
    Map<String, Object> model = new HashMap<>();
    model.put("fullName", student.fullName());
    model.put("link", frontendUrl + link);

    dispatchService.notify(
        "path:" + event.pathId() + ":approved",
        student.id(),
        student.email(),
        "Lộ trình học của bạn đã sẵn sàng",
        "learning-path-approved",
        model,
        new DispatchService.InApp(
            "LEARNING_PATH_APPROVED",
            "Lộ trình học của bạn đã sẵn sàng",
            "Lộ trình học lập từ kết quả test đầu vào của bạn đã được duyệt. Bấm để xem.",
            link,
            student.id()));
  }

  @ApplicationModuleListener
  void on(LearningEvents.AssignmentGraded event) {
    userDirectory
        .find(event.studentId())
        .ifPresent(
            student -> {
              String link = frontendUrl + "/student/progress";
              String score = formatScore(event.score());
              Map<String, Object> model = new HashMap<>();
              model.put("fullName", student.fullName());
              model.put("score", score);
              model.put("link", link);

              dispatchService.notify(
                  "learning:assignment-graded:" + event.assignmentId(),
                  student.id(),
                  student.email(),
                  "Bài tập của bạn đã được chấm điểm (" + score + "/10)",
                  "assignment-graded",
                  model,
                  new DispatchService.InApp(
                      "ASSIGNMENT_GRADED",
                      "Bài tập đã chấm điểm",
                      "Bài tập của bạn đạt " + score + "/10 điểm. Bấm để xem nhận xét.",
                      link));
            });
  }

  /** Điểm bài tập kiểu Việt Nam, dấu phẩy thập phân: 8.5 thành 8,5; 8.0 thành 8 (BUG-TCH-001). */
  static String formatScore(BigDecimal score) {
    return score.stripTrailingZeros().toPlainString().replace('.', ',');
  }
}
