package com.englishplatform.shared.ratelimit;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Ngưỡng giới hạn tần suất {@code app.ratelimit.*} (002 R-05). Giá trị thiếu hoặc không dương thì
 * lấy mặc định của research R-05.
 */
@ConfigurationProperties("app.ratelimit")
public record RateLimitProperties(
    int registerPerIpHour,
    int registerPerEmailHour,
    int resendPerEmailHour,
    int resendPerIpHour,
    Duration resendMinInterval,
    int forgotPerEmailHour,
    Duration forgotMinInterval,
    int loginFailedPerEmail15m,
    int loginPerIp15m,
    int maxKeys) {

  public RateLimitProperties {
    registerPerIpHour = positiveOr(registerPerIpHour, 5);
    registerPerEmailHour = positiveOr(registerPerEmailHour, 3);
    resendPerEmailHour = positiveOr(resendPerEmailHour, 3);
    resendPerIpHour = positiveOr(resendPerIpHour, 10);
    resendMinInterval = positiveOr(resendMinInterval, Duration.ofSeconds(60));
    forgotPerEmailHour = positiveOr(forgotPerEmailHour, 3);
    forgotMinInterval = positiveOr(forgotMinInterval, Duration.ofSeconds(60));
    loginFailedPerEmail15m = positiveOr(loginFailedPerEmail15m, 10);
    loginPerIp15m = positiveOr(loginPerIp15m, 30);
    maxKeys = positiveOr(maxKeys, 100_000);
  }

  private static int positiveOr(int value, int fallback) {
    return value > 0 ? value : fallback;
  }

  private static Duration positiveOr(Duration value, Duration fallback) {
    return value != null && value.isPositive() ? value : fallback;
  }
}
