package com.englishplatform.learning.internal.test.placement;

import com.englishplatform.identity.Role;
import com.englishplatform.identity.UserDirectory;
import com.englishplatform.learning.internal.test.authoring.Test;
import com.englishplatform.learning.internal.test.authoring.TestRepository;
import com.englishplatform.learning.internal.test.authoring.TestStatus;
import com.englishplatform.learning.internal.test.authoring.TestVersion;
import com.englishplatform.learning.internal.test.authoring.TestVersionRepository;
import com.englishplatform.learning.internal.test.delivery.AttemptService;
import com.englishplatform.learning.internal.test.delivery.AttemptView;
import com.englishplatform.learning.internal.test.delivery.TestAttempt;
import com.englishplatform.shared.security.CurrentUser;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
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
 * một lần. Lượt mới luôn dùng phiên bản đã xuất bản mới nhất; lượt đang làm giữ phiên bản cũ.
 */
@Service
public class PlacementService {

  private final PlacementSettingService settings;
  private final TestRepository tests;
  private final TestVersionRepository versions;
  private final AttemptService attempts;
  private final RetakeOverrideRepository overrides;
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
      UserDirectory userDirectory,
      Clock clock,
      PlatformTransactionManager txManager,
      @Value("${app.placement.retake-days:30}") int retakeDays) {
    this.settings = settings;
    this.tests = tests;
    this.versions = versions;
    this.attempts = attempts;
    this.overrides = overrides;
    this.userDirectory = userDirectory;
    this.clock = clock;
    this.tx = new TransactionTemplate(txManager);
    this.retakeAfter = Duration.ofDays(retakeDays);
  }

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
      UUID inProgressAttemptId) {}

  /** Lượt vừa tạo ({@code created}) hoặc lượt đang mở được trả lại. */
  public record Started(AttemptView attempt, boolean created) {}

  private record Current(Test test, TestVersion version) {}

  @Transactional(readOnly = true)
  public Info info(CurrentUser student) {
    UUID sid = student.id();
    Instant now = clock.instant();
    Optional<TestAttempt> open = attempts.findOpenPlacement(sid);
    Optional<TestAttempt> last = attempts.findLatestSubmittedPlacement(sid);
    Instant next = nextAllowedAt(last, now);
    Optional<Current> current = current();
    boolean canStart =
        open.isPresent() || (current.isPresent() && (next == null || overrides.hasUnused(sid)));
    return new Info(
        current.isPresent(),
        current.map(c -> c.test().getTitle()).orElse(null),
        current.map(c -> c.version().getDescription()).orElse(null),
        current.map(c -> c.version().getDurationMinutes()).orElse(null),
        current.map(c -> versions.countQuestions(c.version().getId())).orElse(null),
        canStart,
        next,
        last.map(TestAttempt::getId).orElse(null),
        open.map(TestAttempt::getId).orElse(null));
  }

  /**
   * {@code POST /placement/attempts}: trả lượt đang mở nếu có (kể cả khi bài công khai đã đổi);
   * không có bài công khai → 404 {@code PLACEMENT_UNAVAILABLE}; còn trong thời hạn chờ mà không có
   * quyền làm lại sớm → 409 {@code RETAKE_NOT_YET} kèm {@code nextAllowedAt}. Request song song
   * cùng người chỉ tạo một lượt (unique một phần, NFR-REL-09).
   */
  public Started start(CurrentUser student) {
    UUID sid = student.id();
    Optional<TestAttempt> open = attempts.findOpenPlacement(sid);
    if (open.isPresent()) {
      return new Started(attempts.openView(open.get().getId()), false);
    }
    Current current = tx.execute(s -> current().orElse(null));
    if (current == null) {
      throw new BusinessException(ErrorCode.PLACEMENT_UNAVAILABLE);
    }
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
                return attempts.createPlacement(
                    sid, current.version().getId(), current.version().getDurationMinutes(), now);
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

  /** Bài công khai đã xuất bản và phiên bản hiện hành mới nhất (M-7). */
  private Optional<Current> current() {
    return settings
        .currentTestId()
        .flatMap(tests::findById)
        .filter(t -> t.getStatus() == TestStatus.PUBLISHED && t.getCurrentVersionId() != null)
        .flatMap(t -> versions.findById(t.getCurrentVersionId()).map(v -> new Current(t, v)));
  }

  /** Thời điểm được làm lượt mới (lần nộp gần nhất + thời hạn), null khi đã qua (M-10). */
  private Instant nextAllowedAt(Optional<TestAttempt> last, Instant now) {
    return last.map(a -> a.getSubmittedAt().plus(retakeAfter)).filter(now::isBefore).orElse(null);
  }
}
