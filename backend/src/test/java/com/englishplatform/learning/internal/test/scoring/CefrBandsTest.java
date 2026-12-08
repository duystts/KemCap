package com.englishplatform.learning.internal.test.scoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** Bảng ngưỡng CEFR: 5 cận dưới của A2, B1, B2, C1, C2, tăng ngặt trong 0–100 (S-US2.13). */
class CefrBandsTest {

  @Test
  void defaultIsTwentyFortySixtySeventyFiveNinety() {
    assertThat(CefrBands.DEFAULT.toArray()).containsExactly(20, 40, 60, 75, 90);
    assertThat(CefrBands.DEFAULT.isAscending()).isTrue();
  }

  @Test
  void validArray() {
    assertThat(CefrBands.isValid(new int[] {10, 30, 50, 70, 100})).isTrue();
    assertThat(CefrBands.isValid(new int[] {0, 1, 2, 3, 4})).isTrue();
  }

  @Test
  void wrongLengthIsInvalid() {
    assertThat(CefrBands.isValid(new int[] {20, 40, 60, 75})).isFalse();
    assertThat(CefrBands.isValid(new int[] {20, 40, 60, 75, 90, 95})).isFalse();
    assertThat(CefrBands.isValid(new int[] {})).isFalse();
    assertThat(CefrBands.isValid(null)).isFalse();
  }

  @Test
  void notStrictlyAscendingIsInvalid() {
    assertThat(CefrBands.isValid(new int[] {20, 40, 40, 75, 90})).isFalse();
    assertThat(CefrBands.isValid(new int[] {20, 60, 40, 75, 90})).isFalse();
    assertThat(new CefrBands(90, 75, 60, 40, 20).isAscending()).isFalse();
  }

  @Test
  void outOfRangeIsInvalid() {
    assertThat(CefrBands.isValid(new int[] {-1, 40, 60, 75, 90})).isFalse();
    assertThat(CefrBands.isValid(new int[] {20, 40, 60, 75, 101})).isFalse();
  }

  @Test
  void ofRejectsWrongLength() {
    assertThatThrownBy(() -> CefrBands.of(new int[] {1, 2, 3}))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void ofKeepsOrder() {
    assertThat(CefrBands.of(new int[] {25, 45, 65, 80, 95}))
        .isEqualTo(new CefrBands(25, 45, 65, 80, 95));
  }
}
