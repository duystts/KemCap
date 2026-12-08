package com.englishplatform.learning.internal.test.delivery;

import com.englishplatform.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Câu trả lời của một câu trong lượt làm. Người làm lưu bằng upsert ({@link
 * TestAnswerRepository#upsert}); {@code points == null} là tự luận chưa chấm.
 */
@Entity
@Table(name = "test_answer")
public class TestAnswer extends BaseEntity {

  @Column(name = "attempt_id", nullable = false, updatable = false)
  private UUID attemptId;

  @Column(name = "question_id", nullable = false, updatable = false)
  private UUID questionId;

  @JdbcTypeCode(SqlTypes.ARRAY)
  @Column(name = "selected_option_ids")
  private UUID[] selectedOptionIds;

  @Column(name = "text_answer")
  private String textAnswer;

  @Column(precision = 6, scale = 2)
  private BigDecimal points;

  @Column(name = "grader_comment")
  private String graderComment;

  @Column(name = "graded_by")
  private UUID gradedBy;

  @Column(name = "graded_at")
  private Instant gradedAt;

  protected TestAnswer() {}

  /** Dòng cho tự luận người làm bỏ trống, tạo lúc chấm. */
  TestAnswer(UUID attemptId, UUID questionId) {
    this.attemptId = attemptId;
    this.questionId = questionId;
  }

  void grade(BigDecimal points, String comment, UUID by, Instant at) {
    this.points = points;
    this.graderComment = comment;
    this.gradedBy = by;
    this.gradedAt = at;
  }

  public UUID getAttemptId() {
    return attemptId;
  }

  public UUID getQuestionId() {
    return questionId;
  }

  /** Lựa chọn đã chọn; null khi chưa chọn hoặc đã ẩn danh hóa. */
  public List<UUID> getSelectedOptionIds() {
    return selectedOptionIds == null ? null : List.of(selectedOptionIds);
  }

  public String getTextAnswer() {
    return textAnswer;
  }

  public BigDecimal getPoints() {
    return points;
  }

  public String getGraderComment() {
    return graderComment;
  }

  public UUID getGradedBy() {
    return gradedBy;
  }

  public Instant getGradedAt() {
    return gradedAt;
  }
}
