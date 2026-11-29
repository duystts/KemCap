package com.englishplatform.catalog;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Event do catalog phát — payload đúng contracts/events-and-ports.md §1. */
public final class CatalogEvents {

  private CatalogEvents() {}

  public record EnrollmentCreated(
      UUID enrollmentId, UUID studentId, UUID teacherId, long priceVnd) {}

  public record EnrollmentActivated(UUID enrollmentId, UUID studentId, Instant expiresAt) {}

  /**
   * Một ghi danh đổi giáo viên. {@code reassignmentId}: id bản ghi lịch sử đổi GV; {@code
   * changeId}: id của lần đổi theo học viên chứa ghi danh này (mọi ghi danh trong cùng một lần đổi
   * chung một id, xem {@link StudentTeacherChanged}). Sự kiện ở mức ghi danh, hiện không module nào
   * nghe — hủy buổi và thông báo đi theo {@link StudentTeacherChanged} (T243).
   */
  public record TeacherReassigned(
      UUID enrollmentId,
      UUID studentId,
      UUID fromTeacherId,
      UUID toTeacherId,
      UUID reassignmentId,
      UUID changeId) {}

  /**
   * Một ghi danh trong một lần đổi giáo viên theo học viên; {@code packageName} để hiện cho người
   * nhận.
   */
  public record ReassignedEnrollment(UUID enrollmentId, String packageName, UUID reassignmentId) {}

  /**
   * Đổi giáo viên phụ trách của học viên (FR-006, FR-S32, R-22): phát <b>một lần</b> cho mỗi lần
   * đổi, sau các {@link TeacherReassigned} của từng ghi danh. Scheduling hủy hệ thống các buổi
   * tương lai với giáo viên cũ của mọi ghi danh trong {@code enrollments} rồi phát một {@code
   * ReassignmentSessionsCancelled}; notification gửi một thông báo gộp cho mỗi người nhận (quyết
   * định 2026-10-21, T243). {@code fromTeacherId} null khi phân công lần đầu.
   */
  public record StudentTeacherChanged(
      UUID changeId,
      UUID studentId,
      UUID fromTeacherId,
      UUID toTeacherId,
      List<ReassignedEnrollment> enrollments) {}

  /** 002 FR-S21: học viên gửi yêu cầu tư vấn; notification báo mọi giáo vụ. */
  public record ConsultationRequested(UUID requestId, UUID studentId) {}

  /**
   * 002 FR-S22: học viên tự đăng ký một gói; notification báo mọi giáo vụ và gửi học viên hướng dẫn
   * thanh toán. {@code packageName} ("Khóa – Gói") để hiện cho người nhận, notification không phải
   * đọc lại catalog. {@code teacherId} null khi học viên chưa có giáo viên phụ trách.
   */
  public record SelfEnrollmentCreated(
      UUID enrollmentId, UUID studentId, UUID packageId, String packageName, UUID teacherId) {}

  /** 002 FR-S23: học viên tự hủy ghi danh tự đăng ký chưa thanh toán; báo mọi giáo vụ. */
  public record SelfEnrollmentCancelled(UUID enrollmentId, UUID studentId, String packageName) {}

  public enum RenewalReason {
    LOW_SESSIONS,
    EXPIRING
  }

  public record EnrollmentRenewalDue(
      UUID enrollmentId,
      UUID studentId,
      int sessionsRemaining,
      Instant expiresAt,
      RenewalReason reason) {}
}
