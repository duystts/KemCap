package com.englishplatform.shared.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Adapter đĩa local: chặn thoát thư mục gốc, ghi tạm rồi đổi tên (NFR-PORT-01, SEC-08). */
class LocalDiskFileStorageTest extends FileStorageContractTest {

  @TempDir Path root;

  private LocalDiskFileStorage storage;

  @Override
  protected FileStorage storage() {
    if (storage == null) {
      storage = new LocalDiskFileStorage(new StorageProperties(root.toString()));
    }
    return storage;
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "../ngoai.mp3",
        "a/../../ngoai.mp3",
        "..",
        "/etc/passwd",
        "C:/Windows/x.mp3",
        "a\\b.mp3",
        "",
        " "
      })
  void rejectsUnsafeKeys(String key) {
    assertThatThrownBy(
            () -> storage().put(key, new ByteArrayInputStream(AUDIO), AUDIO.length, "audio/mpeg"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> storage().open(key)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> storage().delete(key)).isInstanceOf(IllegalArgumentException.class);
  }

  @org.junit.jupiter.api.Test
  void leavesNoTemporaryFileAfterPut() throws IOException {
    putAudio("test-media/b.mp3");

    List<Path> files;
    try (Stream<Path> walk = Files.walk(root)) {
      files = walk.filter(Files::isRegularFile).toList();
    }
    assertThat(files).containsExactly(root.resolve("test-media").resolve("b.mp3"));
  }
}
