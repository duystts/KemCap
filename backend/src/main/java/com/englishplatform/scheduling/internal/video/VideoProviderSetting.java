package com.englishplatform.scheduling.internal.video;

import com.englishplatform.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.UUID;

/** Dòng cài đặt duy nhất cho chế độ phòng học video; null = dùng mặc định từ env. */
@Entity
@Table(name = "video_provider_setting")
public class VideoProviderSetting extends BaseEntity {

  @Column(nullable = false, updatable = false, insertable = false)
  private boolean singleton = true;

  @Enumerated(EnumType.STRING)
  @Column(name = "provider", length = 30)
  private VideoProviderMode provider;

  @Column(name = "updated_by")
  private UUID updatedBy;

  @Version private long version;

  protected VideoProviderSetting() {}

  void change(VideoProviderMode provider, UUID by) {
    this.provider = provider;
    this.updatedBy = by;
  }

  public VideoProviderMode getProvider() {
    return provider;
  }

  public UUID getUpdatedBy() {
    return updatedBy;
  }
}
