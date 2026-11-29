package com.englishplatform.learning.internal.test.assignment;

import com.englishplatform.catalog.EnrollmentApi;
import com.englishplatform.identity.Role;
import com.englishplatform.identity.UserDirectory;
import com.englishplatform.identity.UserView;
import com.englishplatform.learning.LearningEvents.TestAssigned;
import com.englishplatform.learning.internal.StudentAccessGuard;
import com.englishplatform.learning.internal.test.authoring.Test;
import com.englishplatform.learning.internal.test.authoring.TestRepository;
import com.englishplatform.learning.internal.test.authoring.TestScope;
import com.englishplatform.learning.internal.test.authoring.TestVersion;
import com.englishplatform.learning.internal.test.authoring.TestVersionRepository;
import com.englishplatform.learning.internal.test.delivery.AttemptService;
import com.englishplatform.learning.internal.test.delivery.AttemptStatus;
import com.englishplatform.learning.internal.test.delivery.AttemptView;
import com.englishplatform.learning.internal.test.delivery.TestAttempt;
import com.englishplatform.shared.security.CurrentUser;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Giao bài kiểm tra trong dạy học (FR-S25, S-US5.2, S-US5.3): giáo viên giao cho học viên mình phụ
 * trách, giáo vụ giao cho mọi học viên (kể cả học viên tiềm năng, M-3); học viên bắt đầu lượt (dùng
 * lại luồng làm bài của U5); người giao (khi còn phụ trách) hoặc giáo vụ hủy khi chưa có lượt. Trái
 * quyền → 404.
 */
@Service
public class TestAssignmentService {

  private final TestAssignmentRepository assignments;
  private final TestRepository tests;
  private final TestVersionRepository versions;
  private final AttemptService attempts;
  private final StudentAccessGuard guard;
  private final EnrollmentApi enrollmentApi;
  private final UserDirectory userDirectory;
  private final ApplicationEventPublisher events;
  private final Clock clock;
  private final TransactionTemplate tx;

  TestAssignmentService(
      TestAssignmentRepository assignments,
      TestRepository tests,
      TestVersionRepository versions,
      AttemptService attempts,
      StudentAccessGuard guard,
      EnrollmentApi enrollmentApi,
      UserDirectory userDirectory,
      ApplicationEventPublisher events,
      Clock clock,
      PlatformTransactionManager txManager) {
    this.assignments = assignments;
    this.tests = tests;
    this.versions = versions;
    this.attempts = attempts;
    this.guard = guard;
    this.enrollmentApi = enrollmentApi;
    this.userDirectory = userDirectory;
    this.events = events;
    this.clock = clock;
    this.tx = new TransactionTemplate(txManager);
  }

  /**
   * Một lần giao kèm tên bài và lượt làm. {@code late}, {@code score10} lấy từ lượt làm ({@code
   * score10} null khi còn câu tự luận chờ chấm).
   */
  public record AssignmentView(
      UUID id,
      UUID testId,
      String testTitle,
      UUID versionId,
      UUID studentId,
      UUID assignedBy,
      String assignedByName,
      Instant dueAt,
      boolean revealAnswers,
      Instant cancelledAt,
      Instant createdAt,
      UUID attemptId,
      AttemptStatus attemptStatus,
      Instant submittedAt,
      boolean late,
      BigDecimal score10) {}

  /** Lượt vừa tạo ({@code created}) hoặc lượt đang mở được trả lại. */
  public record Started(AttemptView attempt, boolean created) {}

  /**
   * Giao bài: kiểm quyền trên học viên trước (404 khi giáo viên không phụ trách, 409 {@code
   * ANONYMIZED}), rồi bài (404 khi người gọi không dùng được bài, 400 khi chưa xuất bản hoặc là bài
   * test đầu vào, 422 {@code REVEAL_NOT_ALLOWED}); ghi phiên bản hiện hành, phát {@code
   * TestAssigned}.
   */
  @Transactional
  public AssignmentView assign(
      UUID testId, UUID studentId, Instant dueAt, boolean revealAnswers, CurrentUser caller) {
    if (studentId == null) {
      throw BusinessException.validation("studentId", "Chọn học viên");
    }
    if (testId == null) {
      throw BusinessException.validation("testId", "Chọn bài kiểm tra");
    }
    guard.requireWrite(caller, studentId);
    Test test =
        tests
            .findById(testId)
            .filter(t -> canUse(t, caller))
            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
    TestAssignment.requireAssignable(
        test.getPurpose(),
        test.getStatus(),
        test.getCurrentVersionId(),
        revealAnswers,
        dueAt,
        clock.instant());
    TestAssignment saved =
        assignments.save(
            new TestAssignment(
                test.getId(),
                test.getCurrentVersionId(),
                studentId,
                caller.id(),
                dueAt,
                revealAnswers));
    events.publishEvent(new TestAssigned(saved.getId(), studentId, test.getTitle(), dueAt));
    return toViews(assignments.findRow(saved.getId())).getFirst();
  }

