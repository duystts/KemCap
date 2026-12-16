package com.englishplatform.learning.internal.test.delivery;

import com.englishplatform.catalog.EnrollmentApi;
import com.englishplatform.identity.Role;
import com.englishplatform.identity.UserDirectory;
import com.englishplatform.learning.LearningEvents.TestAttemptCompleted;
import com.englishplatform.learning.LearningEvents.TestAttemptResultUpdated;
import com.englishplatform.learning.internal.test.authoring.QuestionType;
import com.englishplatform.learning.internal.test.authoring.TestGroup;
import com.englishplatform.learning.internal.test.authoring.TestQuestion;
import com.englishplatform.learning.internal.test.authoring.TestVersion;
import com.englishplatform.learning.internal.test.authoring.TestVersionRepository;
import com.englishplatform.learning.internal.test.delivery.AttemptEvaluator.Evaluation;
import com.englishplatform.learning.internal.test.delivery.ResultAssembler.Outcome;
import com.englishplatform.learning.internal.test.topic.TestTopicRepository;
import com.englishplatform.learning.internal.test.vocab.VocabLevel;
import com.englishplatform.shared.security.CurrentUser;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Lượt làm bài (FR-S16, FR-S17, FR-S20, FR-S30, R-12): xem, lưu từng câu, đếm lượt nghe, báo lỗi âm
 * thanh, đánh dấu từ, nộp và tự nộp. Quyền: chủ lượt làm thao tác; giáo vụ, người được giao chấm và
 * giáo viên phụ trách chỉ xem; người khác nhận 404 (NFR-SEC-01).
 */
@Service
public class AttemptService {

  public static final int MAX_OPTIONS = 8;
  public static final int MAX_TEXT = 20_000;
  public static final int MAX_WORDS = 50;
  public static final int MAX_WORD_LENGTH = 64;

  private final TestAttemptRepository attempts;
  private final TestAnswerRepository answers;
  private final AttemptPlayRepository plays;
  private final AttemptUnknownWordRepository unknownWords;
  private final AttemptSkillRepository skills;
  private final AttemptKnowledgeRepository knowledge;
  private final AttemptTopicRepository topics;
  private final TestVersionRepository versions;
  private final TestTopicRepository topicCatalog;
  private final AttemptEvaluator evaluator;
  private final AttemptResultWriter writer;
  private final EnrollmentApi enrollmentApi;
  private final UserDirectory userDirectory;
  private final AssignmentTerms assignmentTerms;
  private final ApplicationEventPublisher events;
  private final Clock clock;
  private final TransactionTemplate tx;

  AttemptService(
      TestAttemptRepository attempts,
      TestAnswerRepository answers,
      AttemptPlayRepository plays,
      AttemptUnknownWordRepository unknownWords,
      AttemptSkillRepository skills,
      AttemptKnowledgeRepository knowledge,
      AttemptTopicRepository topics,
      TestVersionRepository versions,
      TestTopicRepository topicCatalog,
      AttemptEvaluator evaluator,
      AttemptResultWriter writer,
      EnrollmentApi enrollmentApi,
      UserDirectory userDirectory,
      AssignmentTerms assignmentTerms,
      ApplicationEventPublisher events,
      Clock clock,
      PlatformTransactionManager txManager) {
    this.attempts = attempts;
    this.answers = answers;
    this.plays = plays;
    this.unknownWords = unknownWords;
    this.skills = skills;
    this.knowledge = knowledge;
    this.topics = topics;
    this.versions = versions;
    this.topicCatalog = topicCatalog;
    this.evaluator = evaluator;
    this.writer = writer;
    this.enrollmentApi = enrollmentApi;
    this.userDirectory = userDirectory;
    this.assignmentTerms = assignmentTerms;
    this.events = events;
    this.clock = clock;
    this.tx = new TransactionTemplate(txManager);
  }

  /** Người xem một lượt làm: chủ lượt, hoặc nhân sự (giáo vụ, người chấm, giáo viên phụ trách). */
  public enum Viewer {
    OWNER,
    STAFF
  }

  public record PlayResult(int plays, Integer maxPlays) {}

  public record MarkedWord(String word, String cefr) {}

  public record UnknownWordsResult(List<MarkedWord> words, String vocabLevel) {}

