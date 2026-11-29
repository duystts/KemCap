package com.englishplatform.learning.internal.test.delivery;

import com.englishplatform.learning.internal.test.authoring.Skill;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/**
 * Kết quả một kỹ năng của lượt làm (FR-S17). Chỉ đọc qua JPA; ghi bằng {@link AttemptResultWriter}.
 * {@code cefr}: {@code A1}…{@code C2}, {@code BELOW_A1}, null khi {@code pending}.
 */
@Entity
@Immutable
@Table(name = "test_attempt_skill")
public class AttemptSkill {

  @Id private UUID id;

  @Column(name = "attempt_id", nullable = false)
  private UUID attemptId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private Skill skill;

  @Column(nullable = false, precision = 8, scale = 2)
  private BigDecimal earned;

  @Column(nullable = false, precision = 8, scale = 2)
  private BigDecimal max;

  @Column(nullable = false)
  private boolean pending;

  @Column(length = 8)
  private String cefr;

  protected AttemptSkill() {}

  public UUID getAttemptId() {
    return attemptId;
  }

  public Skill getSkill() {
    return skill;
  }

  public BigDecimal getEarned() {
    return earned;
  }

  public BigDecimal getMax() {
    return max;
  }

  public boolean isPending() {
    return pending;
  }

  public String getCefr() {
    return cefr;
  }
}
