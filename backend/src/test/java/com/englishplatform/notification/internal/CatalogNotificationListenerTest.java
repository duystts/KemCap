package com.englishplatform.notification.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.englishplatform.catalog.CatalogEvents;
import com.englishplatform.catalog.CatalogEvents.ReassignedEnrollment;
import com.englishplatform.identity.Role;
import com.englishplatform.identity.UserDirectory;
import com.englishplatform.identity.UserStatus;
import com.englishplatform.identity.UserView;
import com.englishplatform.scheduling.SchedulingEvents.ReassignmentSessionsCancelled;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class CatalogNotificationListenerTest {

  private DispatchService dispatchService;
  private UserDirectory userDirectory;
  private CatalogNotificationListener listener;

  private final UUID studentId = UUID.randomUUID();
  private final UUID teacherId1 = UUID.randomUUID();
  private final UUID teacherId2 = UUID.randomUUID();
  private final UUID adminId = UUID.randomUUID();
  private final UUID enrollmentId = UUID.randomUUID();
  private static final String PAYMENT_INSTRUCTIONS = "Chuyển khoản tới TK 0123";

  @BeforeEach
  void setUp() {
    dispatchService = mock(DispatchService.class);
    userDirectory = mock(UserDirectory.class);
    listener =
        new CatalogNotificationListener(
            dispatchService, userDirectory, "http://localhost:5173", PAYMENT_INSTRUCTIONS);

    UserView student =
        new UserView(
            studentId,
            "student@test.local",
            "Học Viên",
            Role.STUDENT,
            UserStatus.ACTIVE,
            "Asia/Ho_Chi_Minh");
    UserView teacher1 =
        new UserView(
            teacherId1,
            "teacher1@test.local",
            "Giáo Viên 1",
            Role.TEACHER,
            UserStatus.ACTIVE,
            "Asia/Ho_Chi_Minh");
    UserView teacher2 =
        new UserView(
            teacherId2,
            "teacher2@test.local",
            "Giáo Viên 2",
            Role.TEACHER,
            UserStatus.ACTIVE,
            "Asia/Ho_Chi_Minh");
    UserView admin =
        new UserView(
            adminId,
            "admin@test.local",
            "Giáo Vụ",
            Role.ADMIN,
            UserStatus.ACTIVE,
            "Asia/Ho_Chi_Minh");

    when(userDirectory.find(studentId)).thenReturn(Optional.of(student));
    when(userDirectory.find(teacherId1)).thenReturn(Optional.of(teacher1));
    when(userDirectory.find(teacherId2)).thenReturn(Optional.of(teacher2));
    when(userDirectory.findAdmins()).thenReturn(List.of(admin));
  }

  @Test
  @SuppressWarnings("unchecked")
  void reassignmentSendsOneAggregatedNoticePerPartyListingPackagesAndCancelledSessions() {
    UUID changeId = UUID.randomUUID();
    listener.on(
        new ReassignmentSessionsCancelled(
            changeId,
            studentId,
            teacherId1,
            teacherId2,
            List.of(
                new ReassignedEnrollment(enrollmentId, "Giao tiếp – Gói 10", UUID.randomUUID()),
                new ReassignedEnrollment(UUID.randomUUID(), "IELTS – Gói 20", UUID.randomUUID())),
            List.of(Instant.parse("2026-11-02T11:00:00Z"), Instant.parse("2026-11-04T11:00:00Z"))));

    ArgumentCaptor<String> keys = ArgumentCaptor.forClass(String.class);
    ArgumentCaptor<UUID> users = ArgumentCaptor.forClass(UUID.class);
    ArgumentCaptor<Map<String, Object>> models = ArgumentCaptor.forClass(Map.class);
    verify(dispatchService, times(3))
        .notify(
            keys.capture(),
            users.capture(),
            any(),
            any(),
            eq("teacher-reassigned"),
            models.capture(),
            any());
    assertThat(users.getAllValues()).containsExactly(studentId, teacherId1, teacherId2);
    assertThat(keys.getAllValues())
        .containsExactly(
            "student:" + studentId + ":teacher-change:" + changeId + ":" + studentId,
            "student:" + studentId + ":teacher-change:" + changeId + ":" + teacherId1,
            "student:" + studentId + ":teacher-change:" + changeId + ":" + teacherId2);
    assertThat(models.getAllValues().get(0))
        .containsEntry(
            "cancelledTimes", List.of("18:00, 02/11/2026 (GMT+7)", "18:00, 04/11/2026 (GMT+7)"))
        .containsEntry("packages", List.of("Giao tiếp – Gói 10", "IELTS – Gói 20"))
        .containsEntry("rebookHint", true);
  }

  @Test
  void reassignmentWithoutBookedSessionsStillNotifiesOnce() {
    listener.on(
        new ReassignmentSessionsCancelled(
            UUID.randomUUID(),
            studentId,
            teacherId1,
            teacherId2,
            List.of(new ReassignedEnrollment(enrollmentId, "Gói", UUID.randomUUID())),
            List.of()));

    verify(dispatchService, times(3))
        .notify(any(), any(), any(), any(), eq("teacher-reassigned"), anyMap(), any());
  }

  /** Phân công lần đầu (002, NFR-REL-08): không lỗi, chỉ báo học viên và giáo viên mới. */
  @Test
  void firstAssignmentWithoutOldTeacherNotifiesStudentAndNewTeacherOnly() {
    listener.on(
        new ReassignmentSessionsCancelled(
            UUID.randomUUID(),
            studentId,
            null,
            teacherId2,
            List.of(new ReassignedEnrollment(enrollmentId, "Gói", UUID.randomUUID())),
            List.of()));

    ArgumentCaptor<UUID> users = ArgumentCaptor.forClass(UUID.class);
    verify(dispatchService, times(2))
        .notify(any(), users.capture(), any(), any(), eq("teacher-reassigned"), anyMap(), any());
    assertThat(users.getAllValues()).containsExactly(studentId, teacherId2);
  }

  @Test
  void onEnrollmentActivated_notifiesStudent() {
    Instant expiresAt = Instant.parse("2026-12-31T00:00:00Z");
    listener.on(new CatalogEvents.EnrollmentActivated(enrollmentId, studentId, expiresAt));

    ArgumentCaptor<String> dedupeCaptor = ArgumentCaptor.forClass(String.class);
    verify(dispatchService)
        .notify(
            dedupeCaptor.capture(),
            eq(studentId),
            any(),
            any(),
            eq("enrollment-activated"),
            anyMap(),
            any());

    assertThat(dedupeCaptor.getValue()).isEqualTo("enrollment:" + enrollmentId + ":activated");
  }

  @Test
  void onEnrollmentRenewalDue_notifiesStudentAndAdmins() {
    Instant expiresAt = Instant.parse("2026-12-31T00:00:00Z");
    listener.on(
        new CatalogEvents.EnrollmentRenewalDue(
            enrollmentId, studentId, 2, expiresAt, CatalogEvents.RenewalReason.LOW_SESSIONS));

    // 1 student + 1 admin = 2 notifications
    verify(dispatchService, times(2))
        .notify(any(), any(), any(), any(), eq("renewal-reminder"), anyMap(), any());
  }

  // ---- 002 U7: tư vấn, tự đăng ký, tự hủy (T154) ----

  @Test
  void consultationRequestedNotifiesEveryAdminOncePerRequest() {
    UUID requestId = UUID.randomUUID();
    listener.on(new CatalogEvents.ConsultationRequested(requestId, studentId));

    ArgumentCaptor<DispatchService.InApp> inApp =
        ArgumentCaptor.forClass(DispatchService.InApp.class);
    verify(dispatchService)
        .notify(
            eq("consultation:" + requestId + ":new:" + adminId),
            eq(adminId),
            eq("admin@test.local"),
            any(),
            eq("consultation-new"),
            anyMap(),
            inApp.capture());
    assertThat(inApp.getValue().link()).isEqualTo("/admin/consultations");
    assertThat(inApp.getValue().aboutStudentId()).isEqualTo(studentId);
    assertThat(inApp.getValue().body()).contains("Học Viên");
  }

  @Test
  @SuppressWarnings("unchecked")
  void selfEnrollmentCreatedNotifiesStudentWithPaymentInstructionsAndEveryAdmin() {
    UUID packageId = UUID.randomUUID();
    listener.on(
        new CatalogEvents.SelfEnrollmentCreated(
            enrollmentId, studentId, packageId, "IELTS – Gói 24", null));

    ArgumentCaptor<Map<String, Object>> studentModel = ArgumentCaptor.forClass(Map.class);
    ArgumentCaptor<DispatchService.InApp> studentInApp =
        ArgumentCaptor.forClass(DispatchService.InApp.class);
    verify(dispatchService)
        .notify(
            eq("enrollment:" + enrollmentId + ":self-created:" + studentId),
            eq(studentId),
            eq("student@test.local"),
            any(),
            eq("self-enrollment-new"),
            studentModel.capture(),
            studentInApp.capture());
    assertThat(studentModel.getValue())
        .containsEntry("forStudent", true)
        .containsEntry("paymentInstructions", PAYMENT_INSTRUCTIONS)
        .containsEntry("packageName", "IELTS – Gói 24");
    assertThat(studentInApp.getValue().body()).contains(PAYMENT_INSTRUCTIONS);
    assertThat(studentInApp.getValue().aboutStudentId()).isNull();

    ArgumentCaptor<Map<String, Object>> adminModel = ArgumentCaptor.forClass(Map.class);
    ArgumentCaptor<DispatchService.InApp> adminInApp =
        ArgumentCaptor.forClass(DispatchService.InApp.class);
    verify(dispatchService)
        .notify(
            eq("enrollment:" + enrollmentId + ":self-created:" + adminId),
            eq(adminId),
            eq("admin@test.local"),
            any(),
            eq("self-enrollment-new"),
            adminModel.capture(),
            adminInApp.capture());
    assertThat(adminModel.getValue())
        .containsEntry("forStudent", false)
        .containsEntry("teacherMissing", true);
    assertThat(adminInApp.getValue().link()).isEqualTo("/admin/enrollments/" + enrollmentId);
    assertThat(adminInApp.getValue().body()).contains("phân công giáo viên");
    assertThat(adminInApp.getValue().aboutStudentId()).isEqualTo(studentId);
  }

  @Test
  @SuppressWarnings("unchecked")
  void selfEnrollmentWithCurrentTeacherDoesNotAskToAssign() {
    listener.on(
        new CatalogEvents.SelfEnrollmentCreated(
            enrollmentId, studentId, UUID.randomUUID(), "Giao tiếp – Gói 12", teacherId1));
    ArgumentCaptor<Map<String, Object>> adminModel = ArgumentCaptor.forClass(Map.class);
    verify(dispatchService)
        .notify(
            eq("enrollment:" + enrollmentId + ":self-created:" + adminId),
            eq(adminId),
            any(),
            any(),
            eq("self-enrollment-new"),
            adminModel.capture(),
            any());
    assertThat(adminModel.getValue()).containsEntry("teacherMissing", false);
  }

  @Test
  void selfEnrollmentCancelledNotifiesEveryAdmin() {
    listener.on(
        new CatalogEvents.SelfEnrollmentCancelled(enrollmentId, studentId, "IELTS – Gói 24"));
    verify(dispatchService)
        .notify(
            eq("enrollment:" + enrollmentId + ":self-cancelled:" + adminId),
            eq(adminId),
            eq("admin@test.local"),
            any(),
            eq("self-enrollment-cancelled"),
            anyMap(),
            any());
    verify(dispatchService, times(1)).notify(any(), any(), any(), any(), any(), anyMap(), any());
  }

  @Test
  void unknownStudentSendsNothing() {
    UUID ghost = UUID.randomUUID();
    when(userDirectory.find(ghost)).thenReturn(Optional.empty());
    listener.on(new CatalogEvents.ConsultationRequested(UUID.randomUUID(), ghost));
    listener.on(
        new CatalogEvents.SelfEnrollmentCreated(
            UUID.randomUUID(), ghost, UUID.randomUUID(), "Gói", null));
    listener.on(new CatalogEvents.SelfEnrollmentCancelled(UUID.randomUUID(), ghost, "Gói"));
    verify(dispatchService, times(0)).notify(any(), any(), any(), any(), any(), anyMap(), any());
  }
}
