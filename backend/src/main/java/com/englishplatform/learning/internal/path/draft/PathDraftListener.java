package com.englishplatform.learning.internal.path.draft;

import com.englishplatform.learning.LearningEvents.TestAttemptCompleted;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Component;

/**
 * Tự sinh bản nháp lộ trình khi một lượt test đầu vào chấm xong toàn bộ (003 FR-P01, R-05): nộp bài
 * không có tự luận, hoặc chấm xong câu tự luận cuối. Chạy bất đồng bộ sau commit nên không làm chậm
 * nộp/chấm bài (NFR-PERF-02). Không nghe {@code TestAttemptResultUpdated}: chấm lại không tự sinh
 * lại (M-1).
 *
 * <p>Public chỉ để test đếm câu SQL thay bằng mock (P-2).
 */
@Component
public class PathDraftListener {

  private static final Logger log = LoggerFactory.getLogger(PathDraftListener.class);

  private final PathDraftService service;

  PathDraftListener(PathDraftService service) {
    this.service = service;
  }

  @ApplicationModuleListener
  void on(TestAttemptCompleted event) {
    if (!"PLACEMENT".equals(event.source())) {
      return;
    }
    try {
      service.generateFromAttempt(event.attemptId(), null);
    } catch (DataIntegrityViolationException | ObjectOptimisticLockingFailureException e) {
      // P-1: lần sinh khác (nút Sinh lại, event khác) vừa chèn/sửa bản nháp → quyết định lại
      // một lần trong transaction mới theo dữ liệu mới nhất (bỏ qua nếu đã sinh từ lượt này)
      log.info("Sinh bản nháp từ lượt {} va chạm, thử lại một lần", event.attemptId());
      service.generateFromAttempt(event.attemptId(), null);
    }
  }
}
