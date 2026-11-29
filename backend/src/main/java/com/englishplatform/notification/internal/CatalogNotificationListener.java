package com.englishplatform.notification.internal;

import com.englishplatform.catalog.CatalogEvents.ConsultationRequested;
import com.englishplatform.catalog.CatalogEvents.EnrollmentActivated;
import com.englishplatform.catalog.CatalogEvents.EnrollmentRenewalDue;
import com.englishplatform.catalog.CatalogEvents.ReassignedEnrollment;
import com.englishplatform.catalog.CatalogEvents.RenewalReason;
import com.englishplatform.catalog.CatalogEvents.SelfEnrollmentCancelled;
import com.englishplatform.catalog.CatalogEvents.SelfEnrollmentCreated;
import com.englishplatform.identity.UserDirectory;
import com.englishplatform.identity.UserView;
import com.englishplatform.scheduling.SchedulingEvents.ReassignmentSessionsCancelled;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Thông báo đổi giáo viên, kích hoạt gói và nhắc gia hạn (T133, FR-006, FR-026); 002: yêu cầu tư
 * vấn, tự đăng ký và tự hủy ghi danh (FR-S21–S23, NFR-REL-07).
 */
@Component
class CatalogNotificationListener {

  private final DispatchService dispatchService;
  private final UserDirectory userDirectory;
  private final String frontendUrl;
  private final String paymentInstructions;

  CatalogNotificationListener(
      DispatchService dispatchService,
      UserDirectory userDirectory,
      @Value("${app.frontend-url}") String frontendUrl,
      @Value("${app.enrollment.payment-instructions:}") String paymentInstructions) {
    this.dispatchService = dispatchService;
    this.userDirectory = userDirectory;
    this.frontendUrl = frontendUrl;
    this.paymentInstructions = paymentInstructions;
  }

  /** FR-S21: mọi giáo vụ nhận email + thông báo trong hệ thống; mỗi yêu cầu một lần mỗi người. */
  @ApplicationModuleListener
  void on(ConsultationRequested event) {
    UserView student = userDirectory.find(event.studentId()).orElse(null);
    if (student == null) {
      return;
    }
    String link = "/admin/consultations";
    for (UserView admin : userDirectory.findAdmins()) {
      Map<String, Object> model = new HashMap<>();
      model.put("fullName", admin.fullName());
      model.put("studentName", student.fullName());
      model.put("link", frontendUrl + link);
      dispatchService.notify(
          "consultation:" + event.requestId() + ":new:" + admin.id(),
          admin.id(),
          admin.email(),
          "Yêu cầu tư vấn mới từ " + student.fullName(),
          "consultation-new",
          model,
          new DispatchService.InApp(
              "CONSULTATION_REQUESTED",
              "Yêu cầu tư vấn mới",
              student.fullName() + " vừa gửi yêu cầu tư vấn.",
              link,
              student.id()));
    }
  }

  /**
   * FR-S22: mọi giáo vụ được báo (kèm nhắc phân công khi học viên chưa có giáo viên); học viên nhận
   * hướng dẫn thanh toán thủ công qua email và trong hệ thống.
   */
  @ApplicationModuleListener
  void on(SelfEnrollmentCreated event) {
    UserView student = userDirectory.find(event.studentId()).orElse(null);
    if (student == null) {
      return;
    }
    String key = "enrollment:" + event.enrollmentId() + ":self-created:";
    // trang "Gói học" mở được cho cả học viên tiềm năng lẫn đang học (review U7 F4)
    String studentLink = "/student/packages";
    Map<String, Object> studentModel = new HashMap<>();
    studentModel.put("forStudent", true);
    studentModel.put("fullName", student.fullName());
    studentModel.put("packageName", event.packageName());
    studentModel.put("paymentInstructions", paymentInstructions);
    studentModel.put("link", frontendUrl + studentLink);
    dispatchService.notify(
        key + student.id(),
        student.id(),
        student.email(),
        "Đăng ký gói học thành công, chờ thanh toán",
        "self-enrollment-new",
        studentModel,
        new DispatchService.InApp(
            "SELF_ENROLLMENT_CREATED",
            "Gói học chờ thanh toán",
            "Bạn đã đăng ký " + event.packageName() + ". " + paymentInstructions,
            studentLink));

    String adminLink = "/admin/enrollments/" + event.enrollmentId();
    boolean teacherMissing = event.teacherId() == null;
    for (UserView admin : userDirectory.findAdmins()) {
      Map<String, Object> model = new HashMap<>();
      model.put("forStudent", false);
      model.put("fullName", admin.fullName());
      model.put("studentName", student.fullName());
      model.put("packageName", event.packageName());
      model.put("teacherMissing", teacherMissing);
      model.put("link", frontendUrl + adminLink);
      dispatchService.notify(
          key + admin.id(),
          admin.id(),
          admin.email(),
          "Học viên " + student.fullName() + " tự đăng ký gói học",
          "self-enrollment-new",
          model,
          new DispatchService.InApp(
              "SELF_ENROLLMENT_CREATED",
              "Học viên tự đăng ký gói học",
              student.fullName()
                  + " đăng ký "
                  + event.packageName()
                  + (teacherMissing ? " — cần phân công giáo viên." : "."),
              adminLink,
              student.id()));
    }
  }

