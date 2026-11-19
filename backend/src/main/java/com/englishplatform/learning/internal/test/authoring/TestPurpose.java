package com.englishplatform.learning.internal.test.authoring;

/** Mục đích bài kiểm tra (FR-S08): test đầu vào, dạy học hoặc cả hai. */
public enum TestPurpose {
  PLACEMENT,
  TEACHING,
  BOTH;

  /** Bài dùng được làm test đầu vào (bắt buộc có thời gian làm bài, FR-S12). */
  public boolean includesPlacement() {
    return this != TEACHING;
  }
}
