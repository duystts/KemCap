package com.englishplatform.learning.internal.path;

import com.englishplatform.learning.internal.path.draft.DiagnosisSnapshot;
import com.englishplatform.shared.persistence.BaseEntity;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Lộ trình cá nhân của học viên (FR-017): chặng → chủ đề. Mỗi học viên tối đa một lộ trình {@code
 * ACTIVE} (unique index). {@link #apply} thay cả cây và trả danh sách thay đổi để ghi {@code
 * path_revision} (FR-018).
 *
 * <p>003: thêm {@code DRAFT} — bản nháp sinh theo luật từ test đầu vào (tối đa một mỗi học viên,
 * học viên không thấy). Duyệt = đổi tại chỗ {@code DRAFT → ACTIVE} (giữ id chặng/chủ đề); lộ trình
 * đang dùng bị thay thì {@code ACTIVE → ARCHIVED}. Không có đường ngược.
 */
@Entity
@Table(name = "learning_path")
public class LearningPath extends BaseEntity {

  static final int MAX_TITLE = 200;

  public enum Status {
    DRAFT,
    ACTIVE,
    ARCHIVED
  }

  /** Nguồn lộ trình: giáo viên tự lập (001) hay sinh từ test đầu vào (003). */
  public enum Source {
    TEACHER,
    PLACEMENT
  }

  @Column(name = "student_id", nullable = false, updatable = false)
  private UUID studentId;

  /** null = hệ thống tự sinh (bản nháp từ test đầu vào, OQ-5). */
  @Column(name = "created_by", updatable = false)
  private UUID createdBy;

