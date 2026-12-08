package com.englishplatform.learning.internal.test.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.englishplatform.learning.internal.test.authoring.Knowledge;
import com.englishplatform.learning.internal.test.authoring.Skill;
import com.englishplatform.learning.internal.test.vocab.VocabLevel;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Chẩn đoán theo nhãn câu hỏi (FR-S17 bản 2026-11-25, FR-S31, R-20, R-21, NFR-REL-11): bảng đối
 * chiếu tay, viết trước phần cài đặt (constitution IV, T231).
 */
class DiagnosisTest {

  private static final DiagnosisProperties P = DiagnosisProperties.DEFAULTS;
  private static final UUID PREP = UUID.randomUUID();
  private static final UUID PAST = UUID.randomUUID();
  private static final UUID TRAVEL = UUID.randomUUID();

  private final List<Diagnosis.Item> items = new ArrayList<>();

  private static BigDecimal dec(String v) {
    return new BigDecimal(v);
  }

  /** Câu 1 điểm, đúng ({@code ok=true}) hoặc sai. */
  private void q(Skill skill, CefrLevel level, boolean ok, UUID... topics) {
    q(skill, level, Knowledge.GRAMMAR, ok, topics);
  }

  private void q(Skill skill, CefrLevel level, Knowledge knowledge, boolean ok, UUID... topics) {
    items.add(
        new Diagnosis.Item(
            UUID.randomUUID(),
            skill,
            level,
            knowledge,
            Set.of(topics),
            BigDecimal.ONE,
            ok ? BigDecimal.ONE : BigDecimal.ZERO));
  }

  /** Tự luận chưa chấm. */
  private void pendingEssay(Skill skill, CefrLevel level) {
    items.add(
        new Diagnosis.Item(
            UUID.randomUUID(), skill, level, Knowledge.COMPREHENSION, Set.of(), dec("5"), null));
  }

  private Diagnosis.Result run() {
    return Diagnosis.evaluate(items, CefrBands.DEFAULT, P);
  }

  private static Diagnosis.SkillLevel skill(Diagnosis.Result r, Skill skill) {
    return r.skills().stream().filter(s -> s.skill() == skill).findFirst().orElseThrow();
  }

  @Nested
  class LevelByQuestion {

    @Test
    void passesLevelAtSeventyPercentAndAllLowerLevels() {
      // A1: 3/3, A2: 7/10 = 0,70 → đạt; B1: 2/3 = 0,67 → dừng
      for (int i = 0; i < 3; i++) {
        q(Skill.GRAMMAR_VOCAB, CefrLevel.A1, true);
      }
      for (int i = 0; i < 10; i++) {
        q(Skill.GRAMMAR_VOCAB, CefrLevel.A2, i < 7);
      }
      q(Skill.GRAMMAR_VOCAB, CefrLevel.B1, true);
      q(Skill.GRAMMAR_VOCAB, CefrLevel.B1, true);
      q(Skill.GRAMMAR_VOCAB, CefrLevel.B1, false);

      Diagnosis.SkillLevel s = skill(run(), Skill.GRAMMAR_VOCAB);
      assertThat(s.cefr()).isEqualTo("A2");
      assertThat(s.earned()).isEqualByComparingTo("12");
      assertThat(s.max()).isEqualByComparingTo("16");
      assertThat(s.pending()).isFalse();
    }

    @Test
    void failingLowerLevelStopsEvenIfHigherLevelIsPassed() {
      q(Skill.READING, CefrLevel.A1, false);
      q(Skill.READING, CefrLevel.A1, true); // 0,50
      q(Skill.READING, CefrLevel.B1, true);
      q(Skill.READING, CefrLevel.B1, true);
      assertThat(skill(run(), Skill.READING).cefr()).isEqualTo(Diagnosis.BELOW_A1);
    }

    @Test
    void levelWithoutQuestionsIsSkipped() {
      // không có câu A2, B2: A1 đạt, B1 đạt → B1; C1 trượt
      q(Skill.LISTENING, CefrLevel.A1, true);
      q(Skill.LISTENING, CefrLevel.B1, true);
      q(Skill.LISTENING, CefrLevel.C1, false);
      assertThat(skill(run(), Skill.LISTENING).cefr()).isEqualTo("B1");
    }

    @Test
    void allLevelsPassedGivesHighestLevelPresent() {
      q(Skill.READING, CefrLevel.A1, true);
      q(Skill.READING, CefrLevel.C2, true);
      assertThat(skill(run(), Skill.READING).cefr()).isEqualTo("C2");
    }

