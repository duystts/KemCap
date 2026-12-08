package com.englishplatform.learning.internal.path.draft;

import com.englishplatform.catalog.EnrollmentApi;
import com.englishplatform.identity.Role;
import com.englishplatform.identity.UserDirectory;
import com.englishplatform.learning.LearningEvents.LearningPathApproved;
import com.englishplatform.learning.LearningEvents.PathDraftReady;
import com.englishplatform.learning.internal.path.DiagnosisSnapshot;
import com.englishplatform.learning.internal.path.LearningPath;
import com.englishplatform.learning.internal.path.LearningPathRepository;
import com.englishplatform.learning.internal.path.PathRevision;
import com.englishplatform.learning.internal.path.PathRevisionRepository;
import com.englishplatform.learning.internal.path.PathSpec;
import com.englishplatform.learning.internal.path.TopicRepository;
import com.englishplatform.learning.internal.test.delivery.PlacementDiagnosisReader;
import com.englishplatform.learning.internal.test.delivery.PlacementDiagnosisReader.LatestPlacement;
import com.englishplatform.learning.internal.test.delivery.PlacementDiagnosisReader.PlacementDiagnosis;
import com.englishplatform.shared.security.CurrentUser;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.OptimisticLockException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bản nháp lộ trình sinh theo luật từ test đầu vào (003). U1: đọc trạng thái; U2: tự sinh khi lượt
 * test đầu vào chấm xong; U3: sửa, duyệt, bỏ, sinh lại, danh sách nháp.
 *
 * <p>Mọi lần tạo bản nháp (tự sinh hoặc "Sinh lại") giữ khóa lộ trình của học viên ({@link
 * LearningPathRepository#lockStudentPaths}) trước khi kiểm ẩn danh — xóa lộ trình khi ẩn danh hóa
 * giữ cùng khóa nên hai việc tuần tự, bản nháp không sót lại sau ẩn danh hóa (review-U2 F1).
 */
@Service
@EnableConfigurationProperties(PathDraftProperties.class)
public class PathDraftService {

  private static final Logger log = LoggerFactory.getLogger(PathDraftService.class);

  /** Ngày trong lý do duyệt mặc định theo giờ Việt Nam (P-4, UX-03). */
  private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

  private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

  /**
   * Trạng thái bản nháp của một học viên cho tab Lộ trình.
   *
   * @param draft null khi chưa có bản nháp
   * @param latestPlacement lượt test đầu vào đã chấm xong gần nhất; null → không sinh lại được
   * @param hasActivePath đã có lộ trình đang dùng → duyệt cần lý do
   */
  public record State(LearningPath draft, LatestPlacement latestPlacement, boolean hasActivePath) {}

  private final LearningPathRepository paths;
  private final PathRevisionRepository revisions;
  private final TopicRepository topics;
  private final PlacementDiagnosisReader reader;
  private final PathDraftAccess access;
  private final PathDraftProperties props;
  private final EnrollmentApi enrollmentApi;
  private final UserDirectory userDirectory;
  private final ApplicationEventPublisher events;
  private final EntityManager entityManager;
  private final Clock clock;

  PathDraftService(
      LearningPathRepository paths,
      PathRevisionRepository revisions,
      TopicRepository topics,
      PlacementDiagnosisReader reader,
      PathDraftAccess access,
      PathDraftProperties props,
      EnrollmentApi enrollmentApi,
      UserDirectory userDirectory,
      ApplicationEventPublisher events,
      EntityManager entityManager,
      Clock clock) {
    this.paths = paths;
    this.revisions = revisions;
    this.topics = topics;
    this.reader = reader;
    this.access = access;
    this.props = props;
    this.enrollmentApi = enrollmentApi;
    this.userDirectory = userDirectory;
    this.events = events;
    this.entityManager = entityManager;
    this.clock = clock;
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
   * Tự sinh bản nháp từ lượt test đầu vào {@code attemptId} vừa chấm xong (003 FR-P01, FR-P02,
   * R-05). Một transaction cho cả lần sinh (review-U2 F5); listener thử lại trong transaction mới
   * khi hai lần sinh chen nhau (P-1).
   *
   * <p>Bỏ qua (trả rỗng) khi: lượt không phải test đầu vào đã chấm xong; học viên đã ẩn danh hóa;
   * đã có lộ trình sinh từ đúng lượt này (nháp, đang dùng hay đã lưu trữ — phát lại event không tạo
   * thêm, NFR-REL-01); học viên có bản nháp hoặc lộ trình đang dùng lập từ lượt nộp muộn hơn (OQ-9,
   * NFR-REL-02, review-U2 F3). Còn lại thay bản nháp hiện có (kể cả đã sửa, S-US3.3).
   *
   * @param actorId null = hệ thống tự sinh
   * @return bản nháp mới, rỗng khi bỏ qua
   */
  @Transactional
  public Optional<LearningPath> generateFromAttempt(UUID attemptId, UUID actorId) {
    PlacementDiagnosis diagnosis = reader.snapshot(attemptId).orElse(null);
    if (diagnosis == null) {
      return Optional.empty();
    }
    UUID studentId = diagnosis.studentId();
    DiagnosisSnapshot snapshot = diagnosis.snapshot();
    paths.lockStudentPaths(LearningPathRepository.lockKey(studentId));
    if (userDirectory.isAnonymized(studentId) || paths.existsBySourceAttemptId(attemptId)) {
      return Optional.empty();
    }
    if (snapshot.submittedAt() != null
        && paths.existsLaterPlacementPath(studentId, snapshot.submittedAt())) {
      log.info("Bỏ qua sinh bản nháp từ lượt {}: đã có lộ trình từ lượt nộp muộn hơn", attemptId);
      return Optional.empty();
    }
    return Optional.of(saveDraft(studentId, snapshot, actorId));
  }

  /**
   * Sinh lại (003 FR-P16, US3): từ lượt test đầu vào chấm xong gần nhất (M-5), kể cả lượt đã sinh
   * nháp hoặc đã duyệt (review-U2 F4). Đang có bản nháp mà {@code replace=false} → 409 {@code
   * PATH_DRAFT_EXISTS}; chưa có lượt chấm xong → 422 {@code NO_PLACEMENT_RESULT}. Bản nháp ghi
   * {@code created_by} = người bấm.
   */
  @Transactional
  public LearningPath regenerate(CurrentUser actor, UUID studentId, boolean replace) {
    // kiểm quyền trước khi khóa: người không có quyền không giữ khóa của học viên (verify R7);
    // kiểm ẩn danh sau khóa để thấy trạng thái mới nhất (review-U2 F1)
    access.require(actor, studentId);
    paths.lockStudentPaths(LearningPathRepository.lockKey(studentId));
    userDirectory.requireNotAnonymized(studentId);
    PlacementDiagnosis diagnosis =
        reader
            .latestCompletedPlacement(studentId)
            .flatMap(l -> reader.snapshot(l.attemptId()))
            .orElseThrow(() -> new BusinessException(ErrorCode.NO_PLACEMENT_RESULT));
    if (!replace
        && paths.findByStudentIdAndStatus(studentId, LearningPath.Status.DRAFT).isPresent()) {
      throw new BusinessException(ErrorCode.PATH_DRAFT_EXISTS);
    }
    try {
      return saveDraft(studentId, diagnosis.snapshot(), actor.id());
    } catch (DataIntegrityViolationException e) {
      // P-1: lần sinh khác vừa chèn bản nháp
      throw new BusinessException(ErrorCode.PATH_DRAFT_EXISTS);
    }
  }

  /**
   * Thay bản nháp hiện có (nếu có) bằng bản sinh từ {@code snapshot}, lưu và phát {@link
   * PathDraftReady} (FR-P09) — phần dùng chung của tự sinh và "Sinh lại" (review-U2 F4). Người gọi
   * đã giữ khóa lộ trình của học viên và đã quyết định sinh.
   */
  private LearningPath saveDraft(UUID studentId, DiagnosisSnapshot snapshot, UUID actorId) {
    LearningPath current =
        paths.findByStudentIdAndStatus(studentId, LearningPath.Status.DRAFT).orElse(null);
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
            snapshot.attemptId(),
            replaced));
    log.info(
        "Sinh bản nháp lộ trình {} cho học viên {} từ lượt {} (thay bản cũ: {})",
        draft.getId(),
        studentId,
        snapshot.attemptId(),
        replaced);
    return draft;
  }

  /**
   * Sửa bản nháp (003 FR-P12): không cần lý do, không ghi lịch sử điều chỉnh; {@code version} cũ →
   * 409 (NFR-REL-04).
   */
  @Transactional
  public LearningPath update(CurrentUser actor, UUID pathId, PathSpec spec, Long version) {
    LearningPath draft = draftForWrite(actor, pathId, version);
    LearningPath.Changes changes = draft.apply(spec);
    long before = draft.getVersion();
    if (!changes.isEmpty()) {
      topics.deleteAll(changes.removedTopics());
    }
    // flush qua repository để xung đột khóa lạc quan thành 409 ngay trong service; đổi tên lộ
    // trình làm "bẩn" dòng learning_path nên version tăng ở đây
    paths.flush();
    if (!changes.isEmpty() && draft.getVersion() == before) {
      // chỉ đổi chặng/chủ đề: tăng version tường minh. Tăng ngay (PESSIMISTIC_FORCE_INCREMENT, câu
      // UPDATE có điều kiện version) thay vì lúc commit như OPTIMISTIC_FORCE_INCREMENT, để DraftDto
      // trả về mang version mới — FE dùng nó cho lần lưu/duyệt kế tiếp
      try {
        entityManager.lock(draft, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
      } catch (OptimisticLockException e) {
        throw new BusinessException(ErrorCode.CONCURRENT_MODIFICATION);
      }
    }
    return draft;
  }

  /**
   * Duyệt bản nháp thành lộ trình đang dùng (003 FR-P13, R-06) trong một transaction (NFR-REL-05):
   * lộ trình đang dùng (nếu có) → {@code ARCHIVED}, cần lý do; bản nháp → {@code ACTIVE}; một dòng
   * lịch sử; phát {@link LearningPathApproved}. Bản nháp không có chặng → 422 {@code
   * PATH_DRAFT_EMPTY}.
   */
  @Transactional
  public LearningPath approve(CurrentUser actor, UUID pathId, Long version, String reason) {
    LearningPath draft = draftForWrite(actor, pathId, version);
    if (draft.getMilestones().isEmpty()) {
      throw new BusinessException(ErrorCode.PATH_DRAFT_EMPTY);
    }
    UUID studentId = draft.getStudentId();
    LearningPath active =
        paths.findByStudentIdAndStatus(studentId, LearningPath.Status.ACTIVE).orElse(null);
    boolean hasReason = reason != null && !reason.isBlank();
    if (active != null && !hasReason) {
      throw BusinessException.validation("reason", "Cần ghi lý do thay lộ trình đang dùng");
    }
    Instant now = clock.instant();
    String summary = "Duyệt bản nháp từ test đầu vào";
    try {
      if (active != null) {
        active.archive(now);
        // unique index một lộ trình ACTIVE: lưu trữ bản cũ trước khi bản nháp thành ACTIVE
        paths.flush();
        summary += "; lưu trữ lộ trình \"" + active.getTitle() + "\"";
      }
      draft.approve(actor.id(), now);
      paths.flush();
    } catch (DataIntegrityViolationException e) {
      // lần duyệt khác của cùng học viên vừa tạo lộ trình đang dùng
      throw new BusinessException(ErrorCode.CONCURRENT_MODIFICATION);
    }
    revisions.save(
        new PathRevision(
            draft.getId(), actor.id(), hasReason ? reason.trim() : defaultReason(draft), summary));
    events.publishEvent(new LearningPathApproved(draft.getId(), studentId));
    log.info("Duyệt bản nháp lộ trình {} của học viên {}", draft.getId(), studentId);
    return draft;
  }

  /** Bỏ bản nháp (003 FR-P15); lộ trình đang dùng không đổi. */
  @Transactional
  public void discard(CurrentUser actor, UUID pathId, Long version) {
    LearningPath draft = draftForWrite(actor, pathId, version);
    paths.delete(draft);
    paths.flush();
  }

  /**
   * Bản nháp chờ duyệt người gọi thấy được (003 FR-P17): giáo vụ mọi học viên, giáo viên học viên
   * đang phụ trách; mới sinh trước.
   */
  @Transactional(readOnly = true)
  public List<LearningPath> list(CurrentUser actor) {
    if (actor.hasRole(Role.ADMIN.name())) {
      return paths.findAllDrafts();
    }
    if (!actor.hasRole(Role.TEACHER.name())) {
      return List.of();
    }
    List<UUID> students = enrollmentApi.findAssignedStudentIds(actor.id());
    // chưa phụ trách ai → không truy vấn "in ()" rỗng (review-U1 F8)
    return students.isEmpty() ? List.of() : paths.findDraftsOf(students);
  }

  /**
   * Bản nháp để ghi (sửa/duyệt/bỏ): không có lộ trình → 404; không có quyền → 404 (R-07); {@code
   * version} khác → 409; đã không còn là bản nháp (đã duyệt hoặc lộ trình khác) → 404. Kiểm version
   * trước trạng thái để lần duyệt thứ hai trên cùng bản nháp nhận 409 dù tới sau (NFR-REL-04).
   */
  private LearningPath draftForWrite(CurrentUser actor, UUID pathId, Long version) {
    LearningPath path =
        paths.findById(pathId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
    access.requireWrite(actor, path.getStudentId());
    if (version == null || version != path.getVersion()) {
      throw new BusinessException(ErrorCode.CONCURRENT_MODIFICATION);
    }
    if (path.getStatus() != LearningPath.Status.DRAFT) {
      throw new BusinessException(ErrorCode.NOT_FOUND);
    }
    return path;
  }

  /**
   * Lý do mặc định: Duyệt lộ trình lập từ test đầu vào ngày dd/MM/yyyy, giờ Việt Nam (OQ-6, P-4).
   */
  private String defaultReason(LearningPath draft) {
    Instant at =
        draft.getSourceSubmittedAt() != null ? draft.getSourceSubmittedAt() : clock.instant();
    return "Duyệt lộ trình lập từ test đầu vào ngày " + DATE.format(at.atZone(VN));
  }
}