  /** Một dòng của {@code GET /me/attempts}. */
  public record MyAttempt(
      UUID id,
      AttemptSource source,
      String testTitle,
      AttemptStatus status,
      Instant startedAt,
      Instant deadlineAt,
      Instant submittedAt,
      String overallCefr,
      BigDecimal score10) {}

  // ---------------------------------------------------------------- tạo lượt (placement gọi)

  @Transactional(readOnly = true)
  public Optional<TestAttempt> findOpenPlacement(UUID studentId) {
    return attempts.findOpenPlacement(studentId);
  }

  @Transactional(readOnly = true)
  public Optional<TestAttempt> findLatestSubmittedPlacement(UUID studentId) {
    return attempts.findLatestSubmittedPlacement(studentId);
  }

  /**
   * Tạo lượt test đầu vào trong giao dịch của người gọi; unique một phần chặn lượt mở thứ hai (ném
   * {@code DataIntegrityViolationException}, người gọi đọc lại lượt đang mở — NFR-REL-09).
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public TestAttempt createPlacement(
      UUID studentId, UUID versionId, Integer durationMinutes, Instant now) {
    return createPlacement(
        studentId, versionId, durationMinutes, now, null, null, null, null, null, null);
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public TestAttempt createPlacement(
      UUID studentId,
      UUID versionId,
      Integer durationMinutes,
      Instant now,
      String aimGoalType,
      String aimTargetCefr,
      String aimTargetLabel,
      String aimSelfLevel,
      Integer aimWeeklyHours,
      List<UUID> selectedQuestionIds) {
    TestAttempt attempt =
        new TestAttempt(versionId, studentId, AttemptSource.PLACEMENT, null, now, durationMinutes);
    if (aimGoalType != null
        || aimTargetCefr != null
        || aimTargetLabel != null
        || aimSelfLevel != null
        || aimWeeklyHours != null
        || (selectedQuestionIds != null && !selectedQuestionIds.isEmpty())) {
      attempt.applyPlacementAim(
          aimGoalType,
          aimTargetCefr,
          aimTargetLabel,
          aimSelfLevel,
          aimWeeklyHours,
          selectedQuestionIds);
    }
    return attempts.saveAndFlush(attempt);
  }

  /**
   * Tạo lượt cho một lần giao trong giao dịch của người gọi (người gọi đã khóa lần giao); hạn kết
   * thúc theo thời gian làm bài của phiên bản nếu có (FR-S25, S-US5.3).
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public TestAttempt createForAssignment(
      UUID studentId, UUID versionId, UUID assignmentId, Integer durationMinutes, Instant now) {
    return attempts.saveAndFlush(
        new TestAttempt(
            versionId, studentId, AttemptSource.ASSIGNMENT, assignmentId, now, durationMinutes));
  }

  @Transactional(readOnly = true)
  public Optional<TestAttempt> findByAssignment(UUID assignmentId) {
    return attempts.findByAssignmentId(assignmentId);
  }

  /** Kết quả bài được giao đã hoàn tất của học viên, mới nhất trước (trang tiến bộ, FR-S26). */
  public record AssignmentResult(
      UUID assignmentId, String title, Instant submittedAt, BigDecimal score10, boolean late) {}

  @Transactional(readOnly = true)
  public List<AssignmentResult> completedAssignmentResults(UUID studentId) {
    return attempts.findCompletedAssignments(studentId).stream()
        .map(
            row -> {
              TestAttempt a = (TestAttempt) row[0];
              return new AssignmentResult(
                  a.getAssignmentId(),
                  (String) row[1],
                  a.getSubmittedAt(),
                  a.getScore10(),
                  a.isLate());
            })
        .toList();
  }

  /** Đề và câu đã lưu cho chủ lượt (lượt còn mở). */
  @Transactional(readOnly = true)
  public AttemptView openView(UUID attemptId) {
    TestAttempt attempt = attempts.findById(attemptId).orElseThrow(this::notFound);
    return attemptView(attempt);
  }

  // ---------------------------------------------------------------- xem

  /**
   * Ai đang xem (404 nếu không có quyền). Kiểm quyền trước, rồi mới tự nộp lượt đã quá {@code
   * deadline + 30 s} (R-12: mở lại lượt quá hạn thì nộp ngay); người không có quyền không kích được
   * việc tự nộp (SEC-01, review B3b F11).
   */
  public Viewer viewerOf(UUID attemptId, CurrentUser caller) {
    TestAttempt attempt = attempts.findById(attemptId).orElseThrow(this::notFound);
    Viewer viewer = viewer(attempt, caller).orElseThrow(this::notFound);
    submitIfExpired(attemptId);
    return viewer;
  }

