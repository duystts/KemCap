package com.englishplatform.learning.internal.path.draft;

import com.englishplatform.learning.internal.path.DiagnosisSnapshot;
import com.englishplatform.learning.internal.path.Milestone;
import com.englishplatform.learning.internal.path.PathSpec;
import com.englishplatform.learning.internal.test.authoring.Knowledge;
import com.englishplatform.learning.internal.test.authoring.Skill;
import com.englishplatform.learning.internal.test.vocab.VocabLevel;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Bộ sinh bản nháp lộ trình theo luật (003 FR-P03–FR-P07, bảng luật ở data-model.md): hàm thuần,
 * không I/O, không đồng hồ, không ngẫu nhiên — cùng bản chụp chẩn đoán luôn cho cùng {@link
 * PathSpec} (FR-P08, NFR-TEST-02).
 *
 * <ol>
 *   <li>Mức hiện tại = mức tổng; mục tiêu = mức kế tiếp (Dưới A1 → A1; C2 → C2). Tên "Lộ trình X →
 *       Y".
 *   <li>Chặng "Khắc phục chủ đề yếu": chủ đề yếu theo thứ tự trong kết quả, tối đa {@code
 *       maxWeakTopics}.
 *   <li>Chặng "Từ vựng mức M" (M = mức kế tiếp của mức từ vựng trên thang A1 &lt; A2 &lt; B1 &lt;
 *       B2 &lt; trên B2): mỗi mức A1..M có từ đánh dấu → một mục liệt kê từ theo chữ cái (tối đa
 *       {@code maxWordsPerItem}); không mức nào có từ → "Mở rộng từ vựng mức M"; không có mức từ
 *       vựng → bỏ chặng.
 *   <li>Chặng "Nâng kỹ năng lên Y" (C2: "Duy trì và củng cố mức C2"): kỹ năng dưới Y theo mức tăng
 *       dần rồi thứ tự enum {@link Skill}; kỹ năng chưa đánh giá; cuối cùng loại kiến thức có tỷ lệ
 *       đúng dưới {@code knowledgeReinforceRatio}.
 *   <li>Bỏ chặng rỗng; mọi chặng rỗng → chặng "Lên mức Y" với một mục để giáo viên điền.
 * </ol>
 *
 * Mọi chặng/mục ở trạng thái {@code PLANNED}, không có mốc thời gian.
 */
public final class PathDraftGenerator {

  static final String BELOW_A1 = "BELOW_A1";

  /** Thang mức CEFR của mức tổng và kỹ năng, thấp → cao. */
  private static final List<String> CEFR = List.of(BELOW_A1, "A1", "A2", "B1", "B2", "C1", "C2");

  private static final Map<Skill, String> SKILL_LABEL = new EnumMap<>(Skill.class);
  private static final Map<Knowledge, String> KNOWLEDGE_LABEL = new EnumMap<>(Knowledge.class);

  static {
    // khớp nhãn FE (frontend/src/features/tests/shared/labels.ts)
    SKILL_LABEL.put(Skill.LISTENING, "Nghe");
    SKILL_LABEL.put(Skill.SPEAKING, "Nói");
    SKILL_LABEL.put(Skill.READING, "Đọc");
    SKILL_LABEL.put(Skill.WRITING, "Viết");
    SKILL_LABEL.put(Skill.GRAMMAR_VOCAB, "Ngữ pháp và từ vựng");
    KNOWLEDGE_LABEL.put(Knowledge.GRAMMAR, "Ngữ pháp");
    KNOWLEDGE_LABEL.put(Knowledge.VOCAB, "Từ vựng");
    KNOWLEDGE_LABEL.put(Knowledge.COMPREHENSION, "Hiểu nghĩa");
  }

  static final String WEAK_TOPICS = "Khắc phục chủ đề yếu";
  static final String TEACHER_FILLS = "Mục tiêu học tập (giáo viên điền)";

  private PathDraftGenerator() {}

  public static PathSpec generate(DiagnosisSnapshot snapshot, PathDraftProperties props) {
    String current = rankOf(snapshot.overallCefr()) < 0 ? BELOW_A1 : snapshot.overallCefr();
    String target = CEFR.get(Math.min(rankOf(current) + 1, CEFR.size() - 1));

    List<PathSpec.MilestoneSpec> milestones = new ArrayList<>();
    addIfNotEmpty(milestones, WEAK_TOPICS, weakTopics(snapshot, props));
    if (snapshot.vocabLevel() != null) {
      VocabLevel m = nextVocabLevel(snapshot.vocabLevel());
      addIfNotEmpty(milestones, "Từ vựng mức " + label(m), vocabulary(snapshot, m, props));
    }
    addIfNotEmpty(
        milestones,
        "C2".equals(current) ? "Duy trì và củng cố mức C2" : "Nâng kỹ năng lên " + target,
        skills(snapshot, target, props));
    if (milestones.isEmpty()) {
      milestones.add(milestone("Lên mức " + target, List.of(topic(TEACHER_FILLS, null))));
    }
    return new PathSpec("Lộ trình " + cefrLabel(current) + " → " + target, milestones);
  }

  private static List<PathSpec.TopicSpec> weakTopics(
      DiagnosisSnapshot snapshot, PathDraftProperties props) {
    return snapshot.weakTopics().stream()
        .limit(props.maxWeakTopics())
        .map(
            t ->
                topic(
                    t.name(),
                    "Sai "
                        + t.wrong()
                        + "/"
                        + t.total()
                        + " câu ở test đầu vào; ôn và luyện đến khi làm đúng ổn định"))
        .toList();
  }

