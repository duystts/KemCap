package com.englishplatform.learning.internal.test.authoring;

import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;

/**
 * Nhận diện tệp âm thanh bằng đuôi tệp <b>và</b> magic bytes, chỉ đọc tối đa 16 byte đầu
 * (NFR-SEC-08): mp3 (ID3 hoặc khung MPEG {@code FF Ex/Fx}), m4a ({@code ftyp} ở byte 4), wav
 * ({@code RIFF....WAVE}), webm (EBML {@code 1A 45 DF A3}). Sai → 422 {@code FILE_TYPE_NOT_ALLOWED}.
 */
public final class AudioFileInspector {

  static final int HEADER_BYTES = 16;

  private AudioFileInspector() {}

  /** Trả loại nội dung chuẩn để lưu cùng bản ghi (không tin {@code Content-Type} của client). */
  public static String inspect(String originalName, InputStream in) {
    String ext = extension(originalName);
    byte[] head;
    try {
      head = in.readNBytes(HEADER_BYTES);
    } catch (IOException e) {
      throw new UncheckedIOException("Không đọc được tệp tải lên", e);
    }
    boolean ok =
        switch (ext) {
          case "mp3" -> isMp3(head);
          case "m4a" -> startsWith(head, 4, "ftyp");
          case "wav" -> startsWith(head, 0, "RIFF") && startsWith(head, 8, "WAVE");
          case "webm" ->
              head.length >= 4
                  && Arrays.equals(
                      Arrays.copyOf(head, 4), new byte[] {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3});
          default -> false;
        };
    if (!ok) {
      throw new BusinessException(ErrorCode.FILE_TYPE_NOT_ALLOWED);
    }
    return switch (ext) {
      case "mp3" -> "audio/mpeg";
      case "m4a" -> "audio/mp4";
      case "wav" -> "audio/wav";
      default -> "audio/webm";
    };
  }

  private static String extension(String name) {
    if (name == null) {
      return "";
    }
    int dot = name.lastIndexOf('.');
    return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
  }

  private static boolean isMp3(byte[] head) {
    if (startsWith(head, 0, "ID3")) {
      return true;
    }
    return head.length >= 2 && (head[0] & 0xFF) == 0xFF && (head[1] & 0xE0) == 0xE0;
  }

  private static boolean startsWith(byte[] head, int offset, String ascii) {
    byte[] expected = ascii.getBytes(StandardCharsets.US_ASCII);
    if (head.length < offset + expected.length) {
      return false;
    }
    return Arrays.equals(Arrays.copyOfRange(head, offset, offset + expected.length), expected);
  }
}
