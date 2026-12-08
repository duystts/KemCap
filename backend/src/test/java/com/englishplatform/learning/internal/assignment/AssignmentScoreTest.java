package com.englishplatform.learning.internal.assignment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** BUG-TCH-001: điểm bài tập 0–10, bước 0,5. */
class AssignmentScoreTest {

  @ParameterizedTest
  @ValueSource(strings = {"0", "0.5", "6.5", "8.5", "8.50", "10", "10.0"})
  void acceptsHalfSteps(String value) {
    BigDecimal score = AssignmentScore.validate(new BigDecimal(value));
    assertThat(score.scale()).isEqualTo(1);
    assertThat(score).isEqualByComparingTo(value);
  }

  @ParameterizedTest
  @ValueSource(strings = {"8.3", "8.25", "10.5", "11", "-0.5", "-1", "0.1"})
  void rejectsOtherValues(String value) {
    assertThatThrownBy(() -> AssignmentScore.validate(new BigDecimal(value)))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> {
              assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED);
              assertThat(e.errors())
                  .singleElement()
                  .satisfies(
                      f -> {
                        assertThat(f.field()).isEqualTo("score");
                        assertThat(f.message()).isEqualTo("Điểm từ 0 đến 10, bước 0,5");
                      });
            });
  }

  @Test
  void rejectsNull() {
    assertThatThrownBy(() -> AssignmentScore.validate(null)).isInstanceOf(BusinessException.class);
  }
}
