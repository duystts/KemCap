package com.englishplatform.shared.ratelimit;

import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.time.Duration;

/**
 * Giới hạn tần suất theo cửa sổ trượt (002 R-05). Một bộ đếm gồm {@code bucket} (loại thao tác, vd.
 * {@code forgot-email}) và {@code key} (email đã chuẩn hóa hoặc IP). Nghiệp vụ chỉ inject interface
 * này; triển khai hiện tại nằm trong bộ nhớ của một instance (NFR-PORT-02).
 */
public interface RateLimiter {

  /** Ghi nhận một lần nếu còn dưới {@code limit} trong {@code window}; lần bị từ chối không đếm. */
  boolean tryAcquire(String bucket, String key, int limit, Duration window);

  /**
   * Thời gian tới khi lần cũ nhất rời cửa sổ, làm tròn lên giây và ít nhất 1 giây; {@link
   * Duration#ZERO} nếu chưa chạm ngưỡng.
   */
  Duration retryAfter(String bucket, String key, int limit, Duration window);

  /** Như {@link #tryAcquire} nhưng ném 429 {@code RATE_LIMITED} kèm {@code retryAfterSeconds}. */
  default void acquireOrThrow(String bucket, String key, int limit, Duration window) {
    if (!tryAcquire(bucket, key, limit, window)) {
      throw new BusinessException(ErrorCode.RATE_LIMITED)
          .withDetail("retryAfterSeconds", retryAfter(bucket, key, limit, window).toSeconds());
    }
  }

  /** Xóa mọi bộ đếm; chỉ dùng trong test. */
  void clear();
}
