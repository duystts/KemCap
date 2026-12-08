package com.englishplatform.learning.internal.test.delivery;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/**
 * Từ người làm đánh dấu không hiểu trong một câu (FR-S30, R-21). {@code cefr} theo danh sách CEFR-J
 * ({@code A1}…{@code B2}, {@code ABOVE_B2}). Ghi bằng {@link AttemptUnknownWordRepository}; bị xóa
 * khi ẩn danh hóa (FR-S28).
 */
@Entity
@Immutable
@Table(name = "attempt_unknown_word")
public class AttemptUnknownWord {

  @Id private UUID id;

  @Column(name = "attempt_id", nullable = false)
  private UUID attemptId;

  @Column(name = "question_id", nullable = false)
  private UUID questionId;

  @Column(nullable = false, length = 64)
  private String word;

  @Column(nullable = false, length = 8)
  private String cefr;

  @Column(name = "marked_after_submit", nullable = false)
  private boolean markedAfterSubmit;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected AttemptUnknownWord() {}

  public UUID getAttemptId() {
    return attemptId;
  }

  public UUID getQuestionId() {
    return questionId;
  }

  public String getWord() {
    return word;
  }

  public String getCefr() {
    return cefr;
  }

  public boolean isMarkedAfterSubmit() {
    return markedAfterSubmit;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
