package com.englishplatform.learning;

import com.englishplatform.shared.security.CurrentUser;
import java.util.Optional;
import java.util.UUID;

/** API công khai đọc tóm tắt kết quả test đầu vào gần nhất theo quyền của người gọi. */
public interface PlacementSummaryApi {

  Optional<PlacementSummary> latestCompletedPlacement(CurrentUser actor, UUID studentId);

  /**
   * Đọc tóm tắt kết quả test đầu vào phục vụ trợ lý AI: nếu truyền {@code attemptId} thì đọc đúng
   * lượt đó, ngược lại lấy lượt đã nộp gần nhất (gồm cả {@code AWAITING_GRADING} sơ bộ).
   */
  default Optional<PlacementSummary> placementForAi(
      CurrentUser actor, UUID studentId, UUID attemptId) {
    return latestCompletedPlacement(actor, studentId);
  }
}
