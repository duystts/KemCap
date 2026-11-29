package com.englishplatform.learning.internal.test.delivery;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/**
 * Số lần nghe một nhóm nghe trong lượt làm (spec M-13). Tăng bằng {@link
 * AttemptPlayRepository#increment} (có điều kiện, chống vượt khi bấm song song — NFR-REL-09).
 */
@Entity
@Immutable
@IdClass(AttemptPlay.Key.class)
@Table(name = "test_attempt_play")
public class AttemptPlay {

  public record Key(UUID attemptId, UUID groupId) implements Serializable {
    public Key() {
      this(null, null);
    }
  }

  @Id
  @Column(name = "attempt_id")
  private UUID attemptId;

  @Id
  @Column(name = "group_id")
  private UUID groupId;

  @Column(nullable = false)
  private int plays;

  protected AttemptPlay() {}

  public UUID getAttemptId() {
    return attemptId;
  }

  public UUID getGroupId() {
    return groupId;
  }

  public int getPlays() {
    return plays;
  }
}