    @Test
    void failingA1IsBelowA1() {
      q(Skill.GRAMMAR_VOCAB, CefrLevel.A1, false);
      q(Skill.GRAMMAR_VOCAB, CefrLevel.A1, false);
      q(Skill.GRAMMAR_VOCAB, CefrLevel.A2, true);
      assertThat(skill(run(), Skill.GRAMMAR_VOCAB).cefr()).isEqualTo(Diagnosis.BELOW_A1);
    }

    @Test
    void customPassRatioIsUsed() {
      q(Skill.READING, CefrLevel.A1, true);
      q(Skill.READING, CefrLevel.A1, false); // 0,50
      DiagnosisProperties half = new DiagnosisProperties(dec("0.50"), dec("0.50"), 2, dec("0.90"));
      assertThat(skill(Diagnosis.evaluate(items, CefrBands.DEFAULT, half), Skill.READING).cefr())
          .isEqualTo("A1");
    }

    @Test
    void partialEssayPointsCountByRatio() {
      items.add(
          new Diagnosis.Item(
              UUID.randomUUID(),
              Skill.WRITING,
              CefrLevel.B1,
              Knowledge.COMPREHENSION,
              Set.of(),
              dec("10"),
              dec("7")));
      assertThat(skill(run(), Skill.WRITING).cefr()).isEqualTo("B1");
    }

    @Test
    void skillWithUngradedEssayIsPendingWithoutLevel() {
      q(Skill.WRITING, CefrLevel.A1, true);
      pendingEssay(Skill.WRITING, CefrLevel.B1);
      q(Skill.READING, CefrLevel.A1, true);

      Diagnosis.Result r = run();
      Diagnosis.SkillLevel writing = skill(r, Skill.WRITING);
      assertThat(writing.pending()).isTrue();
      assertThat(writing.cefr()).isNull();
      assertThat(writing.earned()).isEqualByComparingTo("1");
      assertThat(writing.max()).isEqualByComparingTo("6");
      assertThat(skill(r, Skill.READING).cefr()).isEqualTo("A1");
      assertThat(r.pending()).isTrue();
    }

    @Test
    void overallUsesSameRuleOnAllGradedQuestions() {
      q(Skill.READING, CefrLevel.A1, true);
      q(Skill.LISTENING, CefrLevel.A1, true);
      q(Skill.READING, CefrLevel.A2, true);
      q(Skill.LISTENING, CefrLevel.A2, false); // A2: 1/2 → dừng ở A1
      pendingEssay(Skill.WRITING, CefrLevel.C1); // chưa chấm: không tính
      assertThat(run().overallCefr()).isEqualTo("A1");
    }

    @Test
    void overallIsNullWhenNothingGraded() {
      pendingEssay(Skill.WRITING, CefrLevel.A1);
      assertThat(run().overallCefr()).isNull();
    }

    @Test
    void skillsFollowEnumOrderAndMissingSkillHasNoRow() {
      q(Skill.GRAMMAR_VOCAB, CefrLevel.A1, true);
      q(Skill.LISTENING, CefrLevel.A1, true);
      assertThat(run().skills())
          .extracting(Diagnosis.SkillLevel::skill)
          .containsExactly(Skill.LISTENING, Skill.GRAMMAR_VOCAB);
    }
  }

  @Nested
  class FallbackBands {

    @Test
    void unlabelledTeachingTestUsesPercentBands() {
      // một câu thiếu mức → cả bài dùng bảng %: 3/5 = 60 % → B2
      q(Skill.READING, CefrLevel.A1, true);
      q(Skill.READING, null, true);
      q(Skill.READING, null, true);
      q(Skill.READING, null, false);
      q(Skill.READING, null, false);
      Diagnosis.Result r = run();
      assertThat(skill(r, Skill.READING).cefr()).isEqualTo("B2");
      assertThat(r.overallCefr()).isEqualTo("B2");
    }

    @Test
    void fallbackNeverGivesBelowA1() {
      q(Skill.READING, null, false);
      assertThat(skill(run(), Skill.READING).cefr()).isEqualTo("A1");
    }
  }

  @Nested
  class ByKnowledge {

