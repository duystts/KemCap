package com.englishplatform.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Code nghiệp vụ không làm việc trực tiếp với hệ thống tệp; chỉ adapter trong {@code
 * shared/storage} được làm (constitution II, 002 NFR-PORT-01).
 */
class FileSystemImportTest {

  private static final Path ROOT = Path.of("src/main/java/com/englishplatform");
  private static final List<String> BUSINESS_MODULES =
      List.of("identity", "catalog", "learning", "billing", "notification");
  private static final Pattern FORBIDDEN =
      Pattern.compile(
          "^\\s*import\\s+(static\\s+)?java\\.(nio\\.file\\.|io\\.File\\b)", Pattern.MULTILINE);

  @Test
  void businessModulesDoNotImportFileSystemApis() throws IOException {
    List<String> offenders = new ArrayList<>();
    for (String module : BUSINESS_MODULES) {
      Path dir = ROOT.resolve(module);
      assertThat(dir).isDirectory();
      try (Stream<Path> files = Files.walk(dir)) {
        for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
          if (FORBIDDEN.matcher(Files.readString(file, StandardCharsets.UTF_8)).find()) {
            offenders.add(ROOT.relativize(file).toString());
          }
        }
      }
    }
    assertThat(offenders).isEmpty();
  }
}
