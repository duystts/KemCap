package com.englishplatform.learning.internal.test.placement;

import com.englishplatform.identity.Role;
import com.englishplatform.identity.UserDirectory;
import com.englishplatform.learning.internal.proficiency.GoalRepository;
import com.englishplatform.learning.internal.proficiency.LearningGoal;
import com.englishplatform.learning.internal.test.authoring.Test;
import com.englishplatform.learning.internal.test.authoring.TestRepository;
import com.englishplatform.learning.internal.test.authoring.TestStatus;
import com.englishplatform.learning.internal.test.authoring.TestVersion;
import com.englishplatform.learning.internal.test.authoring.TestVersionRepository;
import com.englishplatform.learning.internal.test.delivery.AttemptService;
import com.englishplatform.learning.internal.test.delivery.AttemptView;
import com.englishplatform.learning.internal.test.delivery.SelfAssessedLevel;
import com.englishplatform.learning.internal.test.delivery.TestAttempt;
import com.englishplatform.shared.security.CurrentUser;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Test đầu vào công khai cho học viên (FR-S15, M-7, M-10): thông tin, bắt đầu/tiếp tục lượt, thời
 * hạn làm lại tính từ lần nộp gần nhất (đổi bài công khai không đặt lại), quyền làm lại sớm dùng
 * một lần. Hỗ trợ điều chỉnh đề theo Aim (chọn bài riêng theo mục tiêu + lọc câu theo mức tự đánh
 * giá) và lưu tự động thành {@link LearningGoal}.
 */
@Service
public class PlacementService {

  private static final Set<String> VALID_TARGET_CEFRS = Set.of("A1", "A2", "B1", "B2", "C1", "C2");

  private final PlacementSettingService settings;
  private final TestRepository tests;
  private final TestVersionRepository versions;
  private final AttemptService attempts;
  private final RetakeOverrideRepository overrides;
  private final GoalRepository goals;
  private final UserDirectory userDirectory;
  private final Clock clock;
  private final TransactionTemplate tx;
  private final Duration retakeAfter;

  PlacementService(
      PlacementSettingService settings,
      TestRepository tests,
      TestVersionRepository versions,
      AttemptService attempts,
      RetakeOverrideRepository overrides,
      GoalRepository goals,
      UserDirectory userDirectory,
      Clock clock,
      PlatformTransactionManager txManager,
      @Value("${app.placement.retake-days:30}") int retakeDays) {
    this.settings = settings;
    this.tests = tests;
    this.versions = versions;
    this.attempts = attempts;
    this.overrides = overrides;
    this.goals = goals;
    this.userDirectory = userDirectory;
    this.clock = clock;
    this.tx = new TransactionTemplate(txManager);
    this.retakeAfter = Duration.ofDays(retakeDays);
  }

  public record CurrentGoalView(LearningGoal.Type type, String target, LocalDate deadline) {}

  /**
   * {@code GET /placement}. {@code nextAllowedAt} chỉ có khi còn trong thời hạn chờ; {@code
   * canStart} đúng khi có lượt đang mở hoặc bắt đầu được lượt mới.
   */
  public record Info(
      boolean available,
      String testTitle,
      String description,
      Integer durationMinutes,
      Long questionCount,
      boolean canStart,
      Instant nextAllowedAt,
      UUID lastAttemptId,
      UUID inProgressAttemptId,
      Long totalQuestionCount,
      boolean tailored,
      boolean matchedAimTest,
      CurrentGoalView currentGoal) {}

  /** Mục tiêu học viên chọn trước khi bắt đầu test đầu vào (tùy chọn). */
  public record StartRequest(
      LearningGoal.Type goalType,
      String targetCefr,
      String targetLabel,
      SelfAssessedLevel selfLevel,
      Integer weeklyHours,
      LocalDate deadline) {}

  /** Lượt vừa tạo ({@code created}) hoặc lượt đang mở được trả lại. */
  public record Started(AttemptView attempt, boolean created) {}

  private record Current(Test test, TestVersion version, boolean matchedAimTest) {}

  @Transactional(readOnly = true)
  public Info info(CurrentUser student) {
    return info(student, null, null);
  }

