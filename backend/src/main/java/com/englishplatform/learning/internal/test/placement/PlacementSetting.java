package com.englishplatform.learning.internal.test.placement;

import com.englishplatform.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.UUID;

/** Dòng cài đặt duy nhất: bài đang là test đầu vào công khai (FR-S15), null = chưa có. */
@Entity
@Table(name = "placement_setting")
public class PlacementSetting extends BaseEntity {

  @Column(nullable = false, updatable = false, insertable = false)
  private boolean singleton = true;

  @Column(name = "test_id")
  private UUID testId;

  @Column(name = "updated_by")
  private UUID updatedBy;

  @Version private long version;

  protected PlacementSetting() {}

  void change(UUID testId, UUID by) {
    this.testId = testId;
    this.updatedBy = by;
  }

  public UUID getTestId() {
    return testId;
  }

  public UUID getUpdatedBy() {
    return updatedBy;
  }
}