  /** Mọi lần giao của học viên (kể cả đã hủy) cho giáo vụ và giáo viên phụ trách. */
  @Transactional(readOnly = true)
  public List<AssignmentView> list(UUID studentId, CurrentUser caller) {
    guard.requireRead(caller, studentId);
    return toViews(assignments.findRowsOfStudent(studentId, true));
  }

  /** Bài được giao của chính học viên, chưa hủy (S-US5.2 AC1). */
  @Transactional(readOnly = true)
  public List<AssignmentView> mine(CurrentUser student) {
    return toViews(assignments.findRowsOfStudent(student.id(), false));
  }

  /**
   * Hủy lần giao: giáo vụ, hoặc người giao khi còn phụ trách học viên (review U8 F3 — đổi giáo viên
   * xong, giáo viên cũ không còn quyền trên học viên đó); người khác 404. Đã có lượt làm → 409
   * {@code INVALID_STATE_TRANSITION}. Hủy lại lần đã hủy không đổi gì.
   */
  @Transactional
  public void cancel(UUID id, CurrentUser caller) {
    boolean admin = caller.hasRole(Role.ADMIN.name());
    TestAssignment assignment =
        assignments
            .findForUpdate(id)
            .filter(
                a ->
                    admin
                        || (a.getAssignedBy().equals(caller.id())
                            && enrollmentApi.isAssigned(caller.id(), a.getStudentId())))
            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
    if (attempts.findByAssignment(id).isPresent()) {
      throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION);
    }
    assignment.cancel(clock.instant());
  }

  /**
   * Học viên bắt đầu bài được giao, hoặc nhận lại lượt đang mở (S-US5.3 AC3). Khóa dòng lần giao
   * nên request song song chỉ tạo một lượt. Đề là phiên bản lúc giao, kể cả khi bài đã bị gỡ xuất
   * bản sau đó. Lượt đã nộp → 409 {@code ATTEMPT_CLOSED} kèm {@code attemptId}.
   */
  public Started start(UUID id, CurrentUser student) {
    Opened opened =
        tx.execute(
            s -> {
              TestAssignment assignment =
                  assignments
                      .findForUpdate(id)
                      .filter(a -> a.getStudentId().equals(student.id()) && !a.isCancelled())
                      .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
              Optional<TestAttempt> existing = attempts.findByAssignment(id);
              if (existing.isPresent()) {
                return new Opened(existing.get().getId(), false);
              }
              Integer duration =
                  versions
                      .findById(assignment.getVersionId())
                      .map(TestVersion::getDurationMinutes)
                      .orElse(null);
              TestAttempt created =
                  attempts.createForAssignment(
                      student.id(), assignment.getVersionId(), id, duration, clock.instant());
              return new Opened(created.getId(), true);
            });
    // lượt đang mở đã quá hạn giờ: nộp ngay như khi mở lại lượt (R-12)
    attempts.submitIfExpired(opened.attemptId());
    boolean open = attempts.find(opened.attemptId()).map(TestAttempt::isOpen).orElse(false);
    if (!open) {
      throw new BusinessException(ErrorCode.ATTEMPT_CLOSED)
          .withDetail("attemptId", opened.attemptId());
    }
    return new Started(attempts.openView(opened.attemptId()), opened.created());
  }

  private record Opened(UUID attemptId, boolean created) {}

  /** Giáo vụ dùng mọi bài; giáo viên dùng bài thư viện và bài riêng của mình (M-15). */
  private static boolean canUse(Test test, CurrentUser caller) {
    return caller.hasRole(Role.ADMIN.name())
        || test.getScope() == TestScope.LIBRARY
        || test.getOwnerId().equals(caller.id());
  }

  private List<AssignmentView> toViews(List<Object[]> rows) {
    Set<UUID> people = new HashSet<>();
    rows.forEach(r -> people.add(((TestAssignment) r[0]).getAssignedBy()));
    Map<UUID, String> names =
        people.isEmpty()
            ? Map.of()
            : userDirectory.findAll(people).stream()
                .collect(Collectors.toMap(UserView::id, UserView::fullName, (x, y) -> x));
    return rows.stream()
        .map(
            r -> {
              TestAssignment a = (TestAssignment) r[0];
              TestAttempt attempt = (TestAttempt) r[2];
              return new AssignmentView(
                  a.getId(),
                  a.getTestId(),
                  (String) r[1],
                  a.getVersionId(),
                  a.getStudentId(),
                  a.getAssignedBy(),
                  names.get(a.getAssignedBy()),
                  a.getDueAt(),
                  a.isRevealAnswers(),
                  a.getCancelledAt(),
                  a.getCreatedAt(),
                  attempt == null ? null : attempt.getId(),
                  attempt == null ? null : attempt.getStatus(),
                  attempt == null ? null : attempt.getSubmittedAt(),
                  attempt != null && attempt.isLate(),
                  attempt == null ? null : attempt.getScore10());
            })
        .toList();
  }
}
