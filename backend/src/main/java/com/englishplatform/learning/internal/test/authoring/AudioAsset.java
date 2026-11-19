package com.englishplatform.learning.internal.test.authoring;

import com.englishplatform.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;

/**
 * Tệp âm thanh đã tải lên (FR-S13). {@code storageKey} do server sinh ({@code audio/{uuid}}), không
 * lấy từ tên tệp (NFR-SEC-08); {@code contentType} là nguồn duy nhất cho header khi phát
 * (NFR-SEC-09). Nhân bản bài dùng chung asset; không xóa asset.
 */
@Entity
@Table(name = "test_audio_asset")
public class AudioAsset extends BaseEntity {

  @Column(name = "owner_id", nullable = false, updatable = false)
  private UUID ownerId;

  @Column(name = "storage_key", nullable = false, updatable = false, length = 200)
  private String storageKey;

  @Column(name = "content_type", nullable = false, updatable = false, length = 100)
  private String contentType;

  @Column(name = "size_bytes", nullable = false, updatable = false)
  private long sizeBytes;

  @Column(name = "original_name", length = 255)
  private String originalName;

  @Column(name = "duration_seconds")
  private Integer durationSeconds;

  protected AudioAsset() {}

  public AudioAsset(
      UUID ownerId, String storageKey, String contentType, long sizeBytes, String originalName) {
    this.ownerId = ownerId;
    this.storageKey = storageKey;
    this.contentType = contentType;
    this.sizeBytes = sizeBytes;
    this.originalName = originalName;
  }

  public UUID getOwnerId() {
    return ownerId;
  }

  public String getStorageKey() {
    return storageKey;
  }

  public String getContentType() {
    return contentType;
  }

  public long getSizeBytes() {
    return sizeBytes;
  }

  public String getOriginalName() {
    return originalName;
  }

  public Integer getDurationSeconds() {
    return durationSeconds;
  }
}
