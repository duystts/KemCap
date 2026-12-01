package com.englishplatform.learning;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Event do learning phát — payload đúng contracts/events-and-ports.md §1. */
public final class LearningEvents {

  private LearningEvents() {}

  public record SessionReportOverdue(UUID sessionId, UUID teacherId, Instant dueAt) {}

  public record SessionReportSubmitted(UUID sessionId, UUID studentId) {}

  public record AssignmentSubmitted(UUID assignmentId, UUID studentId, UUID teacherId) {}

  /** {@code score}: 0–10, bước 0,5, scale 1 (vd. 8.5). */
  public record AssignmentGraded(UUID assignmentId, UUID studentId, BigDecimal score) {}

  /** Giáo vụ giao một lượt làm cho giáo viên chấm tự luận (002 FR-S18, R-16). */
  public record EssayGradingRequested(UUID attemptId, UUID graderId) {}

  /**
   * Lượt làm hoàn tất chấm. {@code source}: {@code PLACEMENT} | {@code ASSIGNMENT}. {@code
   * hadEssay=true} khi hoàn tất nhờ chấm tay tự luận (người làm cần được báo kết quả, M-18).
   */
  public record TestAttemptCompleted(
      UUID attemptId, UUID studentId, String source, boolean hadEssay) {}

  /**
   * Chấm lại một lượt đã {@code COMPLETED} làm điểm đổi (điểm câu tự luận hoặc điểm thang 0–10; 002
   * T255, Clarification 2026-11-29). {@code updatedAt}: lúc chấm lại, dùng làm mốc chống trùng để
   * mỗi lần cập nhật là một thông báo riêng, không gộp với thông báo hoàn tất lần đầu.
   */
  public record TestAttemptResultUpdated(
      UUID attemptId, UUID studentId, String source, Instant updatedAt) {}

  /**
   * Giáo viên/giáo vụ giao một bài kiểm tra cho học viên (002 FR-S25, U8). {@code dueAt} null khi
   * không có hạn làm.
   */
  public record TestAssigned(UUID assignmentId, UUID studentId, String testTitle, Instant dueAt) {}

  /**
   * Có bản nháp lộ trình mới sinh từ test đầu vào (003 FR-P09, R-08): báo giáo viên phụ trách và
   * giáo vụ, không báo học viên. {@code teacherId} null khi học viên chưa có giáo viên
   * (notification không cần gọi catalog). {@code replaced=true} khi bản nháp này thay bản nháp cũ.
   */
  public record PathDraftReady(
      UUID pathId, UUID studentId, UUID teacherId, UUID attemptId, boolean replaced) {}

  /** Bản nháp lộ trình được duyệt thành lộ trình đang dùng (003 FR-P13): báo học viên. */
  public record LearningPathApproved(UUID pathId, UUID studentId) {}
}