  @Transactional(readOnly = true)
  public Info info(
      CurrentUser student, LearningGoal.Type requestedGoalType, SelfAssessedLevel selfLevel) {
    UUID sid = student.id();
    Instant now = clock.instant();
    Optional<TestAttempt> open = attempts.findOpenPlacement(sid);
    Optional<TestAttempt> last = attempts.findLatestSubmittedPlacement(sid);
    Instant next = nextAllowedAt(last, now);

    Optional<LearningGoal> activeGoal = findActiveGoal(sid);
    LearningGoal.Type effectiveGoalType =
        requestedGoalType != null
            ? requestedGoalType
            : activeGoal.map(LearningGoal::getType).orElse(null);

    Optional<Current> current = currentFor(effectiveGoalType);
    boolean canStart =
        open.isPresent() || (current.isPresent() && (next == null || overrides.hasUnused(sid)));

    PlacementTailor.Selection preview =
        current
            .map(c -> PlacementTailor.select(c.version(), effectiveGoalType, selfLevel))
            .orElse(null);

    return new Info(
        current.isPresent(),
        current.map(c -> c.test().getTitle()).orElse(null),
        current.map(c -> c.version().getDescription()).orElse(null),
        preview == null ? null : preview.durationMinutes(),
        preview == null ? null : (long) preview.questionCount(),
        canStart,
        next,
        last.map(TestAttempt::getId).orElse(null),
        open.map(TestAttempt::getId).orElse(null),
        preview == null ? null : (long) preview.totalVersionQuestions(),
        preview != null && preview.tailored(),
        current.map(Current::matchedAimTest).orElse(false),
        activeGoal
            .map(g -> new CurrentGoalView(g.getType(), g.getTarget(), g.getDeadline()))
            .orElse(null));
  }

  /** {@code POST /placement/attempts} không cần body (tương thích ngược). */
  public Started start(CurrentUser student) {
    return start(student, null);
  }

  /**
   * {@code POST /placement/attempts}: trả lượt đang mở nếu có (kể cả khi bài công khai đã đổi);
   * không có bài công khai → 404 {@code PLACEMENT_UNAVAILABLE}; còn trong thời hạn chờ mà không có
   * quyền làm lại sớm → 409 {@code RETAKE_NOT_YET} kèm {@code nextAllowedAt}. Request song song
   * cùng người chỉ tạo một lượt (unique một phần, NFR-REL-09).
   */
  public Started start(CurrentUser student, StartRequest request) {
    UUID sid = student.id();
    Optional<TestAttempt> open = attempts.findOpenPlacement(sid);
    if (open.isPresent()) {
      return new Started(attempts.openView(open.get().getId()), false);
    }

    NormalizedAim aim = normalizeAim(request);
    Current current = tx.execute(s -> currentFor(aim.goalType()).orElse(null));
    if (current == null) {
      throw new BusinessException(ErrorCode.PLACEMENT_UNAVAILABLE);
    }

    PlacementTailor.Selection selection =
        PlacementTailor.select(current.version(), aim.goalType(), aim.selfLevel());

    Instant now = clock.instant();
    Instant next = nextAllowedAt(attempts.findLatestSubmittedPlacement(sid), now);
    TestAttempt created;
    try {
      created =
          tx.execute(
              s -> {
                if (next != null && overrides.consume(sid, now) == 0) {
                  return null;
                }
                if (aim.goalType() != null) {
                  syncLearningGoal(sid, aim);
                }
                return attempts.createPlacement(
                    sid,
                    current.version().getId(),
                    selection.durationMinutes(),
                    now,
                    aim.goalType() == null ? null : aim.goalType().name(),
                    aim.targetCefr(),
                    aim.targetLabel(),
                    aim.selfLevel() == null ? null : aim.selfLevel().name(),
                    aim.weeklyHours(),
                    selection.selectedQuestionIds());
              });
    } catch (DataIntegrityViolationException e) {
      // request song song vừa tạo lượt: trả lượt đó
      return attempts
          .findOpenPlacement(sid)
          .map(a -> new Started(attempts.openView(a.getId()), false))
          .orElseThrow(() -> e);
    }
    if (created == null) {
      return attempts
          .findOpenPlacement(sid)
          .map(a -> new Started(attempts.openView(a.getId()), false))
          .orElseThrow(
              () ->
                  new BusinessException(ErrorCode.RETAKE_NOT_YET)
                      .withDetail("nextAllowedAt", next));
    }
    return new Started(attempts.openView(created.getId()), true);
  }

  /** Giáo vụ cho làm lại sớm một lượt (FR-S15); đã có quyền chưa dùng thì giữ nguyên. */
  @Transactional
  public void grantRetake(UUID studentId, CurrentUser admin) {
    userDirectory
        .find(studentId)
        .filter(u -> u.role() == Role.STUDENT)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
    overrides.grant(studentId, admin.id(), clock.instant());
  }

  private record NormalizedAim(
      LearningGoal.Type goalType,
      String targetCefr,
      String targetLabel,
      SelfAssessedLevel selfLevel,
      Integer weeklyHours,
      LocalDate deadline) {}

