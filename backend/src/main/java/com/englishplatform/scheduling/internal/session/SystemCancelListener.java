package com.englishplatform.scheduling.internal.session;

import com.englishplatform.catalog.CatalogEvents.ReassignedEnrollment;
import com.englishplatform.catalog.CatalogEvents.StudentTeacherChanged;
import com.englishplatform.catalog.EnrollmentApi;
import com.englishplatform.identity.Role;
import com.englishplatform.identity.StudentAnonymized;
import com.englishplatform.identity.UserDeactivated;
import com.englishplatform.scheduling.SchedulingEvents.CancelCause;
import com.englishplatform.scheduling.SchedulingEvents.ReassignmentSessionsCancelled;
import com.englishplatform.scheduling.SchedulingEvents.SessionCancelled;
import com.englishplatform.scheduling.SessionStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Hủy hệ thống (FR-006, FR-004, FR-031): buổi {@code BOOKED} chưa bắt đầu → {@code
 * CANCELLED_SYSTEM} + trả chỗ. Idempotent — event phát lại chỉ gặp buổi đã hủy nên không làm gì.
 */
@Component
class SystemCancelListener {

  private final SessionRepository sessions;
  private final SessionOutcomeChangeRepository outcomeChanges;
  private final EnrollmentApi enrollmentApi;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  SystemCancelListener(
      SessionRepository sessions,
      SessionOutcomeChangeRepository outcomeChanges,
      EnrollmentApi enrollmentApi,
      ApplicationEventPublisher events,
      Clock clock) {
    this.sessions = sessions;
    this.outcomeChanges = outcomeChanges;
    this.enrollmentApi = enrollmentApi;
    this.events = events;
    this.clock = clock;
  }

  /**
   * Đổi giáo viên theo học viên: buổi {@code BOOKED} tương lai của các ghi danh trong lần đổi mà
   * không dạy bởi giáo viên mới (tức với giáo viên cũ) → hủy hệ thống, trong một giao dịch; rồi
   * phát đúng một {@link ReassignmentSessionsCancelled} cho cả lần đổi (T243).
   */
  @ApplicationModuleListener
  void on(StudentTeacherChanged event) {
    Instant now = clock.instant();
    List<Session> candidates = new ArrayList<>();
    for (ReassignedEnrollment e : event.enrollments()) {
      sessions
          .findByEnrollmentIdAndStatusAndStartsAtAfter(e.enrollmentId(), SessionStatus.BOOKED, now)
          .stream()
          .filter(s -> !s.getTeacherId().equals(event.toTeacherId()))
          .forEach(candidates::add);
    }
    List<Instant> cancelled = cancel(candidates, now, CancelCause.TEACHER_REASSIGNED);
    events.publishEvent(
        new ReassignmentSessionsCancelled(
            event.changeId(),
            event.studentId(),
            event.fromTeacherId(),
            event.toTeacherId(),
            event.enrollments(),
            cancelled));
  }

  @ApplicationModuleListener
  void on(UserDeactivated event) {
    if (event.role() == Role.STUDENT) {
      cancelStudentSessions(event.userId(), CancelCause.USER_DEACTIVATED);
    }
  }

  @ApplicationModuleListener
  void on(StudentAnonymized event) {
    cancelStudentSessions(event.studentId(), CancelCause.ANONYMIZED);
    sessions.clearCancelReasonsOf(event.studentId());
    outcomeChanges.clearNotesOf(event.studentId());
  }

  private void cancelStudentSessions(java.util.UUID studentId, CancelCause cause) {
    Instant now = clock.instant();
    cancel(
        sessions.findByStudentIdAndStatusAndStartsAtAfter(studentId, SessionStatus.BOOKED, now),
        now,
        cause);
  }

  /** Trả về giờ bắt đầu của các buổi thật sự bị hủy lần này (theo thứ tự thời gian). */
  private List<Instant> cancel(List<Session> candidates, Instant now, CancelCause cause) {
    List<Instant> cancelled = new ArrayList<>();
    for (Session s : candidates) {
      s.cancelBySystem(now)
          .ifPresent(
              action -> {
                action.apply(enrollmentApi, s.getEnrollmentId());
                cancelled.add(s.getStartsAt());
                events.publishEvent(
                    new SessionCancelled(
                        s.getId(),
                        s.getEnrollmentId(),
                        SessionStatus.CANCELLED_SYSTEM,
                        null,
                        s.getStartsAt(),
                        cause));
              });
    }
    cancelled.sort(null);
    return cancelled;
  }
}