  /** {@link AttemptView} khi lượt còn mở, ngược lại {@link ResultView}; chỉ chủ lượt. */
  @Transactional(readOnly = true)
  public Object ownerView(UUID attemptId, CurrentUser caller) {
    TestAttempt attempt = owned(attemptId, caller);
    return attempt.isOpen() ? attemptView(attempt) : result(attempt, false);
  }

  /**
   * Kết quả đã lưu của một lượt đã nộp cho nhân sự (màn chấm, hồ sơ): có điểm từng câu trắc nghiệm
   * (T249); người gọi đã kiểm quyền (grading).
   */
  @Transactional(readOnly = true)
  public ResultView staffResult(TestAttempt attempt) {
    return result(attempt, true);
  }

  private ResultView result(TestAttempt attempt, boolean staffViewer) {
    TestVersion version = loadVersion(attempt);
    List<TestAnswer> saved = answers.findByAttemptId(attempt.getId());
    Map<UUID, BigDecimal> points = new HashMap<>();
    saved.forEach(a -> points.put(a.getQuestionId(), a.getPoints()));
    Outcome outcome =
        Outcome.stored(
            skills.findByAttemptId(attempt.getId()),
            knowledge.findByAttemptId(attempt.getId()),
            topics.findByAttemptId(attempt.getId()));
    Optional<AssignmentTerms.Terms> terms = terms(attempt);
    return ResultAssembler.result(
        attempt,
        title(attempt),
        version,
        saved,
        points,
        outcome,
        topicNames(outcome),
        unknownWords.findByAttemptIdOrderByCreatedAtAscWordAsc(attempt.getId()),
        revealAnswers(attempt, terms),
        hideObjectivePoints(attempt, terms),
        staffViewer);
  }

  @Transactional(readOnly = true)
  public List<MyAttempt> listMine(CurrentUser caller, AttemptSource source) {
    return attempts.findMine(caller.id(), source).stream()
        .map(
            row -> {
              TestAttempt a = (TestAttempt) row[0];
              return new MyAttempt(
                  a.getId(),
                  a.getSource(),
                  (String) row[1],
                  a.getStatus(),
                  a.getStartedAt(),
                  a.getDeadlineAt(),
                  a.getSubmittedAt(),
                  a.getOverallCefr(),
                  a.getScore10());
            })
        .toList();
  }

  // ---------------------------------------------------------------- làm bài (chỉ chủ lượt)

  /**
   * Lưu một câu (NFR-PERF-02): kiểm chủ lượt, trạng thái và hạn giờ ngay trong câu upsert; chỉ khi
   * không lưu được mới đọc lại để trả mã lỗi đúng.
   */
  @Transactional
  public void saveAnswer(
      UUID attemptId,
      UUID questionId,
      List<UUID> selectedOptionIds,
      String textAnswer,
      CurrentUser caller) {
    if (selectedOptionIds != null && selectedOptionIds.size() > MAX_OPTIONS) {
      throw BusinessException.validation("selectedOptionIds", "Chọn tối đa " + MAX_OPTIONS);
    }
    if (textAnswer != null && textAnswer.length() > MAX_TEXT) {
      throw BusinessException.validation("textAnswer", "Câu trả lời quá dài");
    }
    Instant now = clock.instant();
    int saved =
        answers.upsert(
            attemptId, caller.id(), questionId, uuidArray(selectedOptionIds), textAnswer, now);
    if (saved == 1) {
      return;
    }
    TestAttempt attempt = owned(attemptId, caller);
    if (!attempt.isOpen() || attempt.isExpired(now)) {
      throw new BusinessException(ErrorCode.ATTEMPT_CLOSED);
    }
    throw notFound(); // câu không thuộc phiên bản của lượt
  }