  /** FR-S23: mọi giáo vụ được báo khi học viên tự hủy ghi danh tự đăng ký. */
  @ApplicationModuleListener
  void on(SelfEnrollmentCancelled event) {
    UserView student = userDirectory.find(event.studentId()).orElse(null);
    if (student == null) {
      return;
    }
    String link = "/admin/enrollments/" + event.enrollmentId();
    for (UserView admin : userDirectory.findAdmins()) {
      Map<String, Object> model = new HashMap<>();
      model.put("fullName", admin.fullName());
      model.put("studentName", student.fullName());
      model.put("packageName", event.packageName());
      model.put("link", frontendUrl + link);
      dispatchService.notify(
          "enrollment:" + event.enrollmentId() + ":self-cancelled:" + admin.id(),
          admin.id(),
          admin.email(),
          "Học viên " + student.fullName() + " hủy đăng ký gói học",
          "self-enrollment-cancelled",
          model,
          new DispatchService.InApp(
              "SELF_ENROLLMENT_CANCELLED",
              "Học viên hủy đăng ký gói học",
              student.fullName() + " đã hủy đăng ký " + event.packageName() + ".",
              link,
              student.id()));
    }
  }

  /**
   * FR-006, T243: mỗi lần đổi giáo viên theo học viên chỉ <b>một</b> thông báo (email + trong hệ
   * thống) cho mỗi người nhận — học viên, giáo viên cũ, giáo viên mới — liệt kê các gói được chuyển
   * và các buổi đã hủy (thay cho một email hủy mỗi buổi). Nghe event của scheduling vì chỉ sau đó
   * mới biết buổi nào đã bị hủy. Phân công lần đầu ({@code fromTeacherId} null): chỉ báo học viên
   * và giáo viên mới.
   */
  @ApplicationModuleListener
  void on(ReassignmentSessionsCancelled event) {
    UserView student = userDirectory.find(event.studentId()).orElse(null);
    UserView to = userDirectory.find(event.toTeacherId()).orElse(null);
    if (student == null || to == null) {
      return;
    }
    UserView from =
        event.fromTeacherId() == null
            ? null
            : userDirectory.find(event.fromTeacherId()).orElse(null);
    // một khóa cho mỗi lần đổi và người nhận: đổi A→B→A→B vẫn báo đủ, phát lại không gửi trùng
    String key = "student:" + event.studentId() + ":teacher-change:" + event.changeId() + ":";

    sendReassigned(
        key + student.id(),
        student,
        event,
        from == null
            ? "Giáo viên phụ trách của bạn là " + to.fullName() + "."
            : "Giáo viên phụ trách của bạn đổi từ "
                + from.fullName()
                + " sang "
                + to.fullName()
                + ".",
        from == null ? "Đã có giáo viên phụ trách" : "Đổi giáo viên phụ trách",
        "Giáo viên phụ trách mới của bạn là " + to.fullName(),
        frontendUrl + "/student/book",
        true,
        null);
    if (from != null) {
      sendReassigned(
          key + from.id(),
          from,
          event,
          "Học viên " + student.fullName() + " đã chuyển sang giáo viên " + to.fullName() + ".",
          "Bàn giao học viên",
          "Học viên " + student.fullName() + " đã chuyển sang GV " + to.fullName(),
          frontendUrl + "/teacher/students",
          false,
          student.id());
    }
    sendReassigned(
        key + to.id(),
        to,
        event,
        "Bạn được phân công phụ trách học viên " + student.fullName() + ".",
        "Học viên mới được phân công",
        "Bạn được phân công phụ trách học viên " + student.fullName(),
        frontendUrl + "/teacher/students/" + student.id(),
        false,
        student.id());
  }

