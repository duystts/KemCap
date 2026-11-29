package com.englishplatform.learning.internal.test.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.englishplatform.learning.internal.test.authoring.QuestionType;
import com.englishplatform.learning.internal.test.authoring.Skill;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Chấm điểm và quy đổi CEFR/0–10 (FR-S10, FR-S17, FR-S26, NFR-REL-01, research R-14, spec M-20):
 * bảng đối chiếu tay, viết trước phần cài đặt (constitution IV).
 */
class TestScoringTest {

  private static final UUID A = UUID.randomUUID();
  private static final UUID B = UUID.randomUUID();
  private static final UUID C = UUID.randomUUID();
  private static final UUID D = UUID.randomUUID();

  private final List<TestScoring.Question> questions = new ArrayList<>();
  private final Map<UUID, Set<UUID>> selections = new HashMap<>();
  private final Map<UUID, BigDecimal> essayPoints = new HashMap<>();

  private static BigDecimal dec(String v) {
    return new BigDecimal(v);
  }

  private UUID single(Skill skill, String points, UUID correct) {
    UUID id = UUID.randomUUID();
    questions.add(
        new TestScoring.Question(
            id, QuestionType.SINGLE_CHOICE, skill, dec(points), Set.of(correct)));
    return id;
  }

  private UUID multi(Skill skill, String points, UUID... correct) {
    UUID id = UUID.randomUUID();
    questions.add(
        new TestScoring.Question(
            id, QuestionType.MULTI_CHOICE, skill, dec(points), Set.of(correct)));
    return id;
  }

  private UUID essay(Skill skill, String points) {
    UUID id = UUID.randomUUID();
    questions.add(new TestScoring.Question(id, QuestionType.ESSAY, skill, dec(points), Set.of()));
    return id;
  }

  private ScoringResult score() {
    return TestScoring.score(questions, selections, essayPoints, CefrBands.DEFAULT);
  }

  private static SkillResult skill(ScoringResult r, Skill skill) {
    return r.skills().stream().filter(s -> s.skill() == skill).findFirst().orElseThrow();
  }

  @Nested
  class SingleChoice {

    @Test
    void correctAnswerEarnsFullPoints() {
      UUID q = single(Skill.GRAMMAR_VOCAB, "2.5", A);
      selections.put(q, Set.of(A));
      assertThat(score().perQuestionPoints().get(q)).isEqualByComparingTo("2.5");
    }

    @Test
    void wrongAnswerEarnsZero() {
      UUID q = single(Skill.GRAMMAR_VOCAB, "2", A);
      selections.put(q, Set.of(B));
      assertThat(score().perQuestionPoints().get(q)).isEqualByComparingTo("0");
    }

    @Test
    void blankAnswerEarnsZero() {
      UUID q = single(Skill.GRAMMAR_VOCAB, "2", A);
      assertThat(score().perQuestionPoints().get(q)).isEqualByComparingTo("0");
    }

    @Test
    void emptySelectionEarnsZero() {
      UUID q = single(Skill.GRAMMAR_VOCAB, "2", A);
      selections.put(q, Set.of());
      assertThat(score().perQuestionPoints().get(q)).isEqualByComparingTo("0");
    }

    @Test
    void selectingCorrectPlusAnotherEarnsZero() {
      UUID q = single(Skill.GRAMMAR_VOCAB, "2", A);
      selections.put(q, Set.of(A, B));
      assertThat(score().perQuestionPoints().get(q)).isEqualByComparingTo("0");
    }
  }

  @Nested
  class MultiChoice {

    @Test
    void exactSetEarnsFullPoints() {
      UUID q = multi(Skill.READING, "3", A, B);
      selections.put(q, Set.of(A, B));
      assertThat(score().perQuestionPoints().get(q)).isEqualByComparingTo("3");
    }

    @Test
    void missingOneCorrectEarnsZero() {
      UUID q = multi(Skill.READING, "3", A, B);
      selections.put(q, Set.of(A));
      assertThat(score().perQuestionPoints().get(q)).isEqualByComparingTo("0");
    }

    @Test
    void extraWrongOptionEarnsZero() {
      UUID q = multi(Skill.READING, "3", A, B);
      selections.put(q, Set.of(A, B, C));
      assertThat(score().perQuestionPoints().get(q)).isEqualByComparingTo("0");
    }

