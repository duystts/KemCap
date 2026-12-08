package com.englishplatform.learning.internal.test.grading;

import com.englishplatform.catalog.EnrollmentApi;
import com.englishplatform.identity.Role;
import com.englishplatform.identity.UserDirectory;
import com.englishplatform.identity.UserView;
import com.englishplatform.learning.LearningEvents.EssayGradingRequested;
import com.englishplatform.learning.internal.test.authoring.QuestionType;
import com.englishplatform.learning.internal.test.authoring.TestVersion;
import com.englishplatform.learning.internal.test.authoring.TestVersionRepository;
import com.englishplatform.learning.internal.test.delivery.AttemptService;
import com.englishplatform.learning.internal.test.delivery.AttemptSource;
import com.englishplatform.learning.internal.test.delivery.AttemptStatus;
import com.englishplatform.learning.internal.test.delivery.TestAnswer;
import com.englishplatform.learning.internal.test.delivery.TestAnswerRepository;
import com.englishplatform.learning.internal.test.delivery.TestAttempt;
import com.englishplatform.learning.internal.test.delivery.TestAttemptRepository;
import com.englishplatform.shared.security.CurrentUser;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Chấm tự luận (FR-S18, R-16, M-11): giáo vụ chấm mọi lượt hoặc giao một giáo viên chấm lượt test
 * đầu vào; giáo viên được giao chỉ thấy lượt đó (họ tên người làm và bài làm, NFR-PRIV-04/05). Bài
 * được giao (U8, FR-S25/S26): giáo viên đang phụ trách học viên chấm (người giao là giáo viên phụ
 * trách lúc giao; đổi giáo viên theo FR-S32 thì giáo viên mới chấm). Người không có quyền nhận 404.
 */
@Service
public class GradingService {

  private final TestAttemptRepository attempts;
  private final TestAnswerRepository answers;
  private final TestVersionRepository versions;
  private final AttemptService attemptService;
  private final UserDirectory userDirectory;
  private final EnrollmentApi enrollmentApi;
  private final ApplicationEventPublisher events;

  GradingService(
      TestAttemptRepository attempts,
      TestAnswerRepository answers,
      TestVersionRepository versions,
      AttemptService attemptService,
      UserDirectory userDirectory,
      EnrollmentApi enrollmentApi,
      ApplicationEventPublisher events) {
    this.attempts = attempts;
    this.answers = answers;
    this.versions = versions;
    this.attemptService = attemptService;
    this.userDirectory = userDirectory;
    this.enrollmentApi = enrollmentApi;
    this.events = events;
  }

  /**
   * Hàng đợi lọc trong SQL: giáo vụ thấy tất cả, giáo viên thấy lượt được giao chấm và lượt bài
   * được giao của học viên mình phụ trách. Không truyền {@code status}: mọi lượt đã nộp.
   */
  @Transactional(readOnly = true)
  public List<GradingView.Item> queue(
      AttemptStatus status, AttemptSource source, CurrentUser caller) {
    Set<AttemptStatus> statuses =
        status == null
            ? EnumSet.of(AttemptStatus.AWAITING_GRADING, AttemptStatus.COMPLETED)
            : EnumSet.of(status);
    boolean admin = caller.hasRole(Role.ADMIN.name());
    Set<UUID> students = new HashSet<>();
    if (!admin) {
      students.addAll(enrollmentApi.findAssignedStudentIds(caller.id()));
    }
    if (students.isEmpty()) {
      students.add(new UUID(0, 0)); // IN () rỗng không hợp lệ ở mọi CSDL
    }
    List<Object[]> rows = attempts.findQueue(statuses, source, admin, caller.id(), students);
    if (rows.isEmpty()) {
      return List.of();
    }
    List<TestAttempt> list = rows.stream().map(r -> (TestAttempt) r[0]).toList();
    Map<UUID, Long> ungraded = new HashMap<>();
    answers
        .countUngraded(list.stream().map(TestAttempt::getId).toList())
        .forEach(r -> ungraded.put((UUID) r[0], (Long) r[1]));
    Set<UUID> people = new HashSet<>();
    list.forEach(
        a -> {
          people.add(a.getStudentId());
          if (a.getGraderId() != null) {
            people.add(a.getGraderId());
          }
        });
    Map<UUID, String> names =
        userDirectory.findAll(people).stream()
            .collect(Collectors.toMap(UserView::id, UserView::fullName, (x, y) -> x));
    List<GradingView.Item> items = new ArrayList<>();
    for (Object[] r : rows) {
      TestAttempt a = (TestAttempt) r[0];
      items.add(
          new GradingView.Item(
              a.getId(),
              a.getSource(),
              a.getStudentId(),
              names.get(a.getStudentId()),
              (String) r[1],
              a.getSubmittedAt(),
              a.getStatus(),
              a.getGraderId(),
              a.getGraderId() == null ? null : names.get(a.getGraderId()),
              ungraded.getOrDefault(a.getId(), 0L).intValue(),
              a.isAudioIssueReported()));
    }
    return items;
  }

