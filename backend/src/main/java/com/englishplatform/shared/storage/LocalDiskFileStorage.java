package com.englishplatform.shared.storage;

import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/**
 * Adapter đĩa local (mặc định): tệp nằm dưới {@code app.storage.local-dir}. Ghi vào tệp tạm cùng
 * thư mục rồi đổi tên nguyên tử để người đọc không thấy tệp ghi dở (002 R-04, NFR-PORT-01).
 */
@Component
@ConditionalOnProperty(name = "app.providers.storage", havingValue = "local", matchIfMissing = true)
public class LocalDiskFileStorage implements FileStorage {

  private final Path root;

  public LocalDiskFileStorage(StorageProperties properties) {
    this.root = Path.of(properties.localDir()).toAbsolutePath().normalize();
  }

  /** Đường dẫn thật của key; chặn thêm lần nữa nếu sau chuẩn hóa vẫn ra ngoài thư mục gốc. */
  private Path resolve(String key) {
    Path path = root.resolve(FileStorage.requireSafeKey(key)).normalize();
    if (!path.startsWith(root) || path.equals(root)) {
      throw new IllegalArgumentException("Key tệp nằm ngoài thư mục lưu trữ");
    }
    return path;
  }

  @Override
  public StoredFile put(String key, InputStream in, long size, String contentType) {
    Path target = resolve(key);
    Path tmp = null;
    try {
      Files.createDirectories(target.getParent());
      tmp = Files.createTempFile(target.getParent(), ".upload-", ".tmp");
      long written =
          Files.copy(FileStorage.limited(in, size), tmp, StandardCopyOption.REPLACE_EXISTING);
      Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      tmp = null;
      return new StoredFile(key, written, contentType);
    } catch (IOException e) {
      throw new UncheckedIOException("Không ghi được tệp", e);
    } finally {
      if (tmp != null) {
        try {
          Files.deleteIfExists(tmp);
        } catch (IOException ignored) {
          // tệp tạm sót lại không ảnh hưởng dữ liệu; lần dọn sau sẽ xóa
        }
      }
    }
  }

  @Override
  public Resource open(String key) {
    Path path = resolve(key);
    if (!Files.isRegularFile(path)) {
      throw new BusinessException(ErrorCode.NOT_FOUND);
    }
    return new FileSystemResource(path);
  }

  @Override
  public void delete(String key) {
    try {
      Files.deleteIfExists(resolve(key));
    } catch (IOException e) {
      throw new UncheckedIOException("Không xóa được tệp", e);
    }
  }
}
