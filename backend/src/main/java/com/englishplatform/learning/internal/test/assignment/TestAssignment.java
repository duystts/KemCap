package com.englishplatform.learning.internal.test.assignment;

import com.englishplatform.learning.internal.test.authoring.TestPurpose;
import com.englishplatform.learning.internal.test.authoring.TestStatus;
import com.englishplatform.shared.persistence.BaseEntity;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

/**
 * Lần giao một bài đã xuất bản cho một học viên (FR-S25): giữ phiên bản hiện hành lúc giao, hạn làm
 * tùy chọn, có cho xem đáp án hay không (chỉ bài Dạy học, M-2). Hủy được khi chưa có lượt làm.
 */
@Entity
@Table(name = "test_assignment")
public class TestAssignment extends BaseEntity {

  @Column(name = "test_id", nullable = false, updatable = false)
  private UUID testId;

  @Column(name = "version_id", nullable = false, updatable = false)
  private UUID versionId;

  @Column(name = "student_id", nullable = false, updatable = false)
  private UUID studentId;

  @Column(name = "assigned_by", nullable = false, updatable = false)
  private UUID assignedBy;

  @Column(name = "due_at", updatable = false)
  private Instant dueAt;

  @Column(name = "reveal_answers", nullable = false, updatable = false)
  private boolean revealAnswers;

  @Column(name = "cancelled_at")
  private Instant cancelledAt;

  @Version private long version;

  protected TestAssignment() {}

  TestAssignment(
      UUID testId,
      UUID versionId,
      UUID studentId,
      UUID assignedBy,
      Instant dueAt,
      boolean revealAnswers) {
    this.testId = testId;
    this.versionId = versionId;
    this.studentId = studentId;
    this.assignedBy = assignedBy;
    this.dueAt = dueAt;
    this.revealAnswers = revealAnswers;
  }

  /**
   * Bài giao được: đã xuất bản (có phiên bản hiện hành), mục đích Dạy học hoặc Cả hai (400), cho
   * xem đáp án chỉ với bài Dạy học (422 {@code REVEAL_NOT_ALLOWED}, M-2), hạn làm (nếu có) ở tương
   * lai.
   */
  static void requireAssignable(
      TestPurpose purpose,
      TestStatus status,
      UUID currentVersionId,
      boolean revealAnswers,
      Instant dueAt,
      Instant now) {
    if (status != TestStatus.PUBLISHED || currentVersionId == null) {
      throw BusinessException.validation("testId", "Chỉ giao được bài đã xuất bản");
    }
    if (purpose == TestPurpose.PLACEMENT) {
      throw BusinessException.validation(
          "testId", "Chỉ giao được bài mục đích Dạy học hoặc Cả hai");
    }
    if (revealAnswers && purpose != TestPurpose.TEACHING) {
      throw new BusinessException(ErrorCode.REVEAL_NOT_ALLOWED);
    }
    if (dueAt != null && !dueAt.isAfter(now)) {
      throw BusinessException.validation("dueAt", "Hạn làm phải sau thời điểm hiện tại");
    }
  }

  /** Hủy lần giao chưa có lượt làm; đã hủy thì giữ nguyên thời điểm hủy cũ. */
  void cancel(Instant now) {
    if (cancelledAt == null) {
      cancelledAt = now;
    }
  }

  public boolean isCancelled() {
    return cancelledAt != null;
  }

  public UUID getTestId() {
    return testId;
  }

  public UUID getVersionId() {
    return versionId;
  }

  public UUID getStudentId() {
    return studentId;
  }

  public UUID getAssignedBy() {
    return assignedBy;
  }

  public Instant getDueAt() {
    return dueAt;
  }

  public boolean isRevealAnswers() {
    return revealAnswers;
  }

  public Instant getCancelledAt() {
    return cancelledAt;
  }
}