  @Column(nullable = false)
  private String title;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private Status status = Status.ACTIVE;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, updatable = false)
  private Source source = Source.TEACHER;

  @Column(name = "source_attempt_id", updatable = false)
  private UUID sourceAttemptId;

  @Column(name = "source_submitted_at", updatable = false)
  private Instant sourceSubmittedAt;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "diagnosis_snapshot", updatable = false)
  private DiagnosisSnapshot diagnosisSnapshot;

  @Column(name = "approved_by")
  private UUID approvedBy;

  @Column(name = "approved_at")
  private Instant approvedAt;

  @Column(name = "archived_at")
  private Instant archivedAt;

  @Version private long version;

  @OneToMany(mappedBy = "path", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("position")
  private List<Milestone> milestones = new ArrayList<>();

  protected LearningPath() {}

  public LearningPath(UUID studentId, UUID createdBy, PathSpec spec) {
    this.studentId = studentId;
    this.createdBy = createdBy;
    apply(spec);
  }

  /**
   * Bản nháp sinh từ một lượt test đầu vào (003 FR-P02): trạng thái {@code DRAFT}, giữ bản chụp
   * chẩn đoán và lượt nguồn để chống sinh trùng / so lượt mới cũ.
   *
   * @param createdBy null khi hệ thống tự sinh; id người bấm "Sinh lại"
   */
  public static LearningPath draftFromPlacement(
      UUID studentId, UUID createdBy, PathSpec spec, DiagnosisSnapshot snapshot) {
    Objects.requireNonNull(snapshot, "snapshot");
    Objects.requireNonNull(snapshot.attemptId(), "snapshot.attemptId");
    LearningPath path = new LearningPath(studentId, createdBy, spec);
    path.status = Status.DRAFT;
    path.source = Source.PLACEMENT;
    path.sourceAttemptId = snapshot.attemptId();
    path.sourceSubmittedAt = snapshot.submittedAt();
    path.diagnosisSnapshot = snapshot;
    return path;
  }

  /** Duyệt bản nháp: {@code DRAFT → ACTIVE}; trạng thái khác → 409. */
  public void approve(UUID actorId, Instant now) {
    if (status != Status.DRAFT) {
      throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION);
    }
    status = Status.ACTIVE;
    approvedBy = actorId;
    approvedAt = now;
  }

  /** Lưu trữ lộ trình đang dùng khi duyệt bản nháp mới: {@code ACTIVE → ARCHIVED}. */
  public void archive(Instant now) {
    if (status != Status.ACTIVE) {
      throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION);
    }
    status = Status.ARCHIVED;
    archivedAt = now;
  }

  /** Kết quả {@link #apply}: các dòng mô tả thay đổi + chủ đề bị xóa (service xóa khỏi DB). */
  public record Changes(List<String> lines, List<Topic> removedTopics) {
    public boolean isEmpty() {
      return lines.isEmpty();
    }
  }

  /**
   * Thay cây theo {@code spec} — giữ id và trạng thái của chặng/chủ đề cũ (kể cả chủ đề được chuyển
   * sang chặng khác) và mô tả mọi thay đổi: thêm/xóa/đổi tên, đổi mốc, đổi trạng thái chặng, sắp
   * xếp lại, chuyển chủ đề (FR-018). Id không thuộc lộ trình này được coi là phần tử mới.
   */
  public Changes apply(PathSpec spec) {
    List<String> changes = new ArrayList<>();
    String newTitle = requireTitle(spec.title(), "title");
    if (title != null && !title.equals(newTitle)) {
      changes.add("Đổi tên lộ trình \"" + title + "\" → \"" + newTitle + "\"");
    }
    title = newTitle;
    List<PathSpec.MilestoneSpec> specs = spec.milestones() == null ? List.of() : spec.milestones();
    Map<UUID, Milestone> existing = new HashMap<>();
    milestones.forEach(m -> existing.put(m.getId(), m));
    Map<UUID, Topic> topicsById = new HashMap<>();
    milestones.forEach(m -> m.getTopics().forEach(t -> topicsById.put(t.getId(), t)));
    List<Milestone> next = new ArrayList<>();
    boolean reordered = false;
    for (int i = 0; i < specs.size(); i++) {
      PathSpec.MilestoneSpec ms = specs.get(i);
      String msTitle = requireTitle(ms.title(), "milestones[" + i + "].title");
      Milestone m = ms.id() == null ? null : existing.remove(ms.id());
      if (m == null) {
        m = new Milestone(this, i, msTitle, ms.targetDate());
        changes.add("Thêm chặng " + msTitle);
      } else {
        if (!m.getTitle().equals(msTitle)) {
          changes.add("Đổi tên chặng \"" + m.getTitle() + "\" → \"" + msTitle + "\"");
        }
        if (!Objects.equals(m.getTargetDate(), ms.targetDate())) {
          changes.add(
              "Đổi mốc chặng " + msTitle + ": " + m.getTargetDate() + " → " + ms.targetDate());
        }
        reordered |= m.getPosition() != i;
        m.update(i, msTitle, ms.targetDate());
      }
      if (ms.status() != null && ms.status() != m.getStatus()) {
        changes.add("Đổi trạng thái chặng " + msTitle + ": " + m.getStatus() + " → " + ms.status());
        m.setStatus(ms.status());
      }
      changes.addAll(m.applyTopics(ms.topics() == null ? List.of() : ms.topics(), i, topicsById));
      next.add(m);
    }
    if (reordered) {
      changes.add("Sắp xếp lại thứ tự các chặng");
    }
    existing.values().forEach(m -> changes.add("Xóa chặng " + m.getTitle()));
    // chủ đề còn lại trong map = không xuất hiện ở đâu trong cây mới
    List<Topic> removed = new ArrayList<>(topicsById.values());
    removed.forEach(
        t ->
            changes.add(
                "Xóa chủ đề " + t.getTitle() + " (chặng " + t.getMilestone().getTitle() + ")"));
    removed.forEach(t -> t.getMilestone().detach(t));
    milestones.clear();
    milestones.addAll(next);
    return new Changes(changes, removed);
  }

  public int completionPercent() {
    long total = milestones.stream().mapToLong(m -> m.getTopics().size()).sum();
    if (total == 0) {
      return 0;
    }
    long done =
        milestones.stream()
            .flatMap(m -> m.getTopics().stream())
            .filter(t -> t.getStatus() == Topic.Status.DONE)
            .count();
    return (int) Math.round(done * 100.0 / total);
  }

  static String requireTitle(String value, String field) {
    if (value == null || value.isBlank()) {
      throw BusinessException.validation(field, "Không được để trống");
    }
    if (value.trim().length() > MAX_TITLE) {
      throw BusinessException.validation(field, "Tối đa 200 ký tự");
    }
    return value.trim();
  }

  public UUID getStudentId() {
    return studentId;
  }

  public UUID getCreatedBy() {
    return createdBy;
  }

  public String getTitle() {
    return title;
  }

  public Status getStatus() {
    return status;
  }

  public long getVersion() {
    return version;
  }

  public Source getSource() {
    return source;
  }

  public UUID getSourceAttemptId() {
    return sourceAttemptId;
  }

  public Instant getSourceSubmittedAt() {
    return sourceSubmittedAt;
  }

  public DiagnosisSnapshot getDiagnosisSnapshot() {
    return diagnosisSnapshot;
  }

  public UUID getApprovedBy() {
    return approvedBy;
  }

  public Instant getApprovedAt() {
    return approvedAt;
  }

  public Instant getArchivedAt() {
    return archivedAt;
  }

  public List<Milestone> getMilestones() {
    return List.copyOf(milestones);
  }
}
