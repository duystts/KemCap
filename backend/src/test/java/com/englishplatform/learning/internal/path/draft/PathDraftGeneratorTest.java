package com.englishplatform.learning.internal.path.draft;

import static org.assertj.core.api.Assertions.assertThat;

import com.englishplatform.learning.internal.path.DiagnosisSnapshot;
import com.englishplatform.learning.internal.path.Milestone;
import com.englishplatform.learning.internal.path.PathSpec;
import com.englishplatform.learning.internal.test.authoring.Knowledge;
import com.englishplatform.learning.internal.test.authoring.Skill;
import com.englishplatform.learning.internal.test.vocab.VocabLevel;
import com.fasterxml.jackson.databind.json.JsonMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/**
 * T017 (003 SC-P02, NFR-TEST-01/02): bảng ca của bộ sinh bản nháp — mỗi ca so khớp toàn bộ {@link
 * PathSpec} với bản nháp mong đợi viết tay theo luật FR-P03–FR-P07 (data-model.md). Viết trước phần
 * cài đặt (constitution IV).
 */
class PathDraftGeneratorTest {

  private static final PathDraftProperties P = PathDraftProperties.DEFAULTS;
  private static final String FIX = "ôn và luyện đến khi làm đúng ổn định";

  // ---- dựng dữ liệu

  private static BigDecimal dec(String v) {
    return new BigDecimal(v);
  }

  private static DiagnosisSnapshot.SkillScore skill(Skill s, String cefr) {
    return new DiagnosisSnapshot.SkillScore(s, cefr, dec("5"), dec("10"));
  }

  private static DiagnosisSnapshot.KnowledgeScore know(Knowledge k, String earned, String max) {
    return new DiagnosisSnapshot.KnowledgeScore(k, dec(earned), dec(max));
  }