  /** Tăng số lần nghe; hết lượt → 409 {@code PLAY_LIMIT_REACHED} (M-13, NFR-REL-09). */
  @Transactional
  public PlayResult play(UUID attemptId, UUID groupId, CurrentUser caller) {
    TestAttempt attempt = owned(attemptId, caller);
    if (!attempt.isOpen() || attempt.isExpired(clock.instant())) {
      throw new BusinessException(ErrorCode.ATTEMPT_CLOSED);
    }
    TestGroup group =
        versions
            .findGroupOfVersion(attempt.getVersionId(), groupId)
            .filter(g -> g.getAudioAssetId() != null)
            .orElseThrow(this::notFound);
    int max = group.getMaxPlays() == null ? Integer.MAX_VALUE : group.getMaxPlays();
    if (plays.increment(attemptId, groupId, max) == 0) {
      throw new BusinessException(ErrorCode.PLAY_LIMIT_REACHED);
    }
    return new PlayResult(plays.plays(attemptId, groupId), group.getMaxPlays());
  }

  /** Báo lỗi âm thanh để người chấm biết (edge case); làm được cả sau khi nộp. */
  @Transactional
  public void reportAudioIssue(UUID attemptId, CurrentUser caller) {
    owned(attemptId, caller).reportAudioIssue();
  }

  /**
   * Nộp tay: chấm trắc nghiệm ngay, trả kết quả (FR-S10, FR-S17). Nộp lại lượt đã nộp: trả kết quả.
   */
  public ResultView submit(UUID attemptId, CurrentUser caller) {
    return tx.execute(
        s -> {
          TestAttempt attempt = attempts.findForUpdate(attemptId).orElseThrow(this::notFound);
          if (!attempt.getStudentId().equals(caller.id())) {
            throw notFound();
          }
          if (!attempt.isOpen()) {
            return result(attempt, false);
          }
          Instant now = clock.instant();
          return doSubmit(attempt, now, attempt.isExpired(now));
        });
  }

  /**
   * Tự nộp khi đã quá {@code deadline + 30 s} (job và lần mở lại lượt). Khóa dòng nên chạy song
   * song với nộp tay vẫn chỉ chấm một lần (NFR-REL-04).
   */
  public void submitIfExpired(UUID attemptId) {
    Instant now = clock.instant();
    TestAttempt peek = attempts.findById(attemptId).orElse(null);
    if (peek == null || !peek.isOpen() || !peek.isExpired(now)) {
      return;
    }
    tx.executeWithoutResult(
        s -> {
          TestAttempt attempt = attempts.findForUpdate(attemptId).orElse(null);
          if (attempt != null && attempt.isOpen() && attempt.isExpired(now)) {
            doSubmit(attempt, now, true);
          }
        });
  }

  /** Lượt mở đã quá hạn (job). */
  @Transactional(readOnly = true)
  public List<UUID> findExpired(Instant now) {
    return attempts.findExpired(now.minus(TestAttempt.GRACE));
  }

  /**
   * Thay danh sách từ không hiểu của một câu (FR-S30, R-21): idempotent, dùng được khi đang làm và
   * sau khi nộp; tính lại mức từ vựng. Không trả thông tin đúng/sai (NFR-SEC-14).
   */
  public UnknownWordsResult markUnknownWords(
      UUID attemptId, UUID questionId, List<String> raw, CurrentUser caller) {
    Set<String> wanted = normalizeWords(raw);
    return tx.execute(
        s -> {
          TestAttempt attempt = attempts.findForUpdate(attemptId).orElseThrow(this::notFound);
          if (!attempt.getStudentId().equals(caller.id())) {
            throw notFound();
          }
          userDirectory.requireNotAnonymized(caller.id());
          TestVersion version = loadVersion(attempt);
          Set<UUID> allowed = attempt.selectedQuestionIdSet();
          boolean inVersion =
              version.allQuestions().stream()
                  .filter(q -> allowed == null || allowed.contains(q.getId()))
                  .anyMatch(q -> q.getId().equals(questionId));
          if (!inVersion) {
            throw notFound();
          }
          Map<String, VocabLevel> levels = new LinkedHashMap<>();
          wanted.forEach(w -> levels.put(w, evaluator.levelOf(w)));
          if (levels.isEmpty()) {
            unknownWords.deleteAllOf(attemptId, questionId);
          } else {
            unknownWords.deleteOthers(attemptId, questionId, levels.keySet());
            unknownWords.insertMissing(
                attemptId,
                questionId,
                textArray(levels.keySet()),
                textArray(levels.values().stream().map(Enum::name).toList()),
                !attempt.isOpen(),
                clock.instant());
          }
          List<AttemptUnknownWord> all =
              unknownWords.findByAttemptIdOrderByCreatedAtAscWordAsc(attemptId);
          String vocabLevel =
              evaluator.vocabLevel(
                  version, all.stream().map(AttemptUnknownWord::getWord).toList(), allowed);
          attempt.changeVocabLevel(vocabLevel);
          return new UnknownWordsResult(
              all.stream()
                  .filter(w -> w.getQuestionId().equals(questionId))
                  .map(w -> new MarkedWord(w.getWord(), w.getCefr()))
                  .toList(),
              vocabLevel);
        });
  }

