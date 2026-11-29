package com.englishplatform.learning.internal.test.delivery;

import static org.assertj.core.api.Assertions.assertThat;

import com.englishplatform.learning.internal.test.authoring.GroupKind;
import com.englishplatform.learning.internal.test.authoring.QuestionType;
import com.englishplatform.learning.internal.test.authoring.Skill;
import com.englishplatform.learning.internal.test.authoring.TestOption;
import com.englishplatform.learning.internal.test.authoring.TestQuestion;
import com.englishplatform.learning.internal.test.authoring.TestVersion;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

/**
 * U8 (T191, FR-S25, NFR-SEC-03): cờ nộp trễ của lượt bài được giao; đáp án đúng và giải thích chỉ
 * trả khi lượt {@code ASSIGNMENT} đã {@code COMPLETED} và lần giao cho xem đáp án; hướng dẫn chấm
 * không bao giờ trả.
 */
class AssignmentAttemptTest {

  private static final Instant START = Instant.parse("2026-11-27T02:00:00Z");

  @Nested
  class Late {

    @ParameterizedTest
    @CsvSource({
      // nộp lúc, hạn làm, trễ
      "2026-11-27T02:59:59Z, 2026-11-27T03:00:00Z, false",
      "2026-11-27T03:00:00Z, 2026-11-27T03:00:00Z, false",
      "2026-11-27T03:00:01Z, 2026-11-27T03:00:00Z, true",
      "2026-11-28T00:00:00Z, , false"
    })
    void lateOnlyWhenSubmittedStrictlyAfterDueAt(String submitted, String due, boolean late) {
      TestAttempt attempt =
          new TestAttempt(
              UUID.randomUUID(),
              UUID.randomUUID(),
              AttemptSource.ASSIGNMENT,
              UUID.randomUUID(),
              START,
              null);
      attempt.markSubmitted(
          Instant.parse(submitted), false, due == null ? null : Instant.parse(due));
      assertThat(attempt.isLate()).isEqualTo(late);
      assertThat(attempt.getSubmittedAt()).isEqualTo(Instant.parse(submitted));
    }

    /**
     * Review U8 F2: lượt có giờ tự nộp (job hoặc GET chạy sau {@code deadline + 30 s}) tính trễ
     * theo {@code deadlineAt}, không theo lúc job chạy: bắt đầu sao cho {@code deadlineAt == dueAt}
     * thì không trễ.
     */
    @ParameterizedTest
    @CsvSource({
      // phút làm bài, hạn làm, lúc ghi nhận nộp, tự nộp, trễ
      "30, 2026-11-27T02:30:00Z, 2026-11-27T02:31:30Z, true, false",
      "30, 2026-11-27T02:30:00Z, 2026-11-27T02:30:45Z, true, false",
      "30, 2026-11-27T02:29:00Z, 2026-11-27T02:31:30Z, true, true",
      "30, 2026-11-27T02:30:00Z, 2026-11-27T02:30:10Z, false, true",
      "30, 2026-11-27T03:00:00Z, 2026-11-27T02:31:30Z, true, false"
    })
    void autoSubmitIsLateOnlyWhenTheDeadlineWasPastDueAt(
        int minutes, String due, String recorded, boolean auto, boolean late) {
      TestAttempt attempt =
          new TestAttempt(
              UUID.randomUUID(),
              UUID.randomUUID(),
              AttemptSource.ASSIGNMENT,
              UUID.randomUUID(),
              START,
              minutes);
      attempt.markSubmitted(Instant.parse(recorded), auto, Instant.parse(due));
      assertThat(attempt.isLate()).isEqualTo(late);
      assertThat(attempt.getSubmittedAt()).isEqualTo(Instant.parse(recorded));
    }

    @Test
    void placementIsNeverLate() {
      TestAttempt attempt =
          new TestAttempt(
              UUID.randomUUID(), UUID.randomUUID(), AttemptSource.PLACEMENT, null, START, 30);
      attempt.markSubmitted(START.plusSeconds(86_400), true, null);
      assertThat(attempt.isLate()).isFalse();
    }
  }

  @Nested
  class Reveal {

