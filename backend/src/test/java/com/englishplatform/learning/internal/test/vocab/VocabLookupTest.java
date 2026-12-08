package com.englishplatform.learning.internal.test.vocab;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Tra mức CEFR của một từ (R-21): nguyên dạng viết thường, rồi bỏ đuôi {@code s}, {@code es},
 * {@code ed}, {@code ing}; không thấy → {@code ABOVE_B2}.
 */
class VocabLookupTest {

  private static final Map<String, VocabLevel> WORDS =
      Map.of(
          "book", VocabLevel.A1,
          "watch", VocabLevel.A1,
          "go", VocabLevel.A1,
          "play", VocabLevel.A1,
          "visit", VocabLevel.A2,
          "abandon", VocabLevel.B1,
          "abandoned", VocabLevel.B2,
          "bus", VocabLevel.A1,
          "us", VocabLevel.A1);

  private final List<String> asked = new ArrayList<>();

  private VocabLevel lookup(String word) {
    return VocabLookup.levelOf(
        word,
        w -> {
          asked.add(w);
          return Optional.ofNullable(WORDS.get(w));
        });
  }

  @ParameterizedTest
  @CsvSource({
    "book, A1",
    "Book, A1",
    "'  VISIT ', A2",
    "books, A1",
    "watches, A1",
    "goes, A1",
    "visited, A2",
    "playing, A1",
    "abandon, B1",
    "abandoned, B2",
    "bus, A1"
  })
  void findsWordOrSimpleStem(String word, VocabLevel expected) {
    assertThat(lookup(word)).isEqualTo(expected);
  }

  @Test
  void exactFormWinsOverStem() {
    // "abandoned" có trong danh sách (B2) → không lấy "abandon" (B1)
    assertThat(lookup("abandoned")).isEqualTo(VocabLevel.B2);
    assertThat(asked).containsExactly("abandoned");
  }

  @Test
  void stemsTriedInOrderSEsEdIng() {
    assertThat(lookup("xyzing")).isEqualTo(VocabLevel.ABOVE_B2);
    assertThat(asked).containsExactly("xyzing", "xyz");
    asked.clear();
    assertThat(lookup("foxes")).isEqualTo(VocabLevel.ABOVE_B2);
    assertThat(asked).containsExactly("foxes", "foxe", "fox");
    asked.clear();
    assertThat(lookup("walked")).isEqualTo(VocabLevel.ABOVE_B2);
    assertThat(asked).containsExactly("walked", "walk");
  }

  @Test
  void unknownWordIsAboveB2() {
    assertThat(lookup("serendipity")).isEqualTo(VocabLevel.ABOVE_B2);
  }

  @Test
  void blankOrNullIsAboveB2WithoutLookup() {
    assertThat(lookup(null)).isEqualTo(VocabLevel.ABOVE_B2);
    assertThat(lookup("   ")).isEqualTo(VocabLevel.ABOVE_B2);
    assertThat(asked).isEmpty();
  }

  @Test
  void stemShorterThanTwoLettersIsNotTried() {
    // "s" bỏ đuôi thành rỗng, "is" → "i": không tra dạng quá ngắn
    assertThat(lookup("is")).isEqualTo(VocabLevel.ABOVE_B2);
    assertThat(asked).containsExactly("is");
  }

  @Test
  void normalizedWordIsLowercaseStripped() {
    assertThat(VocabLookup.normalize("  Travel ")).isEqualTo("travel");
  }
}