    @Test
    void emptySelectionEarnsZero() {
      UUID q = multi(Skill.READING, "3", A, B);
      selections.put(q, Set.of());
      assertThat(score().perQuestionPoints().get(q)).isEqualByComparingTo("0");
    }

    @Test
    void blankAnswerEarnsZero() {
      UUID q = multi(Skill.READING, "3", A);
      assertThat(score().perQuestionPoints().get(q)).isEqualByComparingTo("0");
    }

    @Test
    void wrongOnlyEarnsZero() {
      UUID q = multi(Skill.READING, "3", A, B);
      selections.put(q, Set.of(C, D));
      assertThat(score().perQuestionPoints().get(q)).isEqualByComparingTo("0");
    }
  }

  @Nested
  class Essay {

    @Test
    void ungradedEssayIsPendingWithNoPoints() {
      UUID q = essay(Skill.WRITING, "5");
      ScoringResult r = score();
      assertThat(r.perQuestionPoints()).containsKey(q);
      assertThat(r.perQuestionPoints().get(q)).isNull();
      assertThat(r.pending()).isTrue();
    }

    @Test
    void gradedEssayUsesGraderPoints() {
      UUID q = essay(Skill.WRITING, "5");
      essayPoints.put(q, dec("3.5"));
      ScoringResult r = score();
      assertThat(r.perQuestionPoints().get(q)).isEqualByComparingTo("3.5");
      assertThat(r.pending()).isFalse();
    }

    @Test
    void skillWithUngradedEssayIsPendingWithoutCefr() {
      UUID choice = single(Skill.WRITING, "5", A);
      selections.put(choice, Set.of(A));
      essay(Skill.WRITING, "5");
      SkillResult writing = skill(score(), Skill.WRITING);
      assertThat(writing.pending()).isTrue();
      assertThat(writing.cefr()).isNull();
      assertThat(writing.earned()).isEqualByComparingTo("5");
      assertThat(writing.max()).isEqualByComparingTo("10");
    }

    @Test
    void otherSkillsStillGetCefrWhileEssayPending() {
      UUID choice = single(Skill.GRAMMAR_VOCAB, "1", A);
      selections.put(choice, Set.of(A));
      essay(Skill.WRITING, "5");
      SkillResult grammar = skill(score(), Skill.GRAMMAR_VOCAB);
      assertThat(grammar.pending()).isFalse();
      assertThat(grammar.cefr()).isEqualTo(CefrLevel.C2);
    }

    @Test
    void score10IsNullWhilePending() {
      essay(Skill.WRITING, "5");
      assertThat(score().score10()).isNull();
    }
  }

  @Nested
  class Skills {

    @Test
    void earnedOverMaxPerSkill() {
      UUID q1 = single(Skill.LISTENING, "2", A);
      UUID q2 = single(Skill.LISTENING, "3", A);
      selections.put(q1, Set.of(A));
      selections.put(q2, Set.of(B));
      SkillResult listening = skill(score(), Skill.LISTENING);
      assertThat(listening.earned()).isEqualByComparingTo("2");
      assertThat(listening.max()).isEqualByComparingTo("5");
      assertThat(listening.pending()).isFalse();
      assertThat(listening.cefr()).isEqualTo(CefrLevel.B1); // 40%
    }

    @Test
    void skillWithoutQuestionsHasNoRow() {
      single(Skill.LISTENING, "2", A);
      assertThat(score().skills())
          .extracting(SkillResult::skill)
          .containsExactly(Skill.LISTENING)
          .doesNotContain(Skill.SPEAKING, Skill.WRITING);
    }

    @Test
    void skillsFollowEnumOrder() {
      single(Skill.GRAMMAR_VOCAB, "1", A);
      single(Skill.LISTENING, "1", A);
      single(Skill.READING, "1", A);
      assertThat(score().skills())
          .extracting(SkillResult::skill)
          .containsExactly(Skill.LISTENING, Skill.READING, Skill.GRAMMAR_VOCAB);
    }

    @Test
    void allWrongIsA1() {
      UUID q = single(Skill.READING, "4", A);
      selections.put(q, Set.of(B));
      assertThat(skill(score(), Skill.READING).cefr()).isEqualTo(CefrLevel.A1);
    }
  }

