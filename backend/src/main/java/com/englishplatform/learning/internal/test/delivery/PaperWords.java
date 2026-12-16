package com.englishplatform.learning.internal.test.delivery;

import com.englishplatform.learning.internal.test.authoring.TestGroup;
import com.englishplatform.learning.internal.test.authoring.TestOption;
import com.englishplatform.learning.internal.test.authoring.TestQuestion;
import com.englishplatform.learning.internal.test.authoring.TestVersion;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Từ tiếng Anh "đã hiển thị" cho người làm (R-21): tách từ nội dung câu, lựa chọn và đoạn đọc của
 * phiên bản; viết thường, bỏ dấu câu. Chỉ lấy chữ Latin không dấu nên phần hướng dẫn tiếng Việt có
 * dấu không làm sai mức từ vựng.
 */
final class PaperWords {

  /**
   * Chữ Latin không dấu, nối bằng nháy; không dính chữ cái khác ở hai đầu, nên {@code café} hay
   * {@code Việt} bị bỏ hẳn thay vì cắt thành {@code caf}, {@code Vi}. Gạch nối tách thành hai từ
   * ({@code well-known} → {@code well}, {@code known}). FE dùng đúng regex này ({@code
   * wordTokens.ts}, review B3b F5).
   */
  private static final Pattern WORD =
      Pattern.compile("(?<!\\p{L})[A-Za-z]+(?:['’][A-Za-z]+)*(?!\\p{L})");

  /** Từ người làm gửi lên: chữ cái (mọi ngôn ngữ), có thể nối bằng nháy hoặc gạch nối. */
  static final Pattern MARKED_WORD = Pattern.compile("\\p{L}+(?:['-]\\p{L}+)*");

  private PaperWords() {}

  static Set<String> of(TestVersion version) {
    return of(version, null);
  }

  static Set<String> of(TestVersion version, Set<java.util.UUID> allowedQuestionIds) {
    Set<String> words = new LinkedHashSet<>();
    for (TestGroup g : version.getGroups()) {
      boolean hasSelectedQuestion = false;
      for (TestQuestion q : g.getQuestions()) {
        if (allowedQuestionIds != null && !allowedQuestionIds.contains(q.getId())) {
          continue;
        }
        hasSelectedQuestion = true;
        addTokens(q.getPrompt(), words);
        for (TestOption o : q.getOptions()) {
          addTokens(o.getText(), words);
        }
      }
      if (hasSelectedQuestion) {
        addTokens(g.getPassage(), words);
      }
    }
    return words;
  }

  static Set<String> tokens(String text) {
    Set<String> words = new LinkedHashSet<>();
    addTokens(text, words);
    return words;
  }

  private static void addTokens(String text, Set<String> into) {
    if (text == null || text.isBlank()) {
      return;
    }
    Matcher m = WORD.matcher(text);
    while (m.find()) {
      into.add(normalize(m.group()));
    }
  }

  /**
   * Dạng chuẩn của một từ: viết thường, nháy cong thành nháy thẳng, bỏ dấu câu hai đầu; rỗng khi
   * không còn chữ.
   */
  static String normalize(String word) {
    if (word == null) {
      return "";
    }
    String w = word.strip().replace('’', '\'').toLowerCase(Locale.ROOT);
    int start = 0;
    int end = w.length();
    while (start < end && !Character.isLetter(w.charAt(start))) {
      start++;
    }
    while (end > start && !Character.isLetter(w.charAt(end - 1))) {
      end--;
    }
    return w.substring(start, end);
  }
}
