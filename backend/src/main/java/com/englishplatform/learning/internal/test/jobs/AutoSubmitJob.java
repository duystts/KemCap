package com.englishplatform.learning.internal.test.jobs;

import com.englishplatform.learning.internal.test.delivery.AttemptService;
import java.time.Clock;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Mỗi phút: tự nộp các lượt đang mở đã quá {@code deadline + 30 s} (R-12, nfr P-3, NFR-PERF-07,
 * NFR-REL-04). Mỗi lượt một giao dịch riêng; lỗi một lượt không chặn lượt khác, lần chạy sau thử
 * lại. Chạy lại không chấm lại lượt đã nộp.
 */
@Component
public class AutoSubmitJob {

  private static final Logger log = LoggerFactory.getLogger(AutoSubmitJob.class);

  private final AttemptService attempts;
  private final Clock clock;

  AutoSubmitJob(AttemptService attempts, Clock clock) {
    this.attempts = attempts;
    this.clock = clock;
  }

  @Scheduled(cron = "${app.jobs.attempt-auto-submit-cron}")
  @SchedulerLock(name = "attemptAutoSubmit", lockAtMostFor = "PT5M")
  public void run() {
    for (UUID id : attempts.findExpired(clock.instant())) {
      try {
        attempts.submitIfExpired(id);
      } catch (RuntimeException e) {
        log.warn("Tự nộp lượt {} lỗi, thử lại ở lần chạy sau", id, e);
      }
    }
  }
}
