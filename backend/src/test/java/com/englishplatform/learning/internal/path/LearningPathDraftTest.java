package com.englishplatform.learning.internal.path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.englishplatform.learning.internal.path.draft.DiagnosisSnapshot;
import com.englishplatform.shared.web.BusinessException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** T004 (003 U1): vòng đời bản nháp DRAFT → ACTIVE → ARCHIVED, không có đường ngược. */
class LearningPathDraftTest {

  private static final Instant NOW = Instant.parse("2026-12-01T02:00:00Z");

  private static DiagnosisSnapshot snapshot() {
    return new DiagnosisSnapshot(
        UUID.randomUUID(),
        Instant.parse("2026-11-30T03:00:00Z"),
        "A2",
        null,
        null,
        null,
        null,
        null,
        null);
  }

  private static LearningPath draft() {
    return LearningPath.draftFromPlacement(
        UUID.randomUUID(), null, new PathSpec("Lộ trình A2 → B1", List.of()), snapshot());
  }

  @Test
  void draftKeepsSourceAndSnapshot() {
    DiagnosisSnapshot s = snapshot();
    LearningPath p =
        LearningPath.draftFromPlacement(
            UUID.randomUUID(), null, new PathSpec("Lộ trình", List.of()), s);
    assertThat(p.getStatus()).isEqualTo(LearningPath.Status.DRAFT);
    assertThat(p.getSource()).isEqualTo(LearningPath.Source.PLACEMENT);
    assertThat(p.getCreatedBy()).isNull();
    assertThat(p.getSourceAttemptId()).isEqualTo(s.attemptId());
    assertThat(p.getSourceSubmittedAt()).isEqualTo(s.submittedAt());
    assertThat(p.getDiagnosisSnapshot()).isEqualTo(s);
    // danh sách null trong bản chụp thành danh sách rỗng
    assertThat(s.skills()).isEmpty();
    assertThat(s.unknownWords()).isEmpty();
  }

  @Test
  void teacherPathDefaultsToActiveTeacherSource() {
    LearningPath p =
        new LearningPath(UUID.randomUUID(), UUID.randomUUID(), new PathSpec("Lộ trình", List.of()));
    assertThat(p.getStatus()).isEqualTo(LearningPath.Status.ACTIVE);
    assertThat(p.getSource()).isEqualTo(LearningPath.Source.TEACHER);
    assertThat(p.getDiagnosisSnapshot()).isNull();
  }

  @Test
  void approveOnlyFromDraftAndArchiveOnlyFromActive() {
    LearningPath p = draft();
    UUID approver = UUID.randomUUID();
    assertThatThrownBy(() -> p.archive(NOW)).isInstanceOf(BusinessException.class);

    p.approve(approver, NOW);
    assertThat(p.getStatus()).isEqualTo(LearningPath.Status.ACTIVE);
    assertThat(p.getApprovedBy()).isEqualTo(approver);
    assertThat(p.getApprovedAt()).isEqualTo(NOW);
    assertThatThrownBy(() -> p.approve(approver, NOW)).isInstanceOf(BusinessException.class);

    Instant later = NOW.plusSeconds(60);
    p.archive(later);
    assertThat(p.getStatus()).isEqualTo(LearningPath.Status.ARCHIVED);
    assertThat(p.getArchivedAt()).isEqualTo(later);
    assertThatThrownBy(() -> p.archive(later)).isInstanceOf(BusinessException.class);
    assertThatThrownBy(() -> p.approve(approver, later)).isInstanceOf(BusinessException.class);
  }
}
