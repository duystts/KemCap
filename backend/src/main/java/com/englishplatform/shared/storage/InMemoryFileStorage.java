package com.englishplatform.shared.storage;

import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/** Adapter giả: giữ tệp trong bộ nhớ, dùng cho test ({@code app.providers.storage=fake}). */
@Component
@ConditionalOnProperty(name = "app.providers.storage", havingValue = "fake")
public class InMemoryFileStorage implements FileStorage {

  private final Map<String, byte[]> files = new ConcurrentHashMap<>();

  @Override
  public StoredFile put(String key, InputStream in, long size, String contentType) {
    FileStorage.requireSafeKey(key);
    try {
      byte[] bytes = FileStorage.limited(in, size).readAllBytes();
      files.put(key, bytes);
      return new StoredFile(key, bytes.length, contentType);
    } catch (IOException e) {
      throw new UncheckedIOException("Không đọc được nội dung tệp", e);
    }
  }

  @Override
  public Resource open(String key) {
    byte[] bytes = files.get(FileStorage.requireSafeKey(key));
    if (bytes == null) {
      throw new BusinessException(ErrorCode.NOT_FOUND);
    }
    return new ByteArrayResource(bytes);
  }

  @Override
  public void delete(String key) {
    files.remove(FileStorage.requireSafeKey(key));
  }

  /** Số tệp đang giữ; cho test. */
  public int size() {
    return files.size();
  }

  public void clear() {
    files.clear();
  }
}