  private static List<PathSpec.TopicSpec> vocabulary(
      DiagnosisSnapshot snapshot, VocabLevel m, PathDraftProperties props) {
    List<PathSpec.TopicSpec> items = new ArrayList<>();
    for (VocabLevel level : VocabLevel.values()) {
      if (level.compareTo(m) > 0) {
        break;
      }
      List<String> words =
          snapshot.unknownWords().stream()
              .filter(w -> w.level() == level && w.word() != null)
              .map(DiagnosisSnapshot.UnknownWord::word)
              .distinct()
              .sorted(ALPHABETICAL)
              .limit(props.maxWordsPerItem())
              .toList();
      if (!words.isEmpty()) {
        items.add(topic("Từ vựng " + label(level), wordsObjective(words)));
      }
    }
    if (items.isEmpty()) {
      items.add(topic("Mở rộng từ vựng mức " + label(m), null));
    }
    return items;
  }

  /** Độ dài tối đa của mục tiêu một mục (khớp {@code PathSpec.TopicSpec#objective}). */
  static final int MAX_OBJECTIVE = 2000;

  /**
   * Mục tiêu dạng {@code Từ cần học: <từ 1>; <từ 2>…} (các từ cách nhau bởi dấu phẩy) — chỉ lấy
   * trọn từ theo thứ tự cho tới khi vừa {@link #MAX_OBJECTIVE} ký tự, để bản nháp sinh ra luôn lưu
   * lại được qua PUT (từ dài tới 64 ký tự × {@code maxWordsPerItem} tới 200 có thể vượt giới hạn).
   */
  static String wordsObjective(List<String> words) {
    StringBuilder sb = new StringBuilder("Từ cần học: ");
    boolean first = true;
    for (String w : words) {
      int extra = (first ? 0 : 2) + w.length();
      if (sb.length() + extra > MAX_OBJECTIVE) {
        break;
      }
      if (!first) {
        sb.append(", ");
      }
      sb.append(w);
      first = false;
    }
    return sb.toString();
  }

  /** Chữ cái không phân biệt hoa thường; hòa thì so nguyên dạng để thứ tự luôn xác định. */
  private static final Comparator<String> ALPHABETICAL =
      String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder());

  private static List<PathSpec.TopicSpec> skills(
      DiagnosisSnapshot snapshot, String target, PathDraftProperties props) {
    int targetRank = rankOf(target);
    List<PathSpec.TopicSpec> items = new ArrayList<>();
    snapshot.skills().stream()
        // cefr null = còn câu chờ chấm (không xảy ra với lượt đã hoàn tất)
        .filter(s -> s.skill() != null && rankOf(s.cefr()) >= 0)
        .filter(s -> rankOf(s.cefr()) < targetRank)
        .sorted(
            Comparator.comparingInt((DiagnosisSnapshot.SkillScore s) -> rankOf(s.cefr()))
                .thenComparing(DiagnosisSnapshot.SkillScore::skill))
        .forEach(
            s ->
                items.add(
                    topic(
                        SKILL_LABEL.get(s.skill()) + ": " + cefrLabel(s.cefr()) + " → " + target,
                        null)));
    snapshot.notAssessed().stream()
        .distinct()
        .sorted()
        .forEach(
            s ->
                items.add(
                    topic("Đánh giá kỹ năng " + SKILL_LABEL.get(s) + " trong buổi học đầu", null)));
    snapshot.knowledge().stream()
        .filter(k -> k.knowledge() != null && below(k, props.knowledgeReinforceRatio()))
        .sorted(Comparator.comparing(DiagnosisSnapshot.KnowledgeScore::knowledge))
        .forEach(k -> items.add(topic("Củng cố " + KNOWLEDGE_LABEL.get(k.knowledge()), null)));
    return items;
  }

  /**
   * {@code earned / max < ratio} so bằng nhân chéo và {@code compareTo} (review-U1 F6): không chia,
   * không phụ thuộc scale của {@link BigDecimal}. Không có câu ({@code max = 0}) thì không củng cố.
   */
  static boolean below(DiagnosisSnapshot.KnowledgeScore k, BigDecimal ratio) {
    if (k.earned() == null || k.max() == null || k.max().signum() <= 0) {
      return false;
    }
    return k.earned().compareTo(ratio.multiply(k.max())) < 0;
  }

  /** Mức từ vựng kế tiếp trên thang A1 &lt; A2 &lt; B1 &lt; B2 &lt; trên B2 (Dưới A1 → A1). */
  static VocabLevel nextVocabLevel(String vocabLevel) {
    if (BELOW_A1.equals(vocabLevel)) {
      return VocabLevel.A1;
    }
    VocabLevel level = VocabLevel.valueOf(vocabLevel);
    VocabLevel[] all = VocabLevel.values();
    return all[Math.min(level.ordinal() + 1, all.length - 1)];
  }

  private static int rankOf(String cefr) {
    return cefr == null ? -1 : CEFR.indexOf(cefr);
  }

  private static String cefrLabel(String cefr) {
    return BELOW_A1.equals(cefr) ? "Dưới A1" : cefr;
  }

  private static String label(VocabLevel level) {
    return level == VocabLevel.ABOVE_B2 ? "trên B2" : level.name();
  }

  private static void addIfNotEmpty(
      List<PathSpec.MilestoneSpec> milestones, String title, List<PathSpec.TopicSpec> topics) {
    if (!topics.isEmpty()) {
      milestones.add(milestone(title, topics));
    }
  }

  private static PathSpec.MilestoneSpec milestone(String title, List<PathSpec.TopicSpec> topics) {
    return new PathSpec.MilestoneSpec(
        null, title, null, Milestone.Status.PLANNED, List.copyOf(topics));
  }

  private static PathSpec.TopicSpec topic(String title, String objective) {
    return new PathSpec.TopicSpec(null, title, objective);
  }
}
