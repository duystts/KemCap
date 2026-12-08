package com.englishplatform.shared.storage;

import java.io.InputStream;
import org.springframework.core.io.Resource;

/**
 * Port lưu tệp (constitution II, 002 R-04). Adapter chọn bằng {@code app.providers.storage}: {@code
 * local} (đĩa, mặc định) hoặc {@code fake} (bộ nhớ, test). S3/R2 là adapter giai đoạn sau. Nghiệp
 * vụ chỉ dùng interface này, không import API hệ thống tệp (NFR-PORT-01).
 *
 * <p>Key là đường dẫn tương đối dùng {@code /} (vd. {@code test-media/<uuid>}); key rỗng, tuyệt
 * đối, chứa {@code ..} hoặc {@code \} bị từ chối bằng {@link IllegalArgumentException}. Loại nội
 * dung do module gọi lưu cùng bản ghi của mình.
 */
public interface FileStorage {

  /** Trần một tệp: 20 MB, cùng giới hạn multipart (FR-S13). */
  long MAX_FILE_BYTES = 20L * 1024 * 1024;

  /**
   * Ghi (hoặc ghi đè) tệp; {@code size} là kích thước khai báo ({@code < 0} = không biết), kết quả
   * trả kích thước thật. Đọc được nhiều byte hơn {@code size} hoặc hơn {@link #MAX_FILE_BYTES} thì
   * ném {@code BusinessException(FILE_TOO_LARGE)} và không giữ tệp.
   */
  StoredFile put(String key, InputStream in, long size, String contentType);

  /** Bọc luồng đầu vào để adapter đếm byte thật (dùng chung cho mọi adapter). */
  static InputStream limited(InputStream in, long declaredSize) {
    return new SizeLimitedInputStream(in, declaredSize);
  }

  /** Mở tệp để đọc/stream; không có thì {@code BusinessException(NOT_FOUND)}. */
  Resource open(String key);

  /** Xóa tệp; key không tồn tại thì không làm gì. */
  void delete(String key);

  /** Kiểm key an toàn, dùng chung cho mọi adapter. */
  static String requireSafeKey(String key) {
    if (key == null || key.isBlank()) {
      throw new IllegalArgumentException("Key tệp không được rỗng");
    }
    if (key.indexOf('\\') >= 0
        || key.startsWith("/")
        || key.matches("^[A-Za-z]:.*")
        || key.indexOf('\0') >= 0) {
      throw new IllegalArgumentException("Key tệp phải là đường dẫn tương đối dùng '/'");
    }
    for (String segment : key.split("/", -1)) {
      if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) {
        throw new IllegalArgumentException("Key tệp chứa đoạn đường dẫn không hợp lệ");
      }
    }
    return key;
  }
}
