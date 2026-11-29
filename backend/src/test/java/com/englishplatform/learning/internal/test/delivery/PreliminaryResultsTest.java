package com.englishplatform.learning.internal.test.delivery;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** Review B3b F7: thứ tự chủ đề yếu của khối sơ bộ so bằng BigDecimal, không double. */
class PreliminaryResultsTest {

  private static AttemptTopic topic(int wrong, int total) {
    AttemptTopic t = new AttemptTopic();
    ReflectionTestUtils.setField(t, "wrong", wrong);
    ReflectionTestUtils.setField(t, "total", total);
    return t;
  }

  @Test
  void weakestRatioFirstThenMoreWrongAnswers() {
    AttemptTopic half = topic(1, 2);
    AttemptTopic halfOfSix = topic(3, 6);
    AttemptTopic twoThirds = topic(2, 3);
    AttemptTopic all = topic(2, 2);
    assertThat(
            List.of(half, halfOfSix, twoThirds, all).stream()
                .sorted(PreliminaryResults.WEAKEST_FIRST)
                .toList())
        .containsExactly(all, twoThirds, halfOfSix, half);
  }
}