  /** Ngưỡng mặc định {20,40,60,75,90}, phần trăm làm tròn 2 chữ số trước khi so. */
  @ParameterizedTest(name = "{0}/{1} → {2}")
  @CsvSource({
    "0, 100, A1",
    "19.99, 100, A1",
    "20, 100, A2",
    "39.99, 100, A2",
    "40, 100, B1",
    "59.99, 100, B1",
    "60, 100, B2",
    "74.99, 100, B2",
    "75, 100, C1",
    "89.99, 100, C1",
    "90, 100, C2",
    "100, 100, C2",
    // 1/3 = 33.33% → A2; 2/3 = 66.67% → B2; 0.6/3 = 20% → A2
    "1, 3, A2",
    "2, 3, B2",
    "0.6, 3, A2",
    // 17.995/90 = 19.9944…% → 19.99 → A1; 17.996/90 = 19.9955…% → 20.00 → A2 (làm tròn 2 số)
    "17.995, 90, A1",
    "17.996, 90, A2"
  })
  void cefrBoundaries(String earned, String max, CefrLevel expected) {
    BigDecimal percent = TestScoring.percent(dec(earned), dec(max));
    assertThat(CefrBands.DEFAULT.levelOf(percent)).isEqualTo(expected);
  }

  @Test
  void percentRoundsToTwoDecimalsHalfUp() {
    assertThat(TestScoring.percent(dec("1"), dec("3"))).isEqualByComparingTo("33.33");
    assertThat(TestScoring.percent(dec("2"), dec("3"))).isEqualByComparingTo("66.67");
    assertThat(TestScoring.percent(dec("1"), dec("8"))).isEqualByComparingTo("12.50");
  }

  @Test
  void customBandsAreUsed() {
    CefrBands strict = new CefrBands(30, 50, 70, 85, 95);
    UUID q1 = single(Skill.READING, "1", A);
    single(Skill.READING, "3", A);
    selections.put(q1, Set.of(A)); // 25%
    ScoringResult r = TestScoring.score(questions, selections, essayPoints, strict);
    assertThat(skill(r, Skill.READING).cefr()).isEqualTo(CefrLevel.A1);
  }

  @Nested
  class Overall {

    @Test
    void scoreAndMaxSumAllQuestions() {
      UUID q1 = single(Skill.LISTENING, "2", A);
      UUID q2 = multi(Skill.READING, "3", A, B);
      essay(Skill.WRITING, "5");
      selections.put(q1, Set.of(A));
      selections.put(q2, Set.of(A, B));
      ScoringResult r = score();
      assertThat(r.score()).isEqualByComparingTo("5");
      assertThat(r.maxScore()).isEqualByComparingTo("10");
    }

    /** M-20: mức tổng tính trên các câu đã chấm (bỏ tự luận chưa chấm). */
    @Test
    void overallCefrUsesGradedQuestionsOnly() {
      UUID q1 = single(Skill.LISTENING, "2", A);
      single(Skill.READING, "3", A);
      essay(Skill.WRITING, "5");
      selections.put(q1, Set.of(A)); // 2/5 = 40% → B1 (tự luận chưa chấm không tính)
      assertThat(score().overallCefr()).isEqualTo(CefrLevel.B1);
    }

    @Test
    void overallCefrIncludesGradedEssays() {
      UUID q1 = single(Skill.LISTENING, "2", A);
      UUID e = essay(Skill.WRITING, "8");
      selections.put(q1, Set.of(A));
      essayPoints.put(e, dec("7")); // 9/10 = 90% → C2
      assertThat(score().overallCefr()).isEqualTo(CefrLevel.C2);
    }

    @Test
    void overallCefrNullWhenNothingGraded() {
      essay(Skill.WRITING, "5");
      assertThat(score().overallCefr()).isNull();
    }

    @Test
    void emptyTestScoresZeroWithoutLevels() {
      ScoringResult r = score();
      assertThat(r.score()).isEqualByComparingTo("0");
      assertThat(r.maxScore()).isEqualByComparingTo("0");
      assertThat(r.skills()).isEmpty();
      assertThat(r.overallCefr()).isNull();
      assertThat(r.score10()).isNull();
    }
  }

