package com.englishplatform.learning.internal.test.placement;

import com.englishplatform.learning.internal.proficiency.LearningGoal;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Gán bài test đầu vào công khai riêng cho từng nhóm mục tiêu (Aim), tùy chọn. */
@Entity
@Table(name = "placement_aim_setting")
public class PlacementAimSetting {

  @Id
  @Enumerated(EnumType.STRING)
  @Column(name = "goal_type", nullable = false, length = 32)
  private LearningGoal.Type goalType;

  @Column(name = "test_id", nullable = false)
  private UUID testId;

  @Column(name = "updated_by")
  private UUID updatedBy;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected PlacementAimSetting() {}

  public PlacementAimSetting(
      LearningGoal.Type goalType, UUID testId, UUID updatedBy, Instant updatedAt) {
    this.goalType = goalType;
    this.testId = testId;
    this.updatedBy = updatedBy;
    this.updatedAt = updatedAt;
  }

  public void change(UUID testId, UUID updatedBy, Instant updatedAt) {
    this.testId = testId;
    this.updatedBy = updatedBy;
    this.updatedAt = updatedAt;
  }

  public LearningGoal.Type getGoalType() {
    return goalType;
  }

  public UUID getTestId() {
    return testId;
  }

  public UUID getUpdatedBy() {
    return updatedBy;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }
}