    @Test
    void earnedAndMaxPerKnowledgeInEnumOrder() {
      q(Skill.READING, CefrLevel.A1, Knowledge.VOCAB, true);
      q(Skill.READING, CefrLevel.A1, Knowledge.VOCAB, false);
      q(Skill.GRAMMAR_VOCAB, CefrLevel.A1, Knowledge.GRAMMAR, true);
      pendingEssay(Skill.WRITING, CefrLevel.A1); // COMPREHENSION chưa chấm: chưa tính

      List<Diagnosis.KnowledgeScore> k = run().knowledge();
      assertThat(k)
          .extracting(Diagnosis.KnowledgeScore::knowledge)
          .containsExactly(Knowledge.GRAMMAR, Knowledge.VOCAB);
      assertThat(k.get(1).earned()).isEqualByComparingTo("1");
      assertThat(k.get(1).max()).isEqualByComparingTo("2");
    }

    @Test
    void questionWithoutKnowledgeIsIgnored() {
      q(Skill.READING, CefrLevel.A1, null, true);
      assertThat(run().knowledge()).isEmpty();
    }
  }

  @Nested
  class WeakTopics {

    @Test
    void weakWhenHalfOrMoreWrongWithAtLeastTwoQuestions() {
      // giới từ sai 3/4 = 0,75; quá khứ sai 1/2 = 0,50; du lịch sai 1/1 (chỉ 1 câu → không yếu)
      q(Skill.GRAMMAR_VOCAB, CefrLevel.A1, false, PREP);
      q(Skill.GRAMMAR_VOCAB, CefrLevel.A1, false, PREP);
      q(Skill.GRAMMAR_VOCAB, CefrLevel.A1, false, PREP);
      q(Skill.GRAMMAR_VOCAB, CefrLevel.A1, true, PREP);
      q(Skill.GRAMMAR_VOCAB, CefrLevel.A1, false, PAST);
      q(Skill.GRAMMAR_VOCAB, CefrLevel.A1, true, PAST);
      q(Skill.GRAMMAR_VOCAB, CefrLevel.A1, false, TRAVEL);

      Diagnosis.Result r = run();
      assertThat(r.weakTopics())
          .extracting(Diagnosis.TopicScore::topicId)
          .containsExactly(PREP, PAST);
      assertThat(r.weakTopics().get(0).wrong()).isEqualTo(3);
      assertThat(r.weakTopics().get(0).total()).isEqualTo(4);
      assertThat(r.topics()).hasSize(3);
      assertThat(r.topics())
          .filteredOn(t -> t.topicId().equals(TRAVEL))
          .singleElement()
          .satisfies(t -> assertThat(t.weak()).isFalse());
    }

    @Test
    void belowThresholdIsNotWeak() {
      q(Skill.GRAMMAR_VOCAB, CefrLevel.A1, false, PREP);
      q(Skill.GRAMMAR_VOCAB, CefrLevel.A1, true, PREP);
      q(Skill.GRAMMAR_VOCAB, CefrLevel.A1, true, PREP); // 1/3 = 0,33
      assertThat(run().weakTopics()).isEmpty();
    }

    /**
     * 003 review-U1 F3 (NFR-TEST-03): ca hòa tỷ lệ sai — 1/2, 2/4, 3/6 cùng 0,50 → nhiều câu sai
     * hơn đứng trước; cùng sai/tổng → theo {@code topicId}. Kết quả lúc chấm và {@code TOPIC_ORDER}
     * (bộ đọc lại kết quả đã lưu dùng) trùng nhau.
     */
    @Test
    void tiedWrongRatioOrdersByWrongThenTotalThenTopicId() {
      UUID low = UUID.fromString("00000000-0000-0000-0000-00000000000a");
      UUID high = UUID.fromString("00000000-0000-0000-0000-00000000000b");
      UUID[] order = {PREP, PAST, TRAVEL, low, high};
      // PREP 1/2, PAST 3/6, TRAVEL 2/4, low 2/4, high 2/4
      int[][] wrongTotal = {{1, 2}, {3, 6}, {2, 4}, {2, 4}, {2, 4}};
      for (int i = 0; i < order.length; i++) {
        for (int k = 0; k < wrongTotal[i][1]; k++) {
          q(Skill.GRAMMAR_VOCAB, CefrLevel.A1, k >= wrongTotal[i][0], order[i]);
        }
      }
      List<Diagnosis.TopicScore> weak = run().weakTopics();
      // ba chủ đề 2/4 hòa hoàn toàn → theo topicId tăng dần
      List<UUID> twoOfFour = new ArrayList<>(List.of(TRAVEL, low, high));
      twoOfFour.sort(null);
      assertThat(weak)
          .extracting(Diagnosis.TopicScore::topicId)
          .containsExactly(PAST, twoOfFour.get(0), twoOfFour.get(1), twoOfFour.get(2), PREP);

      // comparator dùng chung cho dữ liệu đọc lại (thứ tự đầu vào bất kỳ) cho cùng thứ tự
      List<Diagnosis.TopicScore> stored = new ArrayList<>(weak.reversed());
      stored.sort(Diagnosis.TOPIC_ORDER);
      assertThat(stored).isEqualTo(weak);
    }

