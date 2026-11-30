package com.englishplatform.learning.internal.path.draft;

import com.englishplatform.catalog.EnrollmentApi;
import com.englishplatform.identity.UserDirectory;
import com.englishplatform.learning.LearningEvents.PathDraftReady;
import com.englishplatform.learning.internal.path.DiagnosisSnapshot;
import com.englishplatform.learning.internal.path.LearningPath;
import com.englishplatform.learning.internal.path.LearningPathRepository;
import com.englishplatform.learning.internal.path.PathSpec;
import com.englishplatform.learning.internal.test.delivery.PlacementDiagnosisReader;
import com.englishplatform.learning.internal.test.delivery.PlacementDiagnosisReader.LatestPlacement;
import com.englishplatform.learning.internal.test.delivery.PlacementDiagnosisReader.PlacementDiagnosis;
import com.englishplatform.shared.security.CurrentUser;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bản nháp lộ trình sinh theo luật từ test đầu vào (003). U1: đọc trạng thái; U2: tự sinh khi lượt
 * test đầu vào chấm xong; sửa, duyệt, bỏ, sinh lại thêm ở U3.
 */
@Service
@EnableConfigurationProperties(PathDraftProperties.class)
public class PathDraftService {

  private static final Logger log = LoggerFactory.getLogger(PathDraftService.class);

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
  private final PathDraftProperties props;
  private final EnrollmentApi enrollmentApi;
  private final UserDirectory userDirectory;
  private final ApplicationEventPublisher events;

  PathDraftService(
      LearningPathRepository paths,
      PlacementDiagnosisReader reader,
      PathDraftAccess access,
      PathDraftProperties props,
      EnrollmentApi enrollmentApi,
      UserDirectory userDirectory,
      ApplicationEventPublisher events) {
    this.paths = paths;
    this.reader = reader;
    this.access = access;
    this.props = props;
    this.enrollmentApi = enrollmentApi;
    this.userDirectory = userDirectory;
    this.events = events;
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

  /**
   * Sinh bản nháp từ lượt test đầu vào {@code attemptId} vừa chấm xong (003 FR-P01, FR-P02, R-05).
   * Chạy trong transaction riêng để listener thử lại được khi hai lần sinh chen nhau (P-1).
   *
   * <p>Bỏ qua (trả rỗng) khi: lượt không phải test đầu vào đã chấm xong; học viên đã ẩn danh hóa;
   * đã có lộ trình sinh từ đúng lượt này (nháp, đang dùng hay đã lưu trữ — phát lại event không tạo
   * thêm, NFR-REL-01); bản nháp hiện tại sinh từ lượt nộp muộn hơn (OQ-9, NFR-REL-02). Có bản nháp
   * cũ thì xóa (kể cả đã sửa, S-US3.3) rồi tạo bản mới; phát {@link PathDraftReady}.
   *
   * @param actorId null = hệ thống tự sinh
   * @return bản nháp mới, rỗng khi bỏ qua
   */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public Optional<LearningPath> generateFromAttempt(UUID attemptId, UUID actorId) {
    PlacementDiagnosis diagnosis = reader.snapshot(attemptId).orElse(null);
    if (diagnosis == null) {
      return Optional.empty();
    }
    UUID studentId = diagnosis.studentId();
    DiagnosisSnapshot snapshot = diagnosis.snapshot();
    if (userDirectory.isAnonymized(studentId) || paths.existsBySourceAttemptId(attemptId)) {
      return Optional.empty();
    }
    LearningPath current =
        paths.findByStudentIdAndStatus(studentId, LearningPath.Status.DRAFT).orElse(null);
    if (current != null && newer(current, snapshot)) {
      log.info(
          "Bỏ qua sinh bản nháp từ lượt {}: bản nháp {} từ lượt nộp muộn hơn",
          attemptId,
          current.getId());
      return Optional.empty();
    }
    boolean replaced = current != null;
    if (replaced) {
      paths.delete(current);
      // unique index một nháp mỗi học viên không deferrable: xóa trước rồi mới chèn
      paths.flush();
    }
    PathSpec spec = PathDraftGenerator.generate(snapshot, props);
    LearningPath draft =
        paths.saveAndFlush(LearningPath.draftFromPlacement(studentId, actorId, spec, snapshot));
    List<UUID> teachers = enrollmentApi.findAssignedTeacherIds(studentId);
    events.publishEvent(
        new PathDraftReady(
            draft.getId(),
            studentId,
            teachers.isEmpty() ? null : teachers.getFirst(),
            attemptId,
            replaced));
    log.info(
        "Sinh bản nháp lộ trình {} cho học viên {} từ lượt {} (thay bản cũ: {})",
        draft.getId(),
        studentId,
        attemptId,
        replaced);
    return Optional.of(draft);
  }

  /** Bản nháp hiện tại từ lượt nộp muộn hơn lượt đang xét (bằng thì vẫn thay, OQ-9). */
  private static boolean newer(LearningPath current, DiagnosisSnapshot snapshot) {
    return current.getSourceSubmittedAt() != null
        && snapshot.submittedAt() != null
        && current.getSourceSubmittedAt().isAfter(snapshot.submittedAt());
  }
}
