package com.englishplatform.learning.internal.path.draft;

import com.englishplatform.learning.LearningEvents.TestAttemptCompleted;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Tự sinh bản nháp lộ trình khi một lượt test đầu vào chấm xong toàn bộ (003 FR-P01, R-05): nộp bài
 * không có tự luận, hoặc chấm xong câu tự luận cuối. Chạy bất đồng bộ sau commit nên không làm chậm
 * nộp/chấm bài (NFR-PERF-02). Không nghe {@code TestAttemptResultUpdated}: chấm lại không tự sinh
 * lại (M-1).
 *
 * <p>Không dùng {@code @ApplicationModuleListener} (async + transaction {@code REQUIRES_NEW}) vì
 * transaction ngoài sẽ giữ một kết nối DB không dùng trong lúc service chạy transaction riêng
 * (review-U2 F5): listener không có transaction, mỗi lần gọi {@link
 * PathDraftService#generateFromAttempt} là đúng một transaction / một kết nối. Spring Modulith vẫn
 * ghi và đánh dấu hoàn tất publication cho {@code @TransactionalEventListener} (sau commit), nên
 * lỗi lọt ra vẫn được phát lại.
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

  @Async
  @TransactionalEventListener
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
