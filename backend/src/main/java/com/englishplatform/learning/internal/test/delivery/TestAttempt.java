package com.englishplatform.learning.internal.test.delivery;

import com.englishplatform.shared.persistence.BaseEntity;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Một lượt làm bài (FR-S16, R-12). Giờ tính ở server: {@code deadlineAt = startedAt + thời gian làm
 * bài}; lưu câu được tới {@code deadlineAt + }{@link #GRACE}, sau đó lượt bị tự nộp.
 */
@Entity
@Table(name = "test_attempt")
public class TestAttempt extends BaseEntity {

  /** Khoảng ân hạn cho độ trễ mạng (R-12, NFR-REL-02). */
  public static final Duration GRACE = Duration.ofSeconds(30);

  @Column(name = "version_id", nullable = false, updatable = false)
  private UUID versionId;

  @Column(name = "student_id", nullable = false, updatable = false)
  private UUID studentId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, updatable = false)
  private AttemptSource source;

  @Column(name = "assignment_id", updatable = false)
  private UUID assignmentId;

  @Column(name = "started_at", nullable = false, updatable = false)
  private Instant startedAt;

  @Column(name = "deadline_at", updatable = false)
  private Instant deadlineAt;

  @Column(name = "submitted_at")
  private Instant submittedAt;

  @Column(name = "auto_submitted", nullable = false)
  private boolean autoSubmitted;

  @Column(nullable = false)
  private boolean late;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private AttemptStatus status;

  @Column(name = "grader_id")
  private UUID graderId;

  @Column(precision = 8, scale = 2)
  private BigDecimal score;

  @Column(name = "max_score", precision = 8, scale = 2)
  private BigDecimal maxScore;

  @Column(precision = 3, scale = 1)
  private BigDecimal score10;

  @Column(name = "audio_issue_reported", nullable = false)
  private boolean audioIssueReported;

  @Column(name = "overall_cefr", length = 8)
  private String overallCefr;

  @Column(name = "vocab_level", length = 8)
  private String vocabLevel;

  @Column(name = "aim_goal_type", length = 32)
  private String aimGoalType;

  @Column(name = "aim_target_cefr", length = 16)
  private String aimTargetCefr;

  @Column(name = "aim_target_label", length = 200)
  private String aimTargetLabel;

  @Column(name = "aim_self_level", length = 32)
  private String aimSelfLevel;

  @Column(name = "aim_weekly_hours")
  private Integer aimWeeklyHours;

  @JdbcTypeCode(SqlTypes.ARRAY)
  @Column(name = "selected_question_ids")
  private UUID[] selectedQuestionIds;

  @Version private long version;

  protected TestAttempt() {}

  public TestAttempt(
      UUID versionId,
      UUID studentId,
      AttemptSource source,
      UUID assignmentId,
      Instant startedAt,
      Integer durationMinutes) {
    this.versionId = versionId;
    this.studentId = studentId;
    this.source = source;
    this.assignmentId = assignmentId;
    this.startedAt = startedAt;
    this.deadlineAt =
        durationMinutes == null ? null : startedAt.plus(Duration.ofMinutes(durationMinutes));
    this.status = AttemptStatus.IN_PROGRESS;
  }

  public void applyPlacementAim(
      String goalType,
      String targetCefr,
      String targetLabel,
      String selfLevel,
      Integer weeklyHours,
      List<UUID> selectedQuestions) {
    this.aimGoalType = goalType;
    this.aimTargetCefr = targetCefr;
    this.aimTargetLabel = targetLabel;
    this.aimSelfLevel = selfLevel;
    this.aimWeeklyHours = weeklyHours;
    this.selectedQuestionIds =
        selectedQuestions == null || selectedQuestions.isEmpty()
            ? null
            : selectedQuestions.toArray(UUID[]::new);
  }

  public boolean isOpen() {
    return status == AttemptStatus.IN_PROGRESS;
  }

  /** Đã qua {@code deadline + 30 s}: không nhận câu trả lời nữa, phải tự nộp. */
  public boolean isExpired(Instant now) {
    return deadlineAt != null && now.isAfter(deadlineAt.plus(GRACE));
  }

  /**
   * Nộp lượt; {@code dueAt} là hạn làm của lần giao (null với test đầu vào hoặc lần giao không có
   * hạn): nộp sau hạn vẫn nhận nhưng đánh dấu trễ (FR-S25). Tự nộp ({@code auto}) tính trễ theo
   * {@code min(now, deadlineAt)}: job hoặc GET chạy sau {@code deadline + 30 s}, nhưng học viên đã
   * bị đồng hồ chặn từ {@code deadlineAt} (review U8 F2).
   */
  void markSubmitted(Instant now, boolean auto, Instant dueAt) {
    if (!isOpen()) {
      throw new BusinessException(ErrorCode.ATTEMPT_CLOSED);
    }
    this.submittedAt = now;
    this.autoSubmitted = auto;
    Instant effective = auto && deadlineAt != null && deadlineAt.isBefore(now) ? deadlineAt : now;
    this.late = isLate(effective, dueAt);
    this.status = AttemptStatus.AWAITING_GRADING;
  }

  /** Trễ khi thời điểm nộp sau hẳn hạn làm; nộp đúng lúc hạn là đúng hạn. */
  static boolean isLate(Instant submittedAt, Instant dueAt) {
    return dueAt != null && submittedAt.isAfter(dueAt);
  }

  /** Ghi kết quả chấm; trả {@code true} khi lượt vừa chuyển sang {@code COMPLETED}. */
  boolean applyResult(
      BigDecimal score,
      BigDecimal maxScore,
      BigDecimal score10,
      String overallCefr,
      String vocabLevel,
      boolean pending) {
    this.score = score;
    this.maxScore = maxScore;
    this.score10 = score10;
    this.overallCefr = overallCefr;
    this.vocabLevel = vocabLevel;
    if (!pending && status == AttemptStatus.AWAITING_GRADING) {
      status = AttemptStatus.COMPLETED;
      return true;
    }
    return false;
  }

  void changeVocabLevel(String vocabLevel) {
    this.vocabLevel = vocabLevel;
  }

  /** Giao chấm (R-16); lượt đã hoàn tất thì không giao được nữa. */
  public void assignGrader(UUID graderId) {
    if (status == AttemptStatus.COMPLETED) {
      throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION);
    }
    this.graderId = graderId;
  }

  void reportAudioIssue() {
    this.audioIssueReported = true;
  }

  public UUID getVersionId() {
    return versionId;
  }

  public UUID getStudentId() {
    return studentId;
  }

  public AttemptSource getSource() {
    return source;
  }

  public UUID getAssignmentId() {
    return assignmentId;
  }

  public Instant getStartedAt() {
    return startedAt;
  }

  public Instant getDeadlineAt() {
    return deadlineAt;
  }

  public Instant getSubmittedAt() {
    return submittedAt;
  }

  public boolean isAutoSubmitted() {
    return autoSubmitted;
  }

  public boolean isLate() {
    return late;
  }

  public AttemptStatus getStatus() {
    return status;
  }

  public UUID getGraderId() {
    return graderId;
  }

  public BigDecimal getScore() {
    return score;
  }

  public BigDecimal getMaxScore() {
    return maxScore;
  }

  public BigDecimal getScore10() {
    return score10;
  }

  public boolean isAudioIssueReported() {
    return audioIssueReported;
  }

  public String getOverallCefr() {
    return overallCefr;
  }

  public String getVocabLevel() {
    return vocabLevel;
  }

  public String getAimGoalType() {
    return aimGoalType;
  }

  public String getAimTargetCefr() {
    return aimTargetCefr;
  }

  public String getAimTargetLabel() {
    return aimTargetLabel;
  }

  public String getAimSelfLevel() {
    return aimSelfLevel;
  }

  public Integer getAimWeeklyHours() {
    return aimWeeklyHours;
  }

  public boolean hasAim() {
    return aimGoalType != null || aimTargetCefr != null || aimTargetLabel != null;
  }

  /** Null khi lượt dùng toàn bộ câu của phiên bản; ngược lại là tập câu đã lọc theo aim. */
  public Set<UUID> selectedQuestionIdSet() {
    if (selectedQuestionIds == null || selectedQuestionIds.length == 0) {
      return null;
    }
    return new LinkedHashSet<>(List.of(selectedQuestionIds));
  }
}
