package com.englishplatform.shared.storage;

import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Đếm byte thật khi adapter đọc; vượt {@code min(size khai báo, 20 MB)} thì ném {@code
 * FILE_TOO_LARGE} (review U1 F6). Kích thước khai báo âm = không biết, chỉ áp trần 20 MB.
 */
final class SizeLimitedInputStream extends FilterInputStream {

  private final long limit;
  private long count;

  SizeLimitedInputStream(InputStream in, long declaredSize) {
    super(in);
    this.limit =
        declaredSize < 0
            ? FileStorage.MAX_FILE_BYTES
            : Math.min(declaredSize, FileStorage.MAX_FILE_BYTES);
  }

  @Override
  public int read() throws IOException {
    int b = super.read();
    if (b >= 0) {
      add(1);
    }
    return b;
  }

  @Override
  public int read(byte[] buf, int off, int len) throws IOException {
    int n = super.read(buf, off, len);
    if (n > 0) {
      add(n);
    }
    return n;
  }

  @Override
  public long skip(long n) throws IOException {
    long skipped = super.skip(n);
    add(skipped);
    return skipped;
  }

  private void add(long n) {
    count += n;
    if (count > limit) {
      throw new BusinessException(ErrorCode.FILE_TOO_LARGE);
    }
  }
}
