package com.englishplatform.learning.internal.test.placement;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/**
 * Giáo vụ cho học viên làm lại test đầu vào sớm (FR-S15, M-10); dùng cho đúng một lượt ({@code
 * usedAt} đặt có điều kiện ở {@link RetakeOverrideRepository#consume}).
 */
@Entity
@Immutable
@Table(name = "placement_retake_override")
public class RetakeOverride {

  @Id private UUID id;

  @Column(name = "student_id", nullable = false)
  private UUID studentId;

  @Column(name = "granted_by", nullable = false)
  private UUID grantedBy;

  @Column(name = "granted_at", nullable = false)
  private Instant grantedAt;

  @Column(name = "used_at")
  private Instant usedAt;

  protected RetakeOverride() {}

  public UUID getStudentId() {
    return studentId;
  }

  public UUID getGrantedBy() {
    return grantedBy;
  }

  public Instant getGrantedAt() {
    return grantedAt;
  }

  public Instant getUsedAt() {
    return usedAt;
  }
}
