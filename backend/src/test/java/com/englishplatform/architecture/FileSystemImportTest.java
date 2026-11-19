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
      List.of("identity", "catalog", "learning", "billing", "notification", "scheduling");

  /**
   * Review U1 F3: bắt cả import thường, import wildcard ({@code java.nio.file.*}) lẫn tên đầy đủ
   * dùng thẳng trong code, và các lớp đọc/ghi tệp của {@code java.io}.
   */
  private static final Pattern FORBIDDEN =
      Pattern.compile(
          "\\bjava\\.(nio\\.file\\b|io\\.(File|FileInputStream|FileOutputStream|RandomAccessFile"
              + "|FileReader|FileWriter)\\b)");

  @Test
  void patternCatchesWildcardAndFullyQualifiedUse() {
    assertThat(FORBIDDEN.matcher("import java.nio.file.*;").find()).isTrue();
    assertThat(FORBIDDEN.matcher("import java.nio.file.Files;").find()).isTrue();
    assertThat(FORBIDDEN.matcher("var p = java.nio.file.Path.of(x);").find()).isTrue();
    assertThat(FORBIDDEN.matcher("new java.io.FileInputStream(f)").find()).isTrue();
    assertThat(FORBIDDEN.matcher("import java.io.File;").find()).isTrue();
    assertThat(FORBIDDEN.matcher("import java.io.InputStream;").find()).isFalse();
    assertThat(FORBIDDEN.matcher("import java.io.IOException;").find()).isFalse();
  }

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
