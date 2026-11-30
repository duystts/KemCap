package com.englishplatform.learning.internal.path.draft;

import com.englishplatform.learning.internal.path.LearningPath;
import com.englishplatform.learning.internal.path.LearningPathRepository;
import com.englishplatform.learning.internal.test.delivery.PlacementDiagnosisReader;
import com.englishplatform.learning.internal.test.delivery.PlacementDiagnosisReader.LatestPlacement;
import com.englishplatform.shared.security.CurrentUser;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bản nháp lộ trình sinh theo luật từ test đầu vào (003). U1 chỉ có phần đọc trạng thái; sinh, sửa,
 * duyệt, bỏ, sinh lại thêm ở U2/U3.
 */
@Service
public class PathDraftService {

  /**
   * Trạng thái bản nháp của một học viên cho tab Lộ trình.
   *
   * @param draft null khi chưa có bản nháp
   * @param latestPlacement lượt test đầu vào đã chấm xong gần nhất; null → không sinh lại được
   * @param hasActivePath đã có lộ trình đang dùng → duyệt cần lý do
   */
  public record State(LearningPath draft, LatestPlacement latestPlacement, boolean hasActivePath) {}

  private final LearningPathRepository paths;
  private final PlacementDiagnosisReader reader;
  private final PathDraftAccess access;

  PathDraftService(
      LearningPathRepository paths, PlacementDiagnosisReader reader, PathDraftAccess access) {
    this.paths = paths;
    this.reader = reader;
    this.access = access;
  }

  /** Giáo vụ hoặc giáo viên phụ trách; người khác (kể cả học viên chính chủ) → 404. */
  @Transactional(readOnly = true)
  public State state(CurrentUser actor, UUID studentId) {
    access.require(actor, studentId);
    LearningPath draft =
        paths.findByStudentIdAndStatus(studentId, LearningPath.Status.DRAFT).orElse(null);
    boolean hasActive =
        paths.findByStudentIdAndStatus(studentId, LearningPath.Status.ACTIVE).isPresent();
    return new State(draft, reader.latestCompletedPlacement(studentId).orElse(null), hasActive);
  }
}
