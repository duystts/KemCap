package com.englishplatform.learning.internal.test.delivery;

/**
 * {@code IN_PROGRESS} → {@code AWAITING_GRADING} (còn tự luận chưa chấm) → {@code COMPLETED}, hoặc
 * thẳng {@code COMPLETED} khi không còn gì chờ chấm (R-16).
 */
public enum AttemptStatus {
  IN_PROGRESS,
  AWAITING_GRADING,
  COMPLETED
}
