package com.englishplatform.learning.internal.web;

import com.englishplatform.learning.internal.path.DiagnosisSnapshot;
import com.englishplatform.learning.internal.path.LearningPath;
import com.englishplatform.learning.internal.path.PathSpec;
import com.englishplatform.learning.internal.path.draft.PathDraftService;
import com.englishplatform.learning.internal.test.delivery.PlacementDiagnosisReader.LatestPlacement;
import com.englishplatform.learning.internal.web.LearningPathController.MilestoneDto;
import com.englishplatform.learning.internal.web.LearningPathController.PathDto;
import com.englishplatform.shared.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Bản nháp lộ trình sinh từ test đầu vào (003 contracts/rest-api.md). Quyền: giáo vụ hoặc giáo viên
 * phụ trách ({@code PathDraftAccess}); người khác — kể cả học viên chính chủ — nhận 404 (FR-P10),
 * nên endpoint theo học viên/bản nháp chỉ yêu cầu đăng nhập ở tầng annotation (hasAnyRole sẽ trả
 * 403 cho học viên, lộ sự tồn tại). Riêng danh sách nháp {@code GET /path-drafts} dành cho giáo vụ
 * và giáo viên (R-07).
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

  record DraftListItem(UUID studentId, UUID pathId, Instant generatedAt) {}

  /** Cây lộ trình gửi lên khi sửa bản nháp — như PUT lộ trình 001 nhưng không có lý do. */
  record DraftSpec(
      @NotNull @Size(max = 200) String title,
      @Size(max = 100) List<PathSpec.@Valid MilestoneSpec> milestones) {
    PathSpec toSpec() {
      return new PathSpec(title, milestones);
    }
  }

  /** {@code version} = giá trị {@code version} của lần đọc gần nhất (chống ghi đè). */
  record UpdateDraftRequest(@NotNull @Valid DraftSpec spec, @NotNull Long version) {}

  /** {@code reason} bắt buộc khi học viên đã có lộ trình đang dùng. */
  record ApproveRequest(@NotNull Long version, @Size(max = 2000) String reason) {}

  record RegenerateRequest(boolean replace) {}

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

  /** Sinh lại từ lượt test đầu vào chấm xong gần nhất (FR-P16). */
  @PostMapping("/students/{studentId}/path-draft")
  @PreAuthorize("isAuthenticated()")
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  DraftDto regenerate(
      @PathVariable UUID studentId, @RequestBody(required = false) RegenerateRequest r) {
    boolean replace = r != null && r.replace();
    return DraftDto.of(service.regenerate(CurrentUser.require(), studentId, replace));
  }

  /** Sửa bản nháp: không cần lý do, không ghi lịch sử (FR-P12). */
  @PutMapping("/path-drafts/{pathId}")
  @PreAuthorize("isAuthenticated()")
  @Transactional
  DraftDto update(@PathVariable UUID pathId, @Valid @RequestBody UpdateDraftRequest r) {
    return DraftDto.of(
        service.update(CurrentUser.require(), pathId, r.spec().toSpec(), r.version()));
  }

  /** Duyệt → lộ trình đang dùng (FR-P13). */
  @PostMapping("/path-drafts/{pathId}/approve")
  @PreAuthorize("isAuthenticated()")
  @Transactional
  PathDto approve(@PathVariable UUID pathId, @Valid @RequestBody ApproveRequest r) {
    return PathDto.of(service.approve(CurrentUser.require(), pathId, r.version(), r.reason()));
  }

  /** Bỏ bản nháp (FR-P15). */
  @DeleteMapping("/path-drafts/{pathId}")
  @PreAuthorize("isAuthenticated()")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void discard(@PathVariable UUID pathId, @RequestParam(required = false) Long version) {
    service.discard(CurrentUser.require(), pathId, version);
  }

  /** Bản nháp chờ duyệt: giáo vụ tất cả, giáo viên học viên mình phụ trách (FR-P17). */
  @GetMapping("/path-drafts")
  @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
  List<DraftListItem> list() {
    return service.list(CurrentUser.require()).stream()
        .map(p -> new DraftListItem(p.getStudentId(), p.getId(), p.getCreatedAt()))
        .toList();
  }
}
