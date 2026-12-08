package com.englishplatform.learning.internal.test.vocab;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;

/**
 * Quy tắc tra mức từ (R-21), hàm thuần: viết thường rồi tra nguyên dạng; không thấy thì lần lượt bỏ
 * đuôi {@code s}, {@code es}, {@code ed}, {@code ing} (dạng gốc còn ít nhất 2 chữ); không thấy →
 * {@link VocabLevel#ABOVE_B2}.
 */
public final class VocabLookup {

  private static final List<String> SUFFIXES = List.of("s", "es", "ed", "ing");
  private static final int MIN_STEM = 2;

  private VocabLookup() {}

  public static String normalize(String word) {
    return word == null ? "" : word.strip().toLowerCase(Locale.ROOT);
  }

  /** Các dạng sẽ tra, theo thứ tự ưu tiên. */
  static List<String> candidates(String word) {
    String w = normalize(word);
    List<String> result = new ArrayList<>();
    if (w.isEmpty()) {
      return result;
    }
    result.add(w);
    for (String suffix : SUFFIXES) {
      if (w.endsWith(suffix) && w.length() - suffix.length() >= MIN_STEM) {
        String stem = w.substring(0, w.length() - suffix.length());
        if (!result.contains(stem)) {
          result.add(stem);
        }
      }
    }
    return result;
  }

  public static VocabLevel levelOf(String word, Function<String, Optional<VocabLevel>> dictionary) {
    for (String candidate : candidates(word)) {
      Optional<VocabLevel> level = dictionary.apply(candidate);
      if (level.isPresent()) {
        return level.get();
      }
    }
    return VocabLevel.ABOVE_B2;
  }
}