  private static NormalizedAim normalizeAim(StartRequest request) {
    if (request == null) {
      return new NormalizedAim(null, null, null, null, null, null);
    }
    if (request.weeklyHours() != null
        && (request.weeklyHours() < 1 || request.weeklyHours() > 30)) {
      throw BusinessException.validation("weeklyHours", "Số giờ học mỗi tuần phải từ 1 đến 30");
    }
    String targetCefr = null;
    if (request.targetCefr() != null && !request.targetCefr().isBlank()) {
      String norm = request.targetCefr().trim().toUpperCase(Locale.ROOT);
      if (!VALID_TARGET_CEFRS.contains(norm)) {
        throw BusinessException.validation("targetCefr", "Mức CEFR mục tiêu phải từ A1 đến C2");
      }
      targetCefr = norm;
    }
    String targetLabel =
        request.targetLabel() == null || request.targetLabel().isBlank()
            ? null
            : request.targetLabel().trim();
    if (targetLabel != null && targetLabel.length() > 200) {
      throw BusinessException.validation("targetLabel", "Mục tiêu tối đa 200 ký tự");
    }
    if (targetLabel == null && request.goalType() != null) {
      targetLabel = defaultTargetLabel(request.goalType(), targetCefr);
    }
    if (targetCefr == null && request.goalType() != null) {
      targetCefr = defaultTargetCefr(request.goalType(), targetLabel);
    }
    return new NormalizedAim(
        request.goalType(),
        targetCefr,
        targetLabel,
        request.selfLevel(),
        request.weeklyHours(),
        request.deadline());
  }

  private static String defaultTargetLabel(LearningGoal.Type type, String targetCefr) {
    String levelSuffix = targetCefr == null ? "" : " (" + targetCefr + ")";
    return switch (type) {
      case IELTS -> "Luyện thi IELTS" + levelSuffix;
      case TOEIC -> "Luyện thi TOEIC" + levelSuffix;
      case COMMUNICATION -> "Giao tiếp tiếng Anh" + levelSuffix;
      case BUSINESS -> "Tiếng Anh công sở" + levelSuffix;
      case KIDS -> "Tiếng Anh thiếu nhi" + levelSuffix;
      case OTHER -> "Nâng cao tiếng Anh tổng quát" + levelSuffix;
    };
  }

  private static String defaultTargetCefr(LearningGoal.Type type, String label) {
    if (label != null) {
      String upper = label.toUpperCase(Locale.ROOT);
      for (String cefr : List.of("C2", "C1", "B2", "B1", "A2", "A1")) {
        if (upper.contains(cefr)) return cefr;
      }
      if (upper.contains("7.5") || upper.contains("8.0") || upper.contains("8.5")) return "C1";
      if (upper.contains("6.5") || upper.contains("7.0") || upper.contains("6.0")) return "B2";
      if (upper.contains("5.0") || upper.contains("5.5")) return "B1";
      if (upper.contains("850") || upper.contains("900")) return "C1";
      if (upper.contains("700") || upper.contains("750") || upper.contains("800")) return "B2";
      if (upper.contains("500") || upper.contains("550") || upper.contains("600")) return "B1";
    }
    return switch (type) {
      case IELTS, BUSINESS -> "B2";
      case TOEIC, COMMUNICATION, OTHER -> "B1";
      case KIDS -> "A2";
    };
  }

  private void syncLearningGoal(UUID studentId, NormalizedAim aim) {
    String target =
        aim.targetLabel() == null
            ? defaultTargetLabel(aim.goalType(), aim.targetCefr())
            : aim.targetLabel();
    List<LearningGoal> existing = goals.findByStudentIdOrderByCreatedAtDesc(studentId);
    for (LearningGoal g : existing) {
      if (g.getStatus() == LearningGoal.Status.ACTIVE) {
        if (g.getType() == aim.goalType() && g.getTarget().equalsIgnoreCase(target)) {
          if (aim.deadline() != null) {
            g.update(null, aim.deadline());
          }
          return;
        }
        g.update(LearningGoal.Status.DROPPED, null);
      }
    }
    goals.save(new LearningGoal(studentId, aim.goalType(), target, aim.deadline(), studentId));
  }

  private Optional<LearningGoal> findActiveGoal(UUID studentId) {
    return goals.findByStudentIdOrderByCreatedAtDesc(studentId).stream()
        .filter(g -> g.getStatus() == LearningGoal.Status.ACTIVE)
        .findFirst();
  }

  /**
   * Ưu tiên bài test riêng theo nhóm mục tiêu (nếu Admin đã gán và còn xuất bản), ngược lại
   * fallback về bài test đầu vào công khai mặc định (M-7).
   */
  private Optional<Current> currentFor(LearningGoal.Type goalType) {
    if (goalType != null) {
      Optional<Current> aimTest = settings.aimTestId(goalType).flatMap(id -> loadCurrent(id, true));
      if (aimTest.isPresent()) {
        return aimTest;
      }
    }
    return settings.currentTestId().flatMap(id -> loadCurrent(id, false));
  }

  private Optional<Current> loadCurrent(UUID testId, boolean matchedAimTest) {
    return tests
        .findById(testId)
        .filter(t -> t.getStatus() == TestStatus.PUBLISHED && t.getCurrentVersionId() != null)
        .flatMap(
            t ->
                versions
                    .findWithContentAndTopics(t.getCurrentVersionId())
                    .map(v -> new Current(t, v, matchedAimTest)));
  }

  /** Thời điểm được làm lượt mới (lần nộp gần nhất + thời hạn), null khi đã qua (M-10). */
  private Instant nextAllowedAt(Optional<TestAttempt> last, Instant now) {
    return last.map(a -> a.getSubmittedAt().plus(retakeAfter)).filter(now::isBefore).orElse(null);
  }
}
