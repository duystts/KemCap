package com.englishplatform.notification.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Cờ {@code essential} vượt qua chặn "chờ đồng ý người giám hộ" nên chỉ được dùng cho email xác
 * thực (002 NFR-SEC-10): đúng một lời gọi, nằm trong {@code IdentityNotificationListener} và gửi
 * template {@code verify-email}.
 */
class EssentialFlagUsageTest {

  private static final Path MAIN = Path.of("src/main/java");
  private static final Pattern CALL = Pattern.compile("\\bnotify\\s*\\(");
  private static final int ESSENTIAL_OVERLOAD_ARITY = 8;
  private static final int TEMPLATE_ARG = 4;

  @Test
  void essentialFlagIsUsedExactlyOnceAndOnlyForEmailVerification() throws IOException {
    List<String> essentialCalls = new ArrayList<>();
    try (Stream<Path> files = Files.walk(MAIN)) {
      for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
        String source = Files.readString(file, StandardCharsets.UTF_8);
        Matcher m = CALL.matcher(source);
        while (m.find()) {
          if (isDeclaration(source, m.start())) {
            continue;
          }
          List<String> args = arguments(source, m.end());
          if (args.size() == ESSENTIAL_OVERLOAD_ARITY && !"false".equals(args.getLast())) {
            essentialCalls.add(file.getFileName() + " " + args.get(TEMPLATE_ARG));
          }
        }
      }
    }

    assertThat(essentialCalls)
        .containsExactly("IdentityNotificationListener.java \"verify-email\"");
  }

  /** Bỏ qua khai báo phương thức ({@code void notify(}). */
  private static boolean isDeclaration(String source, int start) {
    String before = source.substring(Math.max(0, start - 20), start).stripTrailing();
    return before.endsWith("void");
  }

  /** Tách đối số cấp ngoài cùng của lời gọi bắt đầu ngay sau dấu {@code (}. */
  private static List<String> arguments(String source, int from) {
    List<String> args = new ArrayList<>();
    StringBuilder current = new StringBuilder();
    int depth = 0;
    boolean inString = false;
    for (int i = from; i < source.length(); i++) {
      char c = source.charAt(i);
      if (inString) {
        current.append(c);
        if (c == '\\') {
          current.append(source.charAt(++i));
        } else if (c == '"') {
          inString = false;
        }
        continue;
      }
      switch (c) {
        case '"' -> {
          inString = true;
          current.append(c);
        }
        case '(', '{', '[' -> {
          depth++;
          current.append(c);
        }
        case ')', '}', ']' -> {
          if (depth == 0) {
            if (!current.toString().isBlank()) {
              args.add(current.toString().strip());
            }
            return args;
          }
          depth--;
          current.append(c);
        }
        case ',' -> {
          if (depth == 0) {
            args.add(current.toString().strip());
            current.setLength(0);
          } else {
            current.append(c);
          }
        }
        default -> current.append(c);
      }
    }
    return args;
  }
}