  /** Lượt làm cho giáo vụ, người chấm, giáo viên phụ trách (người khác → 404). */
  @Transactional(readOnly = true)
  public GradingView view(UUID attemptId, CurrentUser caller) {
    TestAttempt attempt =
        attemptService
            .find(attemptId)
            .filter(a -> attemptService.isStaff(a, caller))
            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
    TestVersion version =
        versions
            .findWithContent(attempt.getVersionId())
            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
    // Hướng dẫn chấm chỉ cho người chấm được (FR-S09(c)); giáo viên phụ trách chỉ xem (B3b F4)
    boolean canGrade = canGrade(attempt, caller);
    Map<UUID, TestAnswer> byQuestion =
        answers.findByAttemptId(attemptId).stream()
            .collect(Collectors.toMap(TestAnswer::getQuestionId, Function.identity(), (x, y) -> x));
    List<GradingView.Essay> essays =
        version.allQuestions().stream()
            .filter(q -> q.getType() == QuestionType.ESSAY)
            .map(
                q -> {
                  TestAnswer a = byQuestion.get(q.getId());
                  String text = a == null ? null : a.getTextAnswer();
                  return new GradingView.Essay(
                      q.getId(),
                      q.getPrompt(),
                      q.getSkill(),
                      q.getPoints(),
                      canGrade ? q.getRubric() : null,
                      q.getWordLimit(),
                      text,
                      wordCount(text),
                      a == null ? null : a.getPoints(),
                      a == null ? null : a.getGraderComment(),
                      a == null ? null : a.getGradedBy(),
                      a == null ? null : a.getGradedAt());
                })
            .toList();
    int pending =
        attempt.isOpen()
            ? 0
            : (int) byQuestion.values().stream().filter(a -> a.getPoints() == null).count();
    String studentName =
        userDirectory.find(attempt.getStudentId()).map(UserView::fullName).orElse(null);
    return new GradingView(
        attempt.getId(),
        attempt.getSource(),
        attempt.getStudentId(),
        studentName,
        attempts.findTitleOfVersion(attempt.getVersionId()).orElse(null),
        attempt.getStartedAt(),
        attempt.getSubmittedAt(),
        attempt.getStatus(),
        attempt.getGraderId(),
        attempt.isAudioIssueReported(),
        pending,
        essays,
        attempt.isOpen() ? null : attemptService.staffResult(attempt));
  }

  /**
   * Giao chấm lượt test đầu vào cho một giáo viên {@code ACTIVE} (R-16); phát {@code
   * EssayGradingRequested} khi đổi người chấm.
   */
  @Transactional
  public void assignGrader(UUID attemptId, UUID teacherId, CurrentUser admin) {
    TestAttempt attempt = attemptService.lock(attemptId);
    if (attempt.getSource() != AttemptSource.PLACEMENT) {
      throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION);
    }
    if (teacherId == null) {
      throw BusinessException.validation("teacherId", "Chọn giáo viên chấm");
    }
    userDirectory.requireActive(teacherId, Role.TEACHER);
    if (Objects.equals(attempt.getGraderId(), teacherId)) {
      return;
    }
    attempt.assignGrader(teacherId);
    events.publishEvent(new EssayGradingRequested(attempt.getId(), teacherId));
  }

  /**
   * Chấm một câu tự luận ({@code 0 ≤ points ≤ điểm câu}, 422 {@code POINTS_OUT_OF_RANGE}); chỉ giáo
   * vụ hoặc người được giao chấm, người khác → 404.
   */
  @Transactional
  public AttemptService.GradeOutcome grade(
      UUID attemptId, UUID questionId, BigDecimal points, String comment, CurrentUser caller) {
    TestAttempt attempt = attemptService.lock(attemptId);
    if (!canGrade(attempt, caller)) {
      throw new BusinessException(ErrorCode.NOT_FOUND);
    }
    return attemptService.grade(attempt, questionId, points, comment, caller.id());
  }

  /**
   * Giáo vụ; giáo viên được giao chấm lượt này; với bài được giao, giáo viên đang phụ trách học
   * viên.
   */
  private boolean canGrade(TestAttempt attempt, CurrentUser caller) {
    if (caller.hasRole(Role.ADMIN.name())) {
      return true;
    }
    if (!caller.hasRole(Role.TEACHER.name())) {
      return false;
    }
    return caller.id().equals(attempt.getGraderId())
        || (attempt.getSource() == AttemptSource.ASSIGNMENT
            && enrollmentApi.isAssigned(caller.id(), attempt.getStudentId()));
  }

  /** Số từ của câu trả lời (tách theo khoảng trắng, M-21). */
  static int wordCount(String text) {
    if (text == null || text.isBlank()) {
      return 0;
    }
    return text.strip().split("\\s+").length;
  }
}
