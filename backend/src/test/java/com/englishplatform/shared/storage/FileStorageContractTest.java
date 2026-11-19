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

  /** Review U1 F6: số byte thật vượt kích thước khai báo → từ chối, không để lại tệp. */
  @Test
  void putRejectsMoreBytesThanDeclared() {
    assertThatThrownBy(
            () ->
                storage()
                    .put(
                        "lon.mp3",
                        new ByteArrayInputStream(AUDIO),
                        AUDIO.length - 1L,
                        "audio/mpeg"))
        .isInstanceOfSatisfying(
            BusinessException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.FILE_TOO_LARGE));
    assertThatThrownBy(() -> storage().open("lon.mp3")).isInstanceOf(BusinessException.class);
  }

  @Test
  void putAcceptsFewerBytesThanDeclaredAndReportsRealSize() {
    StoredFile stored =
        storage().put("nho.mp3", new ByteArrayInputStream(AUDIO), AUDIO.length + 10L, "audio/mpeg");
    assertThat(stored.size()).isEqualTo(AUDIO.length);
  }

  /** Trần 20 MB của port, kể cả khi kích thước khai báo lớn hơn hoặc không biết (-1). */
  @Test
  void putRejectsMoreThanTwentyMegabytes() {
    int over = (int) FileStorage.MAX_FILE_BYTES + 1;
    for (long declared : new long[] {-1L, over + 100L}) {
      assertThatThrownBy(
              () ->
                  storage()
                      .put(
                          "qua-20mb.mp3", new ByteArrayInputStream(new byte[over]), declared, null))
          .isInstanceOfSatisfying(
              BusinessException.class,
              e -> assertThat(e.code()).isEqualTo(ErrorCode.FILE_TOO_LARGE));
    }
    assertThatThrownBy(() -> storage().open("qua-20mb.mp3")).isInstanceOf(BusinessException.class);
  }

  @Test
  void deleteMissingKeyIsNoOp() {
    assertThatCode(() -> storage().delete("chua-tung-co.mp3")).doesNotThrowAnyException();
  }
}
