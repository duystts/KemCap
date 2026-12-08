package com.englishplatform.learning.internal.test.delivery;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/**
 * Số câu sai / tổng theo chủ đề của lượt làm (FR-S31b, R-20); ghi bằng {@link AttemptResultWriter}.
 */
@Entity
@Immutable
@Table(name = "test_attempt_topic")
public class AttemptTopic {

  @Id private UUID id;

  @Column(name = "attempt_id", nullable = false)
  private UUID attemptId;

  @Column(name = "topic_id", nullable = false)
  private UUID topicId;

  @Column(nullable = false)
  private int wrong;

  @Column(nullable = false)
  private int total;

  @Column(nullable = false)
  private boolean weak;

  protected AttemptTopic() {}

  public UUID getAttemptId() {
    return attemptId;
  }

  public UUID getTopicId() {
    return topicId;
  }

  public int getWrong() {
    return wrong;
  }

  public int getTotal() {
    return total;
  }

  public boolean isWeak() {
    return weak;
  }
}