    private TestVersion version;
    private TestQuestion choice;
    private TestQuestion essay;

    @BeforeEach
    void setUp() {
      version = new TestVersion(UUID.randomUUID(), 1);
      version.setContent("Hướng dẫn", null, new int[] {20, 40, 60, 75, 90}, false);
      choice =
          version
              .addGroup(GroupKind.SINGLE, null, null, null)
              .addQuestion(
                  QuestionType.SINGLE_CHOICE,
                  "She ___ a teacher.",
                  Skill.GRAMMAR_VOCAB,
                  BigDecimal.ONE,
                  "Động từ to be",
                  null,
                  null);
      choice.addOption("is", true);
      choice.addOption("are", false);
      essay =
          version
              .addGroup(GroupKind.SINGLE, null, null, null)
              .addQuestion(
                  QuestionType.ESSAY,
                  "Viết về gia đình",
                  Skill.WRITING,
                  new BigDecimal("5"),
                  "Gợi ý bài mẫu",
                  "Hướng dẫn chấm bí mật",
                  120);
    }

    private TestAttempt attempt(AttemptSource source, AttemptStatus target) {
      TestAttempt a =
          new TestAttempt(
              version.getId(),
              UUID.randomUUID(),
              source,
              source == AttemptSource.ASSIGNMENT ? UUID.randomUUID() : null,
              START,
              null);
      if (target != AttemptStatus.IN_PROGRESS) {
        a.markSubmitted(START.plusSeconds(600), false, null);
        a.applyResult(
            BigDecimal.ONE,
            new BigDecimal("6"),
            null,
            null,
            null,
            target == AttemptStatus.AWAITING_GRADING);
      }
      assertThat(a.getStatus()).isEqualTo(target);
      return a;
    }

    private ResultView result(TestAttempt attempt, boolean reveal) {
      return result(attempt, reveal, false, Map.of());
    }

    private ResultView result(
        TestAttempt attempt,
        boolean reveal,
        boolean hideObjectivePoints,
        Map<UUID, BigDecimal> points) {
      return result(attempt, reveal, hideObjectivePoints, points, false);
    }

    private ResultView result(
        TestAttempt attempt,
        boolean reveal,
        boolean hideObjectivePoints,
        Map<UUID, BigDecimal> points,
        boolean staffViewer) {
      return ResultAssembler.result(
          attempt,
          "Bài dạy học",
          version,
          List.of(),
          points,
          new ResultAssembler.Outcome(List.of(), List.of(), List.of()),
          Map.of(),
          List.of(),
          reveal,
          hideObjectivePoints,
          staffViewer);
    }

    /**
     * Review U8 F1 (M-2, SC-S05): bài mục đích khác Dạy học (lượt giao của bài Cả hai) không trả
     * điểm từng câu trắc nghiệm, kể cả khi đã hoàn tất; câu tự luận vẫn có điểm. Bài Dạy học giữ
     * điểm từng câu (FR-S26).
     */
    @Test
    void hidesObjectivePointsWhenRequestedButKeepsEssayPoints() {
      Map<UUID, BigDecimal> points =
          Map.of(choice.getId(), BigDecimal.ONE, essay.getId(), new BigDecimal("3"));
      for (AttemptStatus status :
          List.of(AttemptStatus.AWAITING_GRADING, AttemptStatus.COMPLETED)) {
        ResultView hidden = result(attempt(AttemptSource.ASSIGNMENT, status), false, true, points);
        assertThat(row(hidden, choice).points()).as("%s", status).isNull();
        assertThat(row(hidden, essay).points()).isEqualByComparingTo("3");

        ResultView teaching =
            result(attempt(AttemptSource.ASSIGNMENT, status), false, false, points);
        assertThat(row(teaching, choice).points()).isEqualByComparingTo("1");
      }
      // test đầu vào luôn ẩn, kể cả khi cờ không bật
      ResultView placement =
          result(attempt(AttemptSource.PLACEMENT, AttemptStatus.COMPLETED), false, false, points);
      assertThat(row(placement, choice).points()).isNull();
      assertThat(row(placement, essay).points()).isEqualByComparingTo("3");
    }

