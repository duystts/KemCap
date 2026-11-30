package com.englishplatform.learning.internal.web;

import com.englishplatform.learning.internal.path.LearningPath;
import com.englishplatform.learning.internal.path.draft.DiagnosisSnapshot;
import com.englishplatform.learning.internal.path.draft.PathDraftService;
import com.englishplatform.learning.internal.test.delivery.PlacementDiagnosisReader.LatestPlacement;
import com.englishplatform.learning.internal.web.LearningPathController.MilestoneDto;
import com.englishplatform.learning.internal.web.LearningPathController.PathDto;
import com.englishplatform.shared.security.CurrentUser;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Bản nháp lộ trình sinh từ test đầu vào (003 contracts/rest-api.md). Quyền: giáo vụ hoặc giáo viên
 * phụ trách ({@code PathDraftAccess}); người khác — kể cả học viên chính chủ — nhận 404 (FR-P10),
 * nên endpoint theo học viên chỉ yêu cầu đăng nhập ở tầng annotation (hasAnyRole sẽ trả 403 cho học
 * viên, lộ sự tồn tại).
 */
@RestController
@RequestMapping("/api/v1")
class PathDraftController {

  private final PathDraftService service;

  PathDraftController(PathDraftService service) {
    this.service = service;
  }

  /** {@code generatedBy} null = hệ thống tự sinh; {@code milestones} như {@link PathDto}. */
  record DraftDto(
      UUID id,
      UUID studentId,
      String title,
      long version,
      Instant generatedAt,
      UUID generatedBy,
      UUID sourceAttemptId,
      DiagnosisSnapshot diagnosis,
      List<MilestoneDto> milestones) {

    static DraftDto of(LearningPath p) {
      return new DraftDto(
          p.getId(),
          p.getStudentId(),
          p.getTitle(),
          p.getVersion(),
          p.getCreatedAt(),
          p.getCreatedBy(),
          p.getSourceAttemptId(),
          p.getDiagnosisSnapshot(),
          PathDto.milestones(p));
    }
  }

  record LatestPlacementDto(UUID attemptId, Instant submittedAt) {
    static LatestPlacementDto of(LatestPlacement l) {
      return l == null ? null : new LatestPlacementDto(l.attemptId(), l.submittedAt());
    }
  }

  record DraftState(DraftDto draft, LatestPlacementDto latestPlacement, boolean hasActivePath) {}

  @GetMapping("/students/{studentId}/path-draft")
  @PreAuthorize("isAuthenticated()")
  // map DTO trong transaction: chặng/chủ đề nạp lười (open-in-view tắt)
  @Transactional(readOnly = true)
  DraftState state(@PathVariable UUID studentId) {
    PathDraftService.State s = service.state(CurrentUser.require(), studentId);
    return new DraftState(
        s.draft() == null ? null : DraftDto.of(s.draft()),
        LatestPlacementDto.of(s.latestPlacement()),
        s.hasActivePath());
  }
}