  // ---------------------------------------------------------------- chấm tay (grading gọi)

  /** Khóa lượt để chấm/giao chấm trong giao dịch của người gọi; không có → 404. */
  @Transactional(propagation = Propagation.MANDATORY)
  public TestAttempt lock(UUID attemptId) {
    return attempts.findForUpdate(attemptId).orElseThrow(this::notFound);
  }

  @Transactional(readOnly = true)
  public Optional<TestAttempt> find(UUID attemptId) {
    return attempts.findById(attemptId);
  }

  /** Kết quả chấm tay một câu tự luận. */
  public record GradeOutcome(boolean completed, ResultView result) {}

  /**
   * Ghi điểm một câu tự luận rồi chấm lại cả lượt; chấm xong câu cuối → {@code COMPLETED} và phát
   * {@code TestAttemptCompleted(hadEssay=true)} (R-16, FR-S18). Người gọi đã khóa lượt và kiểm
   * quyền.
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public GradeOutcome grade(
      TestAttempt attempt, UUID questionId, BigDecimal points, String comment, UUID by) {
    if (attempt.isOpen()) {
      throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION);
    }
    TestVersion version = loadVersion(attempt);
    Set<UUID> allowed = attempt.selectedQuestionIdSet();
    TestQuestion question =
        version.allQuestions().stream()
            .filter(q -> allowed == null || allowed.contains(q.getId()))
            .filter(q -> q.getId().equals(questionId))
            .findFirst()
            .orElseThrow(this::notFound);
    if (question.getType() != QuestionType.ESSAY) {
      throw BusinessException.validation("questionId", "Chỉ chấm tay câu tự luận");
    }
    com.englishplatform.learning.internal.test.scoring.TestScoring.requirePointsInRange(
        points, question.getPoints());
    if (points.stripTrailingZeros().scale() > 2) {
      throw BusinessException.validation("points", "Điểm có tối đa 2 chữ số thập phân");
    }
    Instant now = clock.instant();
    TestAnswer answer =
        answers
            .findByAttemptIdAndQuestionId(attempt.getId(), questionId)
            .orElseGet(() -> answers.save(new TestAnswer(attempt.getId(), questionId)));
    // chấm lại lượt đã hoàn tất (T255): nhớ điểm cũ để chỉ báo học viên khi điểm thật sự đổi
    boolean regrading = attempt.getStatus() == AttemptStatus.COMPLETED;
    BigDecimal oldPoints = answer.getPoints();
    BigDecimal oldScore10 = attempt.getScore10();
    answer.grade(points, blankToNull(comment), by, now);

    List<TestAnswer> saved = answers.findByAttemptId(attempt.getId());
    List<AttemptUnknownWord> words =
        unknownWords.findByAttemptIdOrderByCreatedAtAscWordAsc(attempt.getId());
    Evaluation evaluation =
        evaluator.evaluate(
            version,
            saved,
            words.stream().map(AttemptUnknownWord::getWord).toList(),
            false,
            allowed);
    Map<UUID, String> names = writer.write(attempt.getId(), evaluation, now);
    boolean completed = apply(attempt, evaluation);
    if (completed) {
      events.publishEvent(
          new TestAttemptCompleted(
              attempt.getId(), attempt.getStudentId(), attempt.getSource().name(), true));
    } else if (regrading
        && (!sameNumber(oldPoints, points) || !sameNumber(oldScore10, attempt.getScore10()))) {
      events.publishEvent(
          new TestAttemptResultUpdated(
              attempt.getId(), attempt.getStudentId(), attempt.getSource().name(), now));
    }
    Optional<AssignmentTerms.Terms> terms = terms(attempt);
    return new GradeOutcome(
        completed,
        ResultAssembler.result(
            attempt,
            title(attempt),
            version,
            saved,
            evaluation.points(),
            Outcome.of(evaluation.diagnosis()),
            names,
            words,
            revealAnswers(attempt, terms),
            hideObjectivePoints(attempt, terms),
            true));
  }

  // ---------------------------------------------------------------- quyền

  /**
   * Nhân sự xem được lượt: giáo vụ, người được giao chấm, giáo viên phụ trách học viên (FR-S19).
   */
  public boolean isStaff(TestAttempt attempt, CurrentUser caller) {
    if (caller.hasRole(Role.ADMIN.name())) {
      return true;
    }
    if (!caller.hasRole(Role.TEACHER.name())) {
      return false;
    }
    return caller.id().equals(attempt.getGraderId())
        || enrollmentApi.isAssigned(caller.id(), attempt.getStudentId());
  }