    /**
     * T249 (Clarification 2026-11-29, FR-S19): nhân sự (giáo vụ, người chấm, giáo viên phụ trách)
     * thấy điểm từng câu trắc nghiệm ở màn chấm và hồ sơ; chỉ chủ lượt bị ẩn. Đáp án vẫn không trả.
     */
    @Test
    void staffViewerSeesObjectivePointsOfPlacementAndBothAttempts() {
      Map<UUID, BigDecimal> points =
          Map.of(choice.getId(), BigDecimal.ONE, essay.getId(), new BigDecimal("3"));
      ResultView placement =
          result(
              attempt(AttemptSource.PLACEMENT, AttemptStatus.COMPLETED), true, false, points, true);
      assertThat(row(placement, choice).points()).isEqualByComparingTo("1");
      assertThat(row(placement, choice).correctOptionIds()).isNull();
      ResultView both =
          result(
              attempt(AttemptSource.ASSIGNMENT, AttemptStatus.AWAITING_GRADING),
              false,
              true,
              points,
              true);
      assertThat(row(both, choice).points()).isEqualByComparingTo("1");
      assertThat(row(both, essay).points()).isEqualByComparingTo("3");
    }

    private ResultView.AnswerResult row(ResultView view, TestQuestion q) {
      return view.answers().stream()
          .filter(a -> a.questionId().equals(q.getId()))
          .findFirst()
          .orElseThrow();
    }

    @Test
    void completedAssignmentWithRevealHasCorrectOptionsAndExplanation() {
      ResultView view = result(attempt(AttemptSource.ASSIGNMENT, AttemptStatus.COMPLETED), true);
      UUID correct =
          choice.getOptions().stream()
              .filter(TestOption::isCorrect)
              .findFirst()
              .orElseThrow()
              .getId();
      assertThat(row(view, choice).correctOptionIds()).containsExactly(correct);
      assertThat(row(view, choice).explanation()).isEqualTo("Động từ to be");
      assertThat(row(view, essay).correctOptionIds()).isNull();
      assertThat(row(view, essay).explanation()).isEqualTo("Gợi ý bài mẫu");
    }

    @Test
    void noRevealFlagOrNotCompletedOrPlacementHidesAnswerKeys() {
      List<ResultView> hidden =
          List.of(
              result(attempt(AttemptSource.ASSIGNMENT, AttemptStatus.COMPLETED), false),
              result(attempt(AttemptSource.ASSIGNMENT, AttemptStatus.AWAITING_GRADING), true),
              result(attempt(AttemptSource.PLACEMENT, AttemptStatus.COMPLETED), true));
      for (ResultView view : hidden) {
        for (ResultView.AnswerResult a : view.answers()) {
          assertThat(a.correctOptionIds()).isNull();
          assertThat(a.explanation()).isNull();
        }
      }
    }

    @Test
    void revealsOnlyForCompletedAssignmentWithFlag() {
      for (AttemptSource source : AttemptSource.values()) {
        for (AttemptStatus status : AttemptStatus.values()) {
          for (boolean flag : new boolean[] {true, false}) {
            assertThat(ResultAssembler.revealsAnswers(source, status, flag))
                .as("%s %s %s", source, status, flag)
                .isEqualTo(
                    flag
                        && source == AttemptSource.ASSIGNMENT
                        && status == AttemptStatus.COMPLETED);
          }
        }
      }
    }

    @Test
    void jsonNeverHasRubricAndHasNoAnswerKeysWhenHidden() throws Exception {
      JsonMapper json = JsonMapper.builder().build();
      String revealed =
          json.writeValueAsString(
              result(attempt(AttemptSource.ASSIGNMENT, AttemptStatus.COMPLETED), true));
      assertThat(revealed).contains("correctOptionIds").doesNotContain("rubric", "bí mật");
      String hidden =
          json.writeValueAsString(
              result(attempt(AttemptSource.ASSIGNMENT, AttemptStatus.AWAITING_GRADING), true));
      assertThat(hidden).doesNotContain("correctOptionIds", "explanation", "rubric");
    }
  }
}