    @Test
    void topicOrderComparesRatiosByCrossMultiplication() {
      Diagnosis.TopicScore half = new Diagnosis.TopicScore(PREP, 1, 2, true);
      Diagnosis.TopicScore twoOfFour = new Diagnosis.TopicScore(PAST, 2, 4, true);
      Diagnosis.TopicScore twoThirds = new Diagnosis.TopicScore(TRAVEL, 2, 3, true);
      Diagnosis.TopicScore sameAsHalf = new Diagnosis.TopicScore(PAST, 1, 2, true);
      List<Diagnosis.TopicScore> sorted =
          new ArrayList<>(List.of(half, twoOfFour, twoThirds))
              .stream().sorted(Diagnosis.TOPIC_ORDER).toList();
      assertThat(sorted).containsExactly(twoThirds, twoOfFour, half);
      // cùng sai/tổng → topicId quyết định, không bao giờ "bằng nhau" với chủ đề khác
      assertThat(Integer.signum(Diagnosis.TOPIC_ORDER.compare(half, sameAsHalf)))
          .isEqualTo(Integer.signum(PREP.compareTo(PAST)));
    }

    @Test
    void questionWithManyTopicsCountsForEach() {
      q(Skill.GRAMMAR_VOCAB, CefrLevel.A1, false, PREP, PAST);
      q(Skill.GRAMMAR_VOCAB, CefrLevel.A1, false, PREP, PAST);
      assertThat(run().weakTopics())
          .extracting(Diagnosis.TopicScore::topicId)
          .containsExactlyInAnyOrder(PREP, PAST);
    }

    @Test
    void partialEssayCountsAsWrongAndPendingIsIgnored() {
      items.add(
          new Diagnosis.Item(
              UUID.randomUUID(),
              Skill.WRITING,
              CefrLevel.A1,
              Knowledge.COMPREHENSION,
              Set.of(PREP),
              dec("5"),
              dec("4")));
      items.add(
          new Diagnosis.Item(
              UUID.randomUUID(),
              Skill.WRITING,
              CefrLevel.A1,
              Knowledge.COMPREHENSION,
              Set.of(PREP),
              dec("5"),
              null));
      q(Skill.GRAMMAR_VOCAB, CefrLevel.A1, true, PREP);
      Diagnosis.TopicScore prep = run().topics().getFirst();
      assertThat(prep.wrong()).isEqualTo(1);
      assertThat(prep.total()).isEqualTo(2);
      assertThat(prep.weak()).isTrue();
    }
  }

  @Nested
  class VocabularyLevel {

    private static Diagnosis.VocabCount c(VocabLevel level, int seen, int unknown) {
      return new Diagnosis.VocabCount(level, seen, unknown);
    }

    @Test
    void highestLevelWithNinetyPercentKnownAtItAndBelow() {
      String level =
          Diagnosis.vocabLevel(
              List.of(
                  c(VocabLevel.A1, 50, 0),
                  c(VocabLevel.A2, 20, 2), // 0,90 → đạt
                  c(VocabLevel.B1, 10, 2), // 0,80 → dừng
                  c(VocabLevel.B2, 5, 0)),
              P);
      assertThat(level).isEqualTo("A2");
    }

    @Test
    void levelWithoutWordsIsSkipped() {
      assertThat(Diagnosis.vocabLevel(List.of(c(VocabLevel.A1, 10, 0), c(VocabLevel.B1, 10, 1)), P))
          .isEqualTo("B1");
    }

    @Test
    void knowingEverythingReachesAboveB2() {
      assertThat(
              Diagnosis.vocabLevel(
                  List.of(c(VocabLevel.A1, 10, 0), c(VocabLevel.ABOVE_B2, 3, 0)), P))
          .isEqualTo("ABOVE_B2");
    }

    @Test
    void failingA1IsBelowA1() {
      assertThat(Diagnosis.vocabLevel(List.of(c(VocabLevel.A1, 10, 2)), P))
          .isEqualTo(Diagnosis.BELOW_A1);
    }

    @Test
    void noWordsShownGivesNoLevel() {
      assertThat(Diagnosis.vocabLevel(List.of(), P)).isNull();
    }
  }
}
