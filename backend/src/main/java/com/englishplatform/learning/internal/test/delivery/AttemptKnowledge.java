package com.englishplatform.learning.internal.test.delivery;

import com.englishplatform.learning.internal.test.authoring.Knowledge;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** Điểm theo loại kiến thức của lượt làm (FR-S31a, R-20); ghi bằng {@link AttemptResultWriter}. */
@Entity
@Immutable
@Table(name = "test_attempt_knowledge")
public class AttemptKnowledge {

  @Id private UUID id;

  @Column(name = "attempt_id", nullable = false)
  private UUID attemptId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private Knowledge knowledge;

  @Column(nullable = false, precision = 8, scale = 2)
  private BigDecimal earned;

  @Column(nullable = false, precision = 8, scale = 2)
  private BigDecimal max;

  protected AttemptKnowledge() {}

  public UUID getAttemptId() {
    return attemptId;
  }

  public Knowledge getKnowledge() {
    return knowledge;
  }

  public BigDecimal getEarned() {
    return earned;
  }

  public BigDecimal getMax() {
    return max;
  }
}
