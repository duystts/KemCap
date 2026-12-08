package com.englishplatform.learning.internal.assignment;

import com.englishplatform.shared.web.BusinessException;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** Điểm bài tập 0–10, bước 0,5 (BUG-TCH-001); cột {@code submission.score NUMERIC(3,1)}. */
final class AssignmentScore {

  static final String MESSAGE = "Điểm từ 0 đến 10, bước 0,5";
  private static final BigDecimal MAX = BigDecimal.TEN;
  private static final BigDecimal TWO = BigDecimal.valueOf(2);

  private AssignmentScore() {}

  /** Trả điểm đã chuẩn hóa scale 1 (8 → 8.0, 8.50 → 8.5); sai khoảng hoặc sai bước → 400. */
  static BigDecimal validate(BigDecimal score) {
    if (score == null
        || score.signum() < 0
        || score.compareTo(MAX) > 0
        || score.multiply(TWO).stripTrailingZeros().scale() > 0) {
      throw BusinessException.validation("score", MESSAGE);
    }
    // bội số của 0,5 nên đổi scale về 1 không làm tròn
    return score.setScale(1, RoundingMode.UNNECESSARY);
  }
}