  @ApplicationModuleListener
  void on(EnrollmentActivated event) {
    UserView student = userDirectory.find(event.studentId()).orElse(null);
    if (student == null) {
      return;
    }
    String expiresAt = NotificationFormat.date(event.expiresAt(), student.timezone());
    String link = frontendUrl + "/student/packages";
    Map<String, Object> model = new HashMap<>();
    model.put("fullName", student.fullName());
    model.put("formattedExpiresAt", expiresAt);
    model.put("link", link);
    dispatchService.notify(
        "enrollment:" + event.enrollmentId() + ":activated",
        student.id(),
        student.email(),
        "Gói học của bạn đã được kích hoạt",
        "enrollment-activated",
        model,
        new DispatchService.InApp(
            "ENROLLMENT_ACTIVATED",
            "Gói học đã kích hoạt",
            "Gói học đã sẵn sàng, hạn dùng đến " + expiresAt,
            link));
  }

  /** FR-026: email + thông báo cho học viên và mọi admin; mỗi lý do một lần cho mỗi ghi danh. */
  @ApplicationModuleListener
  void on(EnrollmentRenewalDue event) {
    UserView student = userDirectory.find(event.studentId()).orElse(null);
    if (student == null) {
      return;
    }
    String key = "enrollment:" + event.enrollmentId() + ":renewal:" + event.reason() + ":";

    String studentReason = reasonText(event, student.timezone());
    String studentLink = frontendUrl + "/student/packages";
    dispatchService.notify(
        key + student.id(),
        student.id(),
        student.email(),
        "Nhắc gia hạn gói học",
        "renewal-reminder",
        renewalModel(student, studentReason, event, studentLink),
        new DispatchService.InApp(
            "RENEWAL_DUE", "Nhắc gia hạn gói học", studentReason, studentLink));

    String adminLink = frontendUrl + "/admin/enrollments/" + event.enrollmentId();
    for (UserView admin : userDirectory.findAdmins()) {
      String reason = "Học viên " + student.fullName() + ": " + reasonText(event, admin.timezone());
      dispatchService.notify(
          key + admin.id(),
          admin.id(),
          admin.email(),
          "Học viên " + student.fullName() + " cần gia hạn gói học",
          "renewal-reminder",
          renewalModel(admin, reason, event, adminLink),
          new DispatchService.InApp(
              "RENEWAL_DUE", "Học viên cần gia hạn", reason, adminLink, student.id()));
    }
  }

  private void sendReassigned(
      String dedupeKey,
      UserView to,
      ReassignmentSessionsCancelled event,
      String message,
      String title,
      String body,
      String link,
      boolean rebookHint,
      UUID aboutStudentId) {
    List<String> times =
        event.cancelledStartsAt().stream()
            .map(t -> NotificationFormat.dateTime(t, to.timezone()))
            .toList();
    Map<String, Object> model = new HashMap<>();
    model.put("fullName", to.fullName());
    model.put("message", message);
    model.put("cancelledTimes", times);
    model.put(
        "packages", event.enrollments().stream().map(ReassignedEnrollment::packageName).toList());
    model.put("rebookHint", rebookHint);
    model.put("link", link);
    String suffix = times.isEmpty() ? "" : " (" + times.size() + " buổi đã đặt được hủy)";
    dispatchService.notify(
        dedupeKey,
        to.id(),
        to.email(),
        title,
        "teacher-reassigned",
        model,
        new DispatchService.InApp(
            "TEACHER_REASSIGNED", title, body + suffix, link, aboutStudentId));
  }

  private static Map<String, Object> renewalModel(
      UserView to, String reason, EnrollmentRenewalDue event, String link) {
    Map<String, Object> model = new HashMap<>();
    model.put("fullName", to.fullName());
    model.put("reasonText", reason);
    model.put("sessionsRemaining", event.sessionsRemaining());
    model.put("formattedExpiresAt", NotificationFormat.date(event.expiresAt(), to.timezone()));
    model.put("link", link);
    return model;
  }

  private static String reasonText(EnrollmentRenewalDue event, String timezone) {
    return event.reason() == RenewalReason.LOW_SESSIONS
        ? "Gói học sắp hết buổi (còn " + event.sessionsRemaining() + " buổi)."
        : "Gói học hết hạn ngày " + NotificationFormat.date(event.expiresAt(), timezone) + ".";
  }
}
