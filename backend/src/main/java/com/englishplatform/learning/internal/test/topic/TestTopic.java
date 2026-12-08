package com.englishplatform.learning.internal.test.topic;

import com.englishplatform.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * Chủ đề trong danh mục chung (FR-S29): giáo vụ thêm, đổi tên, ngừng dùng; không xóa. Tên duy nhất
 * không phân biệt hoa thường (unique {@code lower(name)}).
 */
@Entity
@Table(name = "test_topic")
public class TestTopic extends BaseEntity {

  public static final int MAX_NAME = 100;

  @Column(nullable = false, length = MAX_NAME)
  private String name;

  @Column(nullable = false)
  private boolean active = true;

  protected TestTopic() {}

  public TestTopic(String name) {
    this.name = name;
  }

  void rename(String name) {
    this.name = name;
  }

  void setActive(boolean active) {
    this.active = active;
  }

  public String getName() {
    return name;
  }

  public boolean isActive() {
    return active;
  }
}
