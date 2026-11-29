package com.englishplatform.learning;

import java.time.Instant;
import java.util.UUID;

/** Event do learning phát — payload đúng contracts/events-and-ports.md §1. */
public final class LearningEvents {

  private LearningEvents() {}

  public record SessionReportOverdue(UUID sessionId, UUID teacherId, Instant dueAt) {}

  public record SessionReportSubmitted(UUID sessionId, UUID studentId) {}

  public record AssignmentSubmitted(UUID assignmentId, UUID studentId, UUID teacherId) {}

  public record AssignmentGraded(UUID assignmentId, UUID studentId, int score) {}

  /** Giáo vụ giao một lượt làm cho giáo viên chấm tự luận (002 FR-S18, R-16). */
  public record EssayGradingRequested(UUID attemptId, UUID graderId) {}

  /**
   * Lượt làm hoàn tất chấm. {@code source}: {@code PLACEMENT} | {@code ASSIGNMENT}. {@code
   * hadEssay=true} khi hoàn tất nhờ chấm tay tự luận (người làm cần được báo kết quả, M-18).
   */
  public record TestAttemptCompleted(
      UUID attemptId, UUID studentId, String source, boolean hadEssay) {}

  /**
   * Giáo viên/giáo vụ giao một bài kiểm tra cho học viên (002 FR-S25, U8). {@code dueAt} null khi
   * không có hạn làm.
   */
  public record TestAssigned(UUID assignmentId, UUID studentId, String testTitle, Instant dueAt) {}
}
