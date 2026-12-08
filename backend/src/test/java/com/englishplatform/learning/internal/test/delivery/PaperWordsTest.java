package com.englishplatform.learning.internal.test.delivery;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * Review B3b F5: "từ đã hiển thị" (R-21) tách cùng quy tắc với FE ({@code wordTokens.ts}): chữ
 * Latin không dấu, nháy trong từ giữ nguyên, gạch nối tách thành hai từ, từ có chữ có dấu bỏ hẳn.
 */
class PaperWordsTest {

  @Test
  void splitsHyphenKeepsApostropheAndSkipsAccentedWords() {
    assertThat(PaperWords.tokens("A well-known café, Tom’s \"big\" day... Việt Nam 7:15"))
        .containsExactly("a", "well", "known", "tom's", "big", "day", "nam");
  }

  @Test
  void accentedLettersNeverYieldPartialWords() {
    assertThat(PaperWords.tokens("naïve résumé Đà Nẵng")).isEmpty();
  }
}
