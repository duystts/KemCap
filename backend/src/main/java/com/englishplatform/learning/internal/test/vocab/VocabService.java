package com.englishplatform.learning.internal.test.vocab;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * Mức CEFR của từ theo danh sách CEFR-J trong {@code vocab_word} (FR-S30, R-21). Danh sách nhỏ (~7
 * nghìn từ) và không đổi khi chạy nên nạp vào bộ nhớ ở lần tra đầu tiên.
 */
@Service
public class VocabService {

  private final VocabWordRepository words;
  private volatile Map<String, VocabLevel> dictionary;

  VocabService(VocabWordRepository words) {
    this.words = words;
  }

  /** Mức của một từ; không có trong danh sách (kể cả sau khi bỏ đuôi) → {@code ABOVE_B2}. */
  public VocabLevel levelOf(String word) {
    Map<String, VocabLevel> dict = dictionary();
    return VocabLookup.levelOf(word, w -> Optional.ofNullable(dict.get(w)));
  }

  /** Mức của nhiều từ; khóa là dạng đã chuẩn hóa (viết thường, bỏ khoảng trắng hai đầu). */
  public Map<String, VocabLevel> levelsOf(Collection<String> input) {
    Map<String, VocabLevel> result = new LinkedHashMap<>();
    for (String w : input) {
      String key = VocabLookup.normalize(w);
      if (!key.isEmpty()) {
        result.computeIfAbsent(key, this::levelOf);
      }
    }
    return result;
  }

  public int size() {
    return dictionary().size();
  }

  private Map<String, VocabLevel> dictionary() {
    Map<String, VocabLevel> d = dictionary;
    if (d == null) {
      synchronized (this) {
        d = dictionary;
        if (d == null) {
          d = load();
          dictionary = d;
        }
      }
    }
    return d;
  }

  private Map<String, VocabLevel> load() {
    return words.findAll().stream()
        .collect(
            Collectors.toUnmodifiableMap(
                VocabWord::getWord, w -> toLevel(w.getCefr()), (a, b) -> a));
  }

  /** Danh sách chỉ có A1–B2; mức khác (nếu sau này nạp thêm C1/C2) tính là trên B2. */
  private static VocabLevel toLevel(String cefr) {
    return switch (cefr) {
      case "A1" -> VocabLevel.A1;
      case "A2" -> VocabLevel.A2;
      case "B1" -> VocabLevel.B1;
      case "B2" -> VocabLevel.B2;
      default -> VocabLevel.ABOVE_B2;
    };
  }
}