  private static DiagnosisSnapshot.WeakTopic weak(String name, int wrong, int total) {
    return new DiagnosisSnapshot.WeakTopic(
        UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)),
        name,
        wrong,
        total);
  }

  private static DiagnosisSnapshot.UnknownWord word(String w, VocabLevel level) {
    return new DiagnosisSnapshot.UnknownWord(w, level);
  }

  private static DiagnosisSnapshot snapshot(
      String overall,
      List<DiagnosisSnapshot.SkillScore> skills,
      List<Skill> notAssessed,
      List<DiagnosisSnapshot.KnowledgeScore> knowledge,
      List<DiagnosisSnapshot.WeakTopic> weakTopics,
      String vocabLevel,
      List<DiagnosisSnapshot.UnknownWord> words) {
    return new DiagnosisSnapshot(
        UUID.fromString("00000000-0000-0000-0000-000000000001"),
        Instant.parse("2026-11-30T03:00:00Z"),
        overall,
        skills,
        notAssessed,
        knowledge,
        weakTopics,
        vocabLevel,
        words);
  }

  /**
   * Mọi kỹ năng đạt {@code cefr}, kiến thức đều ≥ 50%: chặng 3 rỗng nếu {@code cefr} ≥ mục tiêu.
   */
  private static List<DiagnosisSnapshot.SkillScore> allSkills(String cefr) {
    return List.of(
        skill(Skill.LISTENING, cefr),
        skill(Skill.SPEAKING, cefr),
        skill(Skill.READING, cefr),
        skill(Skill.WRITING, cefr),
        skill(Skill.GRAMMAR_VOCAB, cefr));
  }

  private static final List<DiagnosisSnapshot.KnowledgeScore> GOOD_KNOWLEDGE =
      List.of(
          know(Knowledge.GRAMMAR, "8", "10"),
          know(Knowledge.VOCAB, "8", "10"),
          know(Knowledge.COMPREHENSION, "8", "10"));

  // ---- bản nháp mong đợi

  private static PathSpec path(String title, PathSpec.MilestoneSpec... milestones) {
    return new PathSpec(title, List.of(milestones));
  }

  private static PathSpec.MilestoneSpec ms(String title, PathSpec.TopicSpec... topics) {
    return new PathSpec.MilestoneSpec(null, title, null, Milestone.Status.PLANNED, List.of(topics));
  }

  private static PathSpec.TopicSpec t(String title, String objective) {
    return new PathSpec.TopicSpec(null, title, objective);
  }

  private static PathSpec.TopicSpec t(String title) {
    return t(title, null);
  }

  private static PathSpec.TopicSpec weakItem(String name, int wrong, int total) {
    return t(name, "Sai " + wrong + "/" + total + " câu ở test đầu vào; " + FIX);
  }

  private static PathSpec gen(DiagnosisSnapshot s) {
    return PathDraftGenerator.generate(s, P);
  }

  // ---- (1) mẫu chuẩn: A2, 2 chủ đề yếu, vocab A2, từ ở A1/A2/B1 (+ B2 nằm ngoài A1..M)

  @Test
  void standardSampleBuildsThreeMilestones() {
    DiagnosisSnapshot s =
        snapshot(
            "A2",
            List.of(
                skill(Skill.LISTENING, "A1"),
                skill(Skill.READING, "A2"),
                skill(Skill.WRITING, "B1"),
                skill(Skill.GRAMMAR_VOCAB, "A2")),
            List.of(Skill.SPEAKING),
            List.of(
                know(Knowledge.GRAMMAR, "3", "8"),
                know(Knowledge.VOCAB, "6", "10"),
                know(Knowledge.COMPREHENSION, "5", "10")),
            List.of(weak("Hiện tại hoàn thành", 3, 4), weak("Giới từ", 2, 3)),
            "A2",
            List.of(
                word("family", VocabLevel.A1),
                word("apple", VocabLevel.A1),
                word("journey", VocabLevel.A2),
                word("achieve", VocabLevel.B1),
                word("reluctant", VocabLevel.B2)));

    assertThat(gen(s))
        .isEqualTo(
            path(
                "Lộ trình A2 → B1",
                ms(
                    "Khắc phục chủ đề yếu",
                    weakItem("Hiện tại hoàn thành", 3, 4),
                    weakItem("Giới từ", 2, 3)),
                ms(
                    "Từ vựng mức B1",
                    t("Từ vựng A1", "Từ cần học: apple, family"),
                    t("Từ vựng A2", "Từ cần học: journey"),
                    t("Từ vựng B1", "Từ cần học: achieve")),
                ms(
                    "Nâng kỹ năng lên B1",
                    t("Nghe: A1 → B1"),
                    t("Đọc: A2 → B1"),
                    t("Ngữ pháp và từ vựng: A2 → B1"),
                    t("Đánh giá kỹ năng Nói trong buổi học đầu"),
                    t("Củng cố Ngữ pháp"))));
  }

  // ---- (2) không có chủ đề yếu → bỏ chặng 1

  @Test
  void noWeakTopicDropsFirstMilestone() {
    DiagnosisSnapshot s =
        snapshot(
            "B1",
            List.of(skill(Skill.READING, "A2"), skill(Skill.GRAMMAR_VOCAB, "B2")),
            List.of(),
            GOOD_KNOWLEDGE,
            List.of(),
            "B1",
            List.of(word("negotiate", VocabLevel.B2)));

    assertThat(gen(s))
        .isEqualTo(
            path(
                "Lộ trình B1 → B2",
                ms("Từ vựng mức B2", t("Từ vựng B2", "Từ cần học: negotiate")),
                ms("Nâng kỹ năng lên B2", t("Đọc: A2 → B2"))));
  }

  // ---- (3) không có mức từ vựng → bỏ chặng 2 (từ đánh dấu bị bỏ qua)

  @Test
  void noVocabLevelDropsVocabularyMilestone() {
    DiagnosisSnapshot s =
        snapshot(
            "A1",
            List.of(skill(Skill.LISTENING, "A1")),
            List.of(),
            GOOD_KNOWLEDGE,
            List.of(weak("Mạo từ", 2, 2)),
            null,
            List.of(word("cat", VocabLevel.A1)));

    assertThat(gen(s))
        .isEqualTo(
            path(
                "Lộ trình A1 → A2",
                ms("Khắc phục chủ đề yếu", weakItem("Mạo từ", 2, 2)),
                ms("Nâng kỹ năng lên A2", t("Nghe: A1 → A2"))));
  }

  // ---- (4) Dưới A1 → mục tiêu A1; vocab Dưới A1 → M = A1

  @Test
  void belowA1TargetsA1() {
    DiagnosisSnapshot s =
        snapshot(
            "BELOW_A1",
            List.of(skill(Skill.READING, "BELOW_A1"), skill(Skill.GRAMMAR_VOCAB, "A1")),
            List.of(),
            GOOD_KNOWLEDGE,
            List.of(),
            "BELOW_A1",
            List.of(word("dog", VocabLevel.A2), word("cat", VocabLevel.A1)));

    assertThat(gen(s))
        .isEqualTo(
            path(
                "Lộ trình Dưới A1 → A1",
                ms("Từ vựng mức A1", t("Từ vựng A1", "Từ cần học: cat")),
                ms("Nâng kỹ năng lên A1", t("Đọc: Dưới A1 → A1"))));
  }

  // ---- (5) C2 → giữ C2, chặng 3 "Duy trì và củng cố mức C2"

  @Test
  void c2StaysC2AndMaintains() {
    DiagnosisSnapshot s =
        snapshot(
            "C2",
            List.of(
                skill(Skill.LISTENING, "C1"),
                skill(Skill.READING, "C2"),
                skill(Skill.GRAMMAR_VOCAB, "C2")),
            List.of(),
            GOOD_KNOWLEDGE,
            List.of(),
            "ABOVE_B2",
            List.of(word("ubiquitous", VocabLevel.ABOVE_B2)));

    assertThat(gen(s))
        .isEqualTo(
            path(
                "Lộ trình C2 → C2",
                ms("Từ vựng mức trên B2", t("Từ vựng trên B2", "Từ cần học: ubiquitous")),
                ms("Duy trì và củng cố mức C2", t("Nghe: C1 → C2"))));
  }

  // ---- (6) mọi chặng rỗng → chặng dự phòng

  @Test
  void allMilestonesEmptyFallsBack() {
    DiagnosisSnapshot s =
        snapshot("B1", allSkills("B2"), List.of(), GOOD_KNOWLEDGE, List.of(), null, List.of());

    assertThat(gen(s))
        .isEqualTo(
            path("Lộ trình B1 → B2", ms("Lên mức B2", t("Mục tiêu học tập (giáo viên điền)"))));

    // snapshot gần như trống cũng ra chặng dự phòng
    DiagnosisSnapshot empty = snapshot("A1", null, null, null, null, null, null);
    assertThat(gen(empty))
        .isEqualTo(
            path("Lộ trình A1 → A2", ms("Lên mức A2", t("Mục tiêu học tập (giáo viên điền)"))));
  }

  // ---- (7) kỹ năng chưa đánh giá, theo thứ tự enum, sau các kỹ năng dưới mục tiêu

  @Test
  void notAssessedSkillsGetAssessmentItems() {
    DiagnosisSnapshot s =
        snapshot(
            "A1",
            List.of(skill(Skill.LISTENING, "A2"), skill(Skill.READING, "A1")),
            List.of(Skill.SPEAKING, Skill.WRITING, Skill.GRAMMAR_VOCAB),
            GOOD_KNOWLEDGE,
            List.of(),
            null,
            List.of());

    assertThat(gen(s))
        .isEqualTo(
            path(
                "Lộ trình A1 → A2",
                ms(
                    "Nâng kỹ năng lên A2",
                    t("Đọc: A1 → A2"),
                    t("Đánh giá kỹ năng Nói trong buổi học đầu"),
                    t("Đánh giá kỹ năng Viết trong buổi học đầu"),
                    t("Đánh giá kỹ năng Ngữ pháp và từ vựng trong buổi học đầu"))));
  }

  // ---- (8) loại kiến thức dưới ngưỡng → "Củng cố" cuối chặng 3; đúng ngưỡng thì không (F6)

  @Test
  void knowledgeBelowRatioIsReinforcedAtEnd() {
    DiagnosisSnapshot s =
        snapshot(
            "A2",
            List.of(skill(Skill.READING, "A1")),
            List.of(),
            List.of(
                know(Knowledge.GRAMMAR, "4.99", "10"), // 0,499 < 0,50
                know(Knowledge.VOCAB, "1.0", "2.000"), // đúng 0,50, khác scale → không
                know(Knowledge.COMPREHENSION, "0", "0")), // không có câu → không
            List.of(),
            null,
            List.of());

    assertThat(gen(s))
        .isEqualTo(
            path(
                "Lộ trình A2 → B1",
                ms("Nâng kỹ năng lên B1", t("Đọc: A1 → B1"), t("Củng cố Ngữ pháp"))));

    // ngưỡng đổi qua cấu hình (FR-P08): 0,60 → Từ vựng 0,50 cũng phải củng cố
    PathSpec higher = PathDraftGenerator.generate(s, new PathDraftProperties(10, 30, dec("0.60")));
    assertThat(higher.milestones().getFirst().topics())
        .extracting(PathSpec.TopicSpec::title)
        .containsExactly("Đọc: A1 → B1", "Củng cố Ngữ pháp", "Củng cố Từ vựng");

    // chỉ có loại kiến thức yếu → chặng 3 vẫn có (không rơi vào dự phòng)
    DiagnosisSnapshot onlyKnowledge =
        snapshot(
            "B1",
            allSkills("B2"),
            List.of(),
            List.of(know(Knowledge.COMPREHENSION, "1", "4")),
            List.of(),
            null,
            List.of());
    assertThat(gen(onlyKnowledge))
        .isEqualTo(path("Lộ trình B1 → B2", ms("Nâng kỹ năng lên B2", t("Củng cố Hiểu nghĩa"))));
  }

  // ---- (9) giới hạn số chủ đề và số từ

  @Test
  void limitsTopicsAndWordsPerItem() {
    List<DiagnosisSnapshot.WeakTopic> topics =
        IntStream.rangeClosed(1, 12).mapToObj(i -> weak("Chủ đề " + i, 3, 4)).toList();
    // 35 từ A2 đưa vào lộn thứ tự: w00 … w34
    List<DiagnosisSnapshot.UnknownWord> words = new ArrayList<>();
    IntStream.range(0, 35)
        .map(i -> 34 - i)
        .forEach(i -> words.add(word(String.format("w%02d", i), VocabLevel.A2)));
    DiagnosisSnapshot s =
        snapshot("A2", allSkills("B1"), List.of(), GOOD_KNOWLEDGE, topics, "A1", words);

    PathSpec spec = gen(s);
    PathSpec.TopicSpec[] firstTen =
        IntStream.rangeClosed(1, 10)
            .mapToObj(i -> weakItem("Chủ đề " + i, 3, 4))
            .toArray(PathSpec.TopicSpec[]::new);
    String thirty =
        "Từ cần học: "
            + String.join(
                ", ", IntStream.range(0, 30).mapToObj(i -> String.format("w%02d", i)).toList());
    assertThat(spec)
        .isEqualTo(
            path(
                "Lộ trình A2 → B1",
                ms("Khắc phục chủ đề yếu", firstTen),
                ms("Từ vựng mức A2", t("Từ vựng A2", thirty))));

    // giới hạn đổi qua cấu hình (S-US1.5 #2): 5 chủ đề, 3 từ
    PathSpec small = PathDraftGenerator.generate(s, new PathDraftProperties(5, 3, dec("0.50")));
    assertThat(small.milestones().get(0).topics()).hasSize(5);
    assertThat(small.milestones().get(0).topics().getLast().title()).isEqualTo("Chủ đề 5");
    assertThat(small.milestones().get(1).topics())
        .containsExactly(t("Từ vựng A2", "Từ cần học: w00, w01, w02"));
  }

  // ---- (9b) mục tiêu từ vựng không vượt 2000 ký tự (PUT không từ chối nội dung tự sinh)

  @Test
  void longWordListIsCutAtWholeWordsWithinObjectiveLimit() {
    // 200 từ dài 60 ký tự → danh sách đầy đủ ~12 400 ký tự
    List<String> all =
        IntStream.range(0, 200).mapToObj(i -> String.format("w%03d", i) + "x".repeat(56)).toList();
    List<DiagnosisSnapshot.UnknownWord> words =
        all.stream().map(w -> word(w, VocabLevel.A1)).toList();
    DiagnosisSnapshot s =
        snapshot("A2", allSkills("B1"), List.of(), GOOD_KNOWLEDGE, List.of(), "A1", words);

    PathSpec spec = PathDraftGenerator.generate(s, new PathDraftProperties(10, 200, dec("0.50")));
    String objective = spec.milestones().getFirst().topics().getFirst().objective();
    assertThat(objective.length()).isLessThanOrEqualTo(2000);
    // trọn từ, đúng thứ tự, lấy được nhiều nhất có thể
    List<String> listed = List.of(objective.substring("Từ cần học: ".length()).split(", "));
    assertThat(listed).isEqualTo(all.subList(0, listed.size()));
    assertThat(objective.length() + 2 + 60).isGreaterThan(2000);
  }

  // ---- (10) vocab B2 / trên B2 → M = "trên B2"; không mức nào có từ → "Mở rộng từ vựng"

  @Test
  void vocabularyAboveB2AndNoMarkedWords() {
    List<DiagnosisSnapshot.UnknownWord> words =
        List.of(word("cat", VocabLevel.A1), word("serendipity", VocabLevel.ABOVE_B2));
    for (String vocab : List.of("B2", "ABOVE_B2")) {
      DiagnosisSnapshot s =
          snapshot("B2", allSkills("C1"), List.of(), GOOD_KNOWLEDGE, List.of(), vocab, words);
      assertThat(gen(s))
          .as("vocab %s", vocab)
          .isEqualTo(
              path(
                  "Lộ trình B2 → C1",
                  ms(
                      "Từ vựng mức trên B2",
                      t("Từ vựng A1", "Từ cần học: cat"),
                      t("Từ vựng trên B2", "Từ cần học: serendipity"))));
    }

    // vocab A2 → M = B1; từ chỉ ở B2 (ngoài A1..B1) → một mục "Mở rộng"
    DiagnosisSnapshot none =
        snapshot(
            "A2",
            allSkills("B1"),
            List.of(),
            GOOD_KNOWLEDGE,
            List.of(),
            "A2",
            List.of(word("reluctant", VocabLevel.B2)));
    assertThat(gen(none))
        .isEqualTo(path("Lộ trình A2 → B1", ms("Từ vựng mức B1", t("Mở rộng từ vựng mức B1"))));
    DiagnosisSnapshot aboveNone =
        snapshot("C1", allSkills("C2"), List.of(), GOOD_KNOWLEDGE, List.of(), "B2", List.of());
    assertThat(gen(aboveNone))
        .isEqualTo(
            path("Lộ trình C1 → C2", ms("Từ vựng mức trên B2", t("Mở rộng từ vựng mức trên B2"))));
  }

  // ---- (11) tất định: cùng snapshot → cùng PathSpec, kể cả sau vòng JSON; cùng mức → thứ tự enum

  @Test
  void deterministicAndSameLevelSkillsFollowEnumOrder() throws Exception {
    DiagnosisSnapshot s =
        snapshot(
            "B1",
            // đưa vào ngược thứ tự enum
            List.of(
                skill(Skill.GRAMMAR_VOCAB, "A2"),
                skill(Skill.WRITING, "A1"),
                skill(Skill.READING, "A2"),
                skill(Skill.SPEAKING, "A1"),
                skill(Skill.LISTENING, "A2")),
            List.of(),
            List.of(know(Knowledge.VOCAB, "2.50", "10.00")),
            List.of(weak("Câu điều kiện", 4, 5)),
            "A2",
            List.of(word("borrow", VocabLevel.A2), word("Achieve", VocabLevel.B1)));

    PathSpec first = gen(s);
    assertThat(gen(s)).isEqualTo(first);
    assertThat(first.milestones().getLast())
        .isEqualTo(
            ms(
                "Nâng kỹ năng lên B2",
                t("Nói: A1 → B2"),
                t("Viết: A1 → B2"),
                t("Nghe: A2 → B2"),
                t("Đọc: A2 → B2"),
                t("Ngữ pháp và từ vựng: A2 → B2"),
                t("Củng cố Từ vựng")));

    // vòng JSON ghi/đọc của cột diagnosis_snapshot (NFR-TEST-02)
    JsonMapper json = JsonMapper.builder().findAndAddModules().build();
    DiagnosisSnapshot roundTrip =
        json.readValue(json.writeValueAsString(s), DiagnosisSnapshot.class);
    assertThat(gen(roundTrip)).isEqualTo(first);

    // thứ tự đầu vào của từ không ảnh hưởng kết quả
    List<DiagnosisSnapshot.UnknownWord> reversed =
        s.unknownWords().stream()
            .sorted(Comparator.comparing(DiagnosisSnapshot.UnknownWord::word).reversed())
            .toList();
    DiagnosisSnapshot shuffled =
        new DiagnosisSnapshot(
            s.attemptId(),
            s.submittedAt(),
            s.overallCefr(),
            s.skills().reversed(),
            s.notAssessed(),
            s.knowledge(),
            s.weakTopics(),
            s.vocabLevel(),
            reversed);
    assertThat(gen(shuffled)).isEqualTo(first);
  }
}