  private Optional<Viewer> viewer(TestAttempt attempt, CurrentUser caller) {
    if (caller.hasRole(Role.STUDENT.name()) && attempt.getStudentId().equals(caller.id())) {
      return Optional.of(Viewer.OWNER);
    }
    return isStaff(attempt, caller) ? Optional.of(Viewer.STAFF) : Optional.empty();
  }

  /** Lượt của chính người gọi; người khác (kể cả nhân sự) → 404. */
  private TestAttempt owned(UUID attemptId, CurrentUser caller) {
    return attempts
        .findById(attemptId)
        .filter(a -> a.getStudentId().equals(caller.id()))
        .orElseThrow(this::notFound);
  }

  // ---------------------------------------------------------------- nội bộ

  /**
   * Chấm khi nộp (NFR-PERF-01: phiên bản một truy vấn, ghi kết quả một câu SQL). Lượt không còn tự
   * luận chờ chấm thì {@code COMPLETED} ngay và phát {@code TestAttemptCompleted(hadEssay=false)}.
   */
  private ResultView doSubmit(TestAttempt attempt, Instant now, boolean auto) {
    TestVersion version = loadVersion(attempt);
    List<TestAnswer> saved = answers.findByAttemptId(attempt.getId());
    List<AttemptUnknownWord> words =
        unknownWords.findByAttemptIdOrderByCreatedAtAscWordAsc(attempt.getId());
    Evaluation evaluation =
        evaluator.evaluate(
            version,
            saved,
            words.stream().map(AttemptUnknownWord::getWord).toList(),
            true,
            attempt.selectedQuestionIdSet());
    Map<UUID, String> names = writer.write(attempt.getId(), evaluation, now);
    Optional<AssignmentTerms.Terms> terms = terms(attempt);
    attempt.markSubmitted(now, auto, terms.map(AssignmentTerms.Terms::dueAt).orElse(null));
    if (apply(attempt, evaluation)) {
      events.publishEvent(
          new TestAttemptCompleted(
              attempt.getId(), attempt.getStudentId(), attempt.getSource().name(), false));
    }
    return ResultAssembler.result(
        attempt,
        title(attempt),
        version,
        saved,
        evaluation.points(),
        Outcome.of(evaluation.diagnosis()),
        names,
        words,
        revealAnswers(attempt, terms),
        hideObjectivePoints(attempt, terms),
        false);
  }

  /** So sánh theo giá trị ({@code 4} bằng {@code 4.0}); null chỉ bằng null. */
  private static boolean sameNumber(BigDecimal a, BigDecimal b) {
    return a == null ? b == null : b != null && a.compareTo(b) == 0;
  }

  private Optional<AssignmentTerms.Terms> terms(TestAttempt attempt) {
    return attempt.getAssignmentId() == null
        ? Optional.empty()
        : assignmentTerms.of(attempt.getAssignmentId());
  }

  /** Chỉ cho xem đáp án khi lượt đã hoàn tất (trước đó không bao giờ cho xem đáp án). */
  private static boolean revealAnswers(TestAttempt attempt, Optional<AssignmentTerms.Terms> terms) {
    return attempt.getStatus() == AttemptStatus.COMPLETED
        && terms.map(AssignmentTerms.Terms::revealAnswers).orElse(false);
  }

