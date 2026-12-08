package com.englishplatform.catalog;

import java.time.Instant;
import java.util.UUID;

/**
 * Ghi danh cho module khác. {@code teacherId} null khi ghi danh tự đăng ký còn chờ thanh toán và
 * học viên chưa có giáo viên phụ trách (002 FR-S22); ghi danh {@code ACTIVE} luôn có giáo viên.
 */
public record EnrollmentView(
    UUID id,
    UUID studentId,
    UUID teacherId,
    int sessionsTotal,
    int sessionsReserved,
    int sessionsConsumed,
    int sessionMinutes,
    Instant expiresAt,
    EnrollmentStatus status,
    EnrollmentSource source) {

  public EnrollmentView(
      UUID id,
      UUID studentId,
      UUID teacherId,
      int sessionsTotal,
      int sessionsReserved,
      int sessionsConsumed,
      int sessionMinutes,
      Instant expiresAt,
      EnrollmentStatus status) {
    this(
        id,
        studentId,
        teacherId,
        sessionsTotal,
        sessionsReserved,
        sessionsConsumed,
        sessionMinutes,
        expiresAt,
        status,
        EnrollmentSource.ADMIN);
  }

  public int sessionsRemaining() {
    return sessionsTotal - sessionsReserved - sessionsConsumed;
  }
}
