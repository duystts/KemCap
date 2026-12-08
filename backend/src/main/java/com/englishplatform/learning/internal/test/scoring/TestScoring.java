package com.englishplatform.learning.internal.test.scoring;

import com.englishplatform.learning.internal.test.authoring.QuestionType;
import com.englishplatform.learning.internal.test.authoring.Skill;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Chấm điểm thuần, không I/O (FR-S10, FR-S17, R-14, NFR-REL-01). Mọi phép tính bằng {@link
 * BigDecimal}. Dùng chung cho chấm thử (U3), nộp bài và chấm tay (U5), bài được giao (U8).
 */
public final class TestScoring {

  private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

  private TestScoring() {}

  /** Đầu vào chấm cho một câu; {@code correctOptionIds} rỗng với tự luận. */
  public record Question(
      UUID id, QuestionType type, Skill skill, BigDecimal points, Set<UUID> correctOptionIds) {}

  /**
   * @param selections lựa chọn của người làm theo câu (thiếu = bỏ trống)
   * @param essayPoints điểm tự luận đã chấm (thiếu = chưa chấm)
   */
  public static ScoringResult score(
      List<Question> questions,
      Map<UUID, Set<UUID>> selections,
      Map<UUID, BigDecimal> essayPoints,
      CefrBands bands) {
    Map<UUID, BigDecimal> perQuestion = new LinkedHashMap<>();
    Map<Skill, BigDecimal[]> bySkill = new EnumMap<>(Skill.class); // earned, max
    Map<Skill, Boolean> skillPending = new EnumMap<>(Skill.class);
    BigDecimal score = BigDecimal.ZERO;
    BigDecimal maxScore = BigDecimal.ZERO;
    BigDecimal gradedMax = BigDecimal.ZERO;
    boolean pending = false;

    for (Question q : questions) {
      BigDecimal earned = earned(q, selections, essayPoints);
      perQuestion.put(q.id(), earned);
      BigDecimal[] acc =
          bySkill.computeIfAbsent(
              q.skill(), s -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
      acc[1] = acc[1].add(q.points());
      maxScore = maxScore.add(q.points());
      if (earned == null) {
        pending = true;
        skillPending.put(q.skill(), true);
      } else {
        acc[0] = acc[0].add(earned);
        score = score.add(earned);
        gradedMax = gradedMax.add(q.points());
      }
    }

    List<SkillResult> skills = new ArrayList<>();
    for (Map.Entry<Skill, BigDecimal[]> e : bySkill.entrySet()) {
      BigDecimal earned = e.getValue()[0];
      BigDecimal max = e.getValue()[1];
      boolean skillIsPending = skillPending.getOrDefault(e.getKey(), false);
      CefrLevel cefr =
          skillIsPending || max.signum() == 0 ? null : bands.levelOf(percent(earned, max));
      skills.add(new SkillResult(e.getKey(), earned, max, skillIsPending, cefr));
    }

    CefrLevel overall = gradedMax.signum() == 0 ? null : bands.levelOf(percent(score, gradedMax));
    BigDecimal score10 = pending || maxScore.signum() == 0 ? null : score10(score, maxScore);
    return new ScoringResult(
        Collections.unmodifiableMap(perQuestion),
        List.copyOf(skills),
        score,
        maxScore,
        overall,
        score10,
        pending);
  }

  private static BigDecimal earned(
      Question q, Map<UUID, Set<UUID>> selections, Map<UUID, BigDecimal> essayPoints) {
    if (q.type() == QuestionType.ESSAY) {
      return essayPoints.get(q.id());
    }
    Set<UUID> chosen = selections.getOrDefault(q.id(), Set.of());
    boolean full =
        switch (q.type()) {
          case SINGLE_CHOICE -> chosen.size() == 1 && q.correctOptionIds().containsAll(chosen);
          case MULTI_CHOICE -> !chosen.isEmpty() && chosen.equals(q.correctOptionIds());
          case ESSAY -> false;
        };
    return full ? q.points() : BigDecimal.ZERO;
  }

  /**
   * Điểm chấm tay phải trong {@code 0..max} (FR-S18); ngoài khoảng (hoặc thiếu) → 422 {@code
   * POINTS_OUT_OF_RANGE}.
   */
  public static void requirePointsInRange(BigDecimal points, BigDecimal max) {
    if (points == null || max == null || points.signum() < 0 || points.compareTo(max) > 0) {
      throw new BusinessException(ErrorCode.POINTS_OUT_OF_RANGE);
    }
  }

  /** {@code round(earned / max × 100, 2)} HALF_UP. */
  public static BigDecimal percent(BigDecimal earned, BigDecimal max) {
    return earned.multiply(HUNDRED).divide(max, 2, RoundingMode.HALF_UP);
  }

  /** Thang 0–10 làm tròn 0,1 HALF_UP (R-14). */
  public static BigDecimal score10(BigDecimal score, BigDecimal max) {
    return score.multiply(BigDecimal.TEN).divide(max, 1, RoundingMode.HALF_UP);
  }
}