  /**
   * Lượt bài được giao của bài mục đích khác Dạy học: ẩn điểm từng câu trắc nghiệm (review U8 F1).
   * Không đọc được lần giao thì ẩn (an toàn hơn để lộ).
   */
  private static boolean hideObjectivePoints(
      TestAttempt attempt, Optional<AssignmentTerms.Terms> terms) {
    return attempt.getSource() == AttemptSource.ASSIGNMENT
        && terms.map(AssignmentTerms.Terms::hideObjectivePoints).orElse(true);
  }

  private static boolean apply(TestAttempt attempt, Evaluation e) {
    return attempt.applyResult(
        e.scoring().score(),
        e.scoring().maxScore(),
        e.scoring().score10(),
        e.diagnosis().overallCefr(),
        e.vocabLevel(),
        e.pending());
  }

  private AttemptView attemptView(TestAttempt attempt) {
    TestVersion version = loadVersion(attempt);
    return ResultAssembler.attemptView(
        attempt,
        title(attempt),
        version,
        answers.findByAttemptId(attempt.getId()),
        plays.findByAttemptId(attempt.getId()),
        unknownWords.findByAttemptIdOrderByCreatedAtAscWordAsc(attempt.getId()),
        clock.instant());
  }

  private TestVersion loadVersion(TestAttempt attempt) {
    return versions
        .findWithContentAndTopics(attempt.getVersionId())
        .orElseThrow(() -> new IllegalStateException("Thiếu phiên bản " + attempt.getVersionId()));
  }

  private String title(TestAttempt attempt) {
    return attempts.findTitleOfVersion(attempt.getVersionId()).orElse(null);
  }

  private Map<UUID, String> topicNames(Outcome outcome) {
    List<UUID> ids =
        outcome.topics().stream()
            .filter(com.englishplatform.learning.internal.test.scoring.Diagnosis.TopicScore::weak)
            .map(com.englishplatform.learning.internal.test.scoring.Diagnosis.TopicScore::topicId)
            .toList();
    Map<UUID, String> names = new HashMap<>();
    if (!ids.isEmpty()) {
      topicCatalog.findAllById(ids).forEach(t -> names.put(t.getId(), t.getName()));
    }
    return names;
  }

  /** Chuẩn hóa và kiểm danh sách từ gửi lên (≤ 50 từ, mỗi từ ≤ 64 ký tự, chỉ chữ cái). */
  static Set<String> normalizeWords(List<String> raw) {
    if (raw == null) {
      throw BusinessException.validation("words", "Thiếu danh sách từ");
    }
    if (raw.size() > MAX_WORDS) {
      throw BusinessException.validation("words", "Tối đa " + MAX_WORDS + " từ mỗi câu");
    }
    Set<String> result = new LinkedHashSet<>();
    for (String w : raw) {
      if (w != null && w.length() > MAX_WORD_LENGTH) {
        throw BusinessException.validation("words", "Mỗi từ tối đa " + MAX_WORD_LENGTH + " ký tự");
      }
      String n = PaperWords.normalize(w);
      if (n.isEmpty()) {
        continue;
      }
      if (n.length() > MAX_WORD_LENGTH || !PaperWords.MARKED_WORD.matcher(n).matches()) {
        throw BusinessException.validation("words", "Từ không hợp lệ: " + abbreviate(w));
      }
      result.add(n);
    }
    return result;
  }

  private static String abbreviate(String s) {
    return s.length() <= 20 ? s : s.substring(0, 20) + "…";
  }

  /** Literal mảng Postgres; phần tử đã được kiểm chỉ gồm chữ cái, nháy đơn, gạch nối. */
  private static String textArray(java.util.Collection<String> values) {
    return values.stream().map(v -> "\"" + v + "\"").collect(Collectors.joining(",", "{", "}"));
  }

  private static String uuidArray(List<UUID> ids) {
    if (ids == null) {
      return null;
    }
    List<String> parts = new ArrayList<>();
    for (UUID id : new LinkedHashSet<>(ids)) {
      if (id != null) {
        parts.add(id.toString());
      }
    }
    return parts.stream().collect(Collectors.joining(",", "{", "}"));
  }

  private static String blankToNull(String s) {
    return s == null || s.isBlank() ? null : s.strip();
  }

  private BusinessException notFound() {
    return new BusinessException(ErrorCode.NOT_FOUND);
  }
}
