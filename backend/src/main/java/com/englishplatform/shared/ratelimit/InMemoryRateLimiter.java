package com.englishplatform.shared.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Cửa sổ trượt trong bộ nhớ, một instance (002 R-05; plan: chạy &gt; 1 instance thì chuyển sang bộ
 * đếm dùng chung). Giữ tối đa {@code max-keys} khóa: đầy thì loại khóa ít được dùng gần đây nhất
 * (LRU) thay vì chặn người dùng; khóa hết hạn được dọn mỗi 5 phút (nfr P-7).
 *
 * <p>Dùng {@link LinkedHashMap} theo thứ tự truy cập và khóa đồng bộ thay cho {@code
 * ConcurrentHashMap} để có LRU đúng mà không thêm thư viện; lượng gọi (đăng ký, quên mật khẩu) nhỏ
 * nên không thành điểm nghẽn.
 */
@Component
@EnableConfigurationProperties(RateLimitProperties.class)
public class InMemoryRateLimiter implements RateLimiter {

  private static final long CLEANUP_INTERVAL_MS = 5 * 60 * 1000L;

  private final Clock clock;
  private final int maxKeys;
  private final LinkedHashMap<String, Hits> hits;

  @Autowired
  public InMemoryRateLimiter(Clock clock, RateLimitProperties properties) {
    this(clock, properties.maxKeys());
  }

  InMemoryRateLimiter(Clock clock, int maxKeys) {
    this.clock = clock;
    this.maxKeys = maxKeys;
    this.hits =
        new LinkedHashMap<>(16, 0.75f, true) {
          @Override
          protected boolean removeEldestEntry(Map.Entry<String, Hits> eldest) {
            return size() > InMemoryRateLimiter.this.maxKeys;
          }
        };
  }

  /** Các lần đã ghi nhận của một khóa, kèm cửa sổ để biết khi nào khóa hết hạn. */
  private static final class Hits {
    private final Deque<Instant> times = new ArrayDeque<>();
    private Duration window;

    private void prune(Instant now) {
      Instant cutoff = now.minus(window);
      while (!times.isEmpty() && !times.peekFirst().isAfter(cutoff)) {
        times.pollFirst();
      }
    }
  }

  private static String id(String bucket, String key) {
    return bucket + ":" + key;
  }

  @Override
  public synchronized boolean tryAcquire(String bucket, String key, int limit, Duration window) {
    Instant now = clock.instant();
    Hits entry = hits.computeIfAbsent(id(bucket, key), k -> new Hits());
    entry.window = window;
    entry.prune(now);
    if (entry.times.size() >= limit) {
      return false;
    }
    entry.times.addLast(now);
    return true;
  }

  @Override
  public synchronized Duration retryAfter(String bucket, String key, int limit, Duration window) {
    Hits entry = hits.get(id(bucket, key));
    if (entry == null) {
      return Duration.ZERO;
    }
    Instant now = clock.instant();
    entry.window = window;
    entry.prune(now);
    if (entry.times.size() < limit) {
      return Duration.ZERO;
    }
    // lần cũ nhất cần rời cửa sổ để còn chỗ: phần tử thứ (size - limit) tính từ đầu hàng đợi
    Instant oldestBlocking =
        entry.times.stream().skip(entry.times.size() - limit).findFirst().get();
    long millis = Duration.between(now, oldestBlocking.plus(window)).toMillis();
    long seconds = Math.max(1, (millis + 999) / 1000);
    return Duration.ofSeconds(seconds);
  }

  /** Dọn khóa mà mọi lần ghi nhận đã rời cửa sổ. */
  @Scheduled(fixedDelay = CLEANUP_INTERVAL_MS, initialDelay = CLEANUP_INTERVAL_MS)
  public synchronized void evictExpired() {
    Instant now = clock.instant();
    hits.values()
        .removeIf(
            entry -> {
              entry.prune(now);
              return entry.times.isEmpty();
            });
  }

  synchronized int keyCount() {
    return hits.size();
  }

  @Override
  public synchronized void clear() {
    hits.clear();
  }
}
