package com.englishplatform.learning.internal.test.authoring;

import com.englishplatform.shared.security.CurrentUser;
import com.englishplatform.shared.storage.FileStorage;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.UUID;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

/**
 * Tải lên và phát tệp âm thanh (FR-S13, NFR-SEC-08/09). Key lưu trữ là {@code audio/{uuid}} do
 * server sinh; tên tệp gốc chỉ được lưu làm thông tin, không tham gia đường dẫn.
 */
@Service
public class AudioAssetService {

  private final AudioAssetRepository assets;
  private final FileStorage fileStorage;
  private final MediaAccessPolicy accessPolicy;

  AudioAssetService(
      AudioAssetRepository assets, FileStorage fileStorage, MediaAccessPolicy accessPolicy) {
    this.assets = assets;
    this.fileStorage = fileStorage;
    this.accessPolicy = accessPolicy;
  }

  /** Tệp cùng nội dung để phát. */
  public record Media(AudioAsset asset, Resource resource) {}

  @Transactional
  public AudioAsset upload(MultipartFile file, UUID ownerId) {
    if (file == null || file.isEmpty()) {
      throw BusinessException.validation("file", "Chưa chọn tệp âm thanh");
    }
    if (file.getSize() > FileStorage.MAX_FILE_BYTES) {
      throw new BusinessException(ErrorCode.FILE_TOO_LARGE);
    }
    try (InputStream head = file.getInputStream()) {
      String contentType = AudioFileInspector.inspect(file.getOriginalFilename(), head);
      return store(
          file.getInputStream(), file.getSize(), contentType, file.getOriginalFilename(), ownerId);
    } catch (IOException e) {
      throw new UncheckedIOException("Không đọc được tệp tải lên", e);
    }
  }

  /** Lưu luồng đã kiểm định dạng (dùng chung cho upload và seed demo). */
  @Transactional
  public AudioAsset store(
      InputStream in, long size, String contentType, String originalName, UUID ownerId) {
    String key = "audio/" + UUID.randomUUID();
    long stored;
    try (InputStream body = in) {
      stored = fileStorage.put(key, body, size, contentType).size();
    } catch (IOException e) {
      throw new UncheckedIOException("Không đọc được tệp tải lên", e);
    }
    // review U3 F5: giao dịch bao ngoài rollback sau đó thì tệp vừa ghi thành mồ côi → xóa
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
              if (status != STATUS_COMMITTED) {
                fileStorage.delete(key);
              }
            }
          });
    }
    try {
      // flush ngay để lỗi ràng buộc lộ ra trong khối này, không đợi lúc commit
      return assets.saveAndFlush(
          new AudioAsset(ownerId, key, contentType, stored, safeName(originalName)));
    } catch (RuntimeException e) {
      fileStorage.delete(key);
      throw e;
    }
  }

  /** Không có quyền hoặc không tồn tại → 404 như nhau (NFR-SEC-09). */
  @Transactional(readOnly = true)
  public Media open(UUID assetId, CurrentUser caller) {
    if (!accessPolicy.canRead(assetId, caller)) {
      throw new BusinessException(ErrorCode.NOT_FOUND);
    }
    AudioAsset asset = assets.findById(assetId).orElseThrow();
    return new Media(asset, fileStorage.open(asset.getStorageKey()));
  }

  private static String safeName(String name) {
    if (name == null || name.isBlank()) {
      return null;
    }
    String base = name.replace('\\', '/');
    base = base.substring(base.lastIndexOf('/') + 1).strip();
    return base.length() > 255 ? base.substring(0, 255) : base;
  }
}
