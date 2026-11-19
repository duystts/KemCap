package com.englishplatform.shared.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * Hợp đồng chung của port {@link FileStorage}: mọi adapter phải qua cùng bộ test này (NFR-PORT-01).
 * Lớp con chỉ cung cấp adapter cần kiểm.
 */
abstract class FileStorageContractTest {

  protected abstract FileStorage storage();

  protected static final byte[] AUDIO = "ID3-giả-lập-âm-thanh".getBytes(StandardCharsets.UTF_8);

  protected StoredFile putAudio(String key) {
    return storage().put(key, new ByteArrayInputStream(AUDIO), AUDIO.length, "audio/mpeg");
  }

  @Test
  void putThenOpenReturnsSameBytes() throws Exception {
    StoredFile stored = putAudio("test-media/a1.mp3");

    assertThat(stored.key()).isEqualTo("test-media/a1.mp3");
    assertThat(stored.size()).isEqualTo(AUDIO.length);
    assertThat(stored.contentType()).isEqualTo("audio/mpeg");
    try (InputStream in = storage().open("test-media/a1.mp3").getInputStream()) {
      assertThat(in.readAllBytes()).isEqualTo(AUDIO);
    }
  }

  @Test
  void putOverwritesExistingKey() throws Exception {
    putAudio("k.mp3");
    byte[] other = {1, 2, 3};
    storage().put("k.mp3", new ByteArrayInputStream(other), other.length, "audio/wav");

    try (InputStream in = storage().open("k.mp3").getInputStream()) {
      assertThat(in.readAllBytes()).isEqualTo(other);
    }
  }

  @Test
  void openMissingKeyThrowsNotFound() {
    assertThatThrownBy(() -> storage().open("khong-co.mp3"))
        .isInstanceOfSatisfying(
            BusinessException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
  }

  @Test
  void deleteThenOpenThrowsNotFound() {
    putAudio("xoa.mp3");
    storage().delete("xoa.mp3");

    assertThatThrownBy(() -> storage().open("xoa.mp3"))
        .isInstanceOfSatisfying(
            BusinessException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
  }

  @Test
  void deleteMissingKeyIsNoOp() {
    assertThatCode(() -> storage().delete("chua-tung-co.mp3")).doesNotThrowAnyException();
  }
}