  /** Thang 0–10 làm tròn 0,1 HALF_UP (R-14), kể cả ca x,x5. */
  @ParameterizedTest(name = "{0}/{1} → {2}")
  @CsvSource({
    "29, 40, 7.3", // 7.25 → 7.3
    "29.5, 40, 7.4", // 7.375 → 7.4
    "1, 8, 1.3", // 1.25 → 1.3
    "3, 8, 3.8", // 3.75 → 3.8
    "1, 3, 3.3", // 3.333 → 3.3
    "2, 3, 6.7", // 6.667 → 6.7
    "0, 7, 0.0",
    "7, 7, 10.0",
    "0.45, 1, 4.5"
  })
  void score10RoundsHalfUp(String score, String max, String expected) {
    assertThat(TestScoring.score10(dec(score), dec(max))).isEqualByComparingTo(expected);
  }

  @Test
  void score10OnCompleteResult() {
    UUID q1 = single(Skill.GRAMMAR_VOCAB, "29", A);
    single(Skill.GRAMMAR_VOCAB, "11", A);
    selections.put(q1, Set.of(A));
    ScoringResult r = score();
    assertThat(r.score10()).isEqualByComparingTo("7.3");
    assertThat(r.score10().scale()).isEqualTo(1);
  }

  @Test
  void decimalPointsStayExact() {
    UUID q1 = single(Skill.GRAMMAR_VOCAB, "0.1", A);
    UUID q2 = single(Skill.GRAMMAR_VOCAB, "0.2", A);
    selections.put(q1, Set.of(A));
    selections.put(q2, Set.of(A));
    assertThat(score().score()).isEqualByComparingTo("0.3");
  }

  /** T107 (U5): chấm lại sau khi có điểm tự luận và kiểm khoảng điểm chấm tay (FR-S18). */
  @Nested
  class Regrade {

    @Test
    void gradingLastEssayClearsPendingAndSetsCefr() {
      UUID q1 = single(Skill.WRITING, "1", A);
      UUID e = essay(Skill.WRITING, "4");
      selections.put(q1, Set.of(A));
      ScoringResult before = score();
      assertThat(skill(before, Skill.WRITING).pending()).isTrue();
      assertThat(skill(before, Skill.WRITING).cefr()).isNull();
      assertThat(before.pending()).isTrue();

      essayPoints.put(e, dec("3"));
      ScoringResult after = score();
      SkillResult writing = skill(after, Skill.WRITING);
      assertThat(writing.pending()).isFalse();
      assertThat(writing.earned()).isEqualByComparingTo("4");
      assertThat(writing.cefr()).isEqualTo(CefrLevel.C1); // 80 %
      assertThat(after.pending()).isFalse();
      assertThat(after.score10()).isEqualByComparingTo("8.0");
    }

    @Test
    void overallCefrUpdatesAfterEssayIsGraded() {
      UUID q1 = single(Skill.GRAMMAR_VOCAB, "1", A);
      UUID e = essay(Skill.WRITING, "9");
      selections.put(q1, Set.of(A));
      assertThat(score().overallCefr()).isEqualTo(CefrLevel.C2); // chỉ câu đã chấm: 1/1

      essayPoints.put(e, dec("0"));
      assertThat(score().overallCefr()).isEqualTo(CefrLevel.A1); // 1/10
    }

    @ParameterizedTest
    @CsvSource({"0, 5", "5, 5", "2.5, 5", "0.01, 0.5"})
    void pointsInsideRangeAreAccepted(String points, String max) {
      TestScoring.requirePointsInRange(dec(points), dec(max));
    }

    @ParameterizedTest
    @CsvSource({"-0.01, 5", "5.01, 5", "6, 5", "-1, 1"})
    void pointsOutsideRangeAreRejected(String points, String max) {
      org.assertj.core.api.Assertions.assertThatThrownBy(
              () -> TestScoring.requirePointsInRange(dec(points), dec(max)))
          .isInstanceOfSatisfying(
              com.englishplatform.shared.web.BusinessException.class,
              ex ->
                  assertThat(ex.code())
                      .isEqualTo(com.englishplatform.shared.web.ErrorCode.POINTS_OUT_OF_RANGE));
    }

    @Test
    void nullPointsAreRejected() {
      org.assertj.core.api.Assertions.assertThatThrownBy(
              () -> TestScoring.requirePointsInRange(null, dec("5")))
          .isInstanceOf(com.englishplatform.shared.web.BusinessException.class);
    }
  }
}
