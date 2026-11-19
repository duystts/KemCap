package com.englishplatform.learning.internal.test.authoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Kiểm cả đuôi tệp lẫn magic bytes (NFR-SEC-08): chỉ mp3/m4a/wav/webm; chỉ đọc ≤ 16 byte đầu. */
class AudioFileInspectorTest {

  private static byte[] withTail(byte[] head) {
    return Arrays.copyOf(head, 4096);
  }

  private static byte[] ascii(String s) {
    return s.getBytes(StandardCharsets.US_ASCII);
  }

  private static String inspect(String name, byte[] content) {
    return AudioFileInspector.inspect(name, new ByteArrayInputStream(content));
  }

  private static void assertRejected(String name, byte[] content) {
    assertThatThrownBy(() -> inspect(name, content))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> assertThat(e.code()).isEqualTo(ErrorCode.FILE_TYPE_NOT_ALLOWED));
  }

  @Test
  void mp3WithId3Tag() {
    assertThat(inspect("bai-nghe.mp3", withTail(ascii("ID3\u0004\u0000")))).isEqualTo("audio/mpeg");
  }

  @Test
  void mp3WithMpegFrameSync() {
    byte[] frame = {(byte) 0xFF, (byte) 0xFB, (byte) 0x90, 0x64};
    assertThat(inspect("A.MP3", withTail(frame))).isEqualTo("audio/mpeg");
  }

  @Test
  void m4aWithFtypAtByteFour() {
    byte[] head = new byte[12];
    System.arraycopy(ascii("ftypM4A "), 0, head, 4, 8);
    head[3] = 0x20;
    assertThat(inspect("clip.m4a", withTail(head))).isEqualTo("audio/mp4");
  }

  @Test
  void wavWithRiffWave() {
    byte[] head = new byte[12];
    System.arraycopy(ascii("RIFF"), 0, head, 0, 4);
    System.arraycopy(ascii("WAVE"), 0, head, 8, 4);
    assertThat(inspect("clip.wav", withTail(head))).isEqualTo("audio/wav");
  }

  @Test
  void webmWithEbmlHeader() {
    byte[] head = {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, (byte) 0x9F};
    assertThat(inspect("ghi-am.webm", withTail(head))).isEqualTo("audio/webm");
  }

  @Test
  void exeRenamedToMp3IsRejected() {
    assertRejected("virus.mp3", withTail(ascii("MZ\u0090\u0000")));
  }

  @Test
  void wavBytesWithMp3ExtensionAreRejected() {
    byte[] head = new byte[12];
    System.arraycopy(ascii("RIFF"), 0, head, 0, 4);
    System.arraycopy(ascii("WAVE"), 0, head, 8, 4);
    assertRejected("clip.mp3", withTail(head));
  }

  @Test
  void riffWithoutWaveIsRejected() {
    byte[] head = new byte[12];
    System.arraycopy(ascii("RIFF"), 0, head, 0, 4);
    System.arraycopy(ascii("AVI "), 0, head, 8, 4);
    assertRejected("clip.wav", withTail(head));
  }

  @ParameterizedTest
  @ValueSource(strings = {"clip.ogg", "clip.flac", "clip", "clip.", "clip.mp3.exe", ".mp3x"})
  void unsupportedExtensionIsRejected(String name) {
    assertRejected(name, withTail(ascii("ID3\u0004\u0000")));
  }

  @Test
  void missingNameIsRejected() {
    assertRejected(null, withTail(ascii("ID3\u0004\u0000")));
  }

  @Test
  void tooShortContentIsRejected() {
    assertRejected("a.mp3", new byte[] {0x49});
    assertRejected("a.m4a", ascii("1234fty"));
  }

  @Test
  void readsAtMostSixteenBytes() {
    ByteArrayInputStream in = new ByteArrayInputStream(withTail(ascii("ID3\u0004\u0000")));
    AudioFileInspector.inspect("a.mp3", in);
    assertThat(in.available()).isEqualTo(4096 - 16);
  }
}
