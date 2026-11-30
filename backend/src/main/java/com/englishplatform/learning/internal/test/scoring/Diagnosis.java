package com.englishplatform.learning.internal.test.scoring;

import com.englishplatform.learning.internal.test.authoring.Knowledge;
import com.englishplatform.learning.internal.test.authoring.Skill;
import com.englishplatform.learning.internal.test.vocab.VocabLevel;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Chẩn đoán theo nhãn câu hỏi, hàm thuần không I/O (FR-S17 bản 2026-11-25, FR-S31, R-20, R-21,
 * NFR-REL-11). Mọi phép tính bằng {@link BigDecimal}.
 *
 * <ul>
 *   <li><b>Mức</b> (kỹ năng và mức tổng): duyệt A1 → C2, đạt một mức khi điểm đạt / điểm tối đa các
 *       câu đã chấm ở mức đó ≥ {@code levelPassRatio} và đã đạt mọi mức thấp hơn có câu; mức không
 *       có câu bỏ qua; không đạt mức đầu tiên có câu → {@link #BELOW_A1}. Bài có câu chưa gán mức
 *       (chỉ có thể là bài Dạy học) dùng bảng ngưỡng % dự phòng ({@link CefrBands}).
 *   <li><b>Loại kiến thức</b>: điểm đạt/tối đa trên câu đã chấm có nhãn.
 *   <li><b>Chủ đề</b>: câu đã chấm, "sai" khi không đạt trọn điểm; yếu khi ≥ {@code minQuestions}
 *       câu và tỷ lệ sai ≥ {@code weakTopicRatio}; câu nhiều chủ đề tính cho mọi chủ đề.
 *   <li><b>Mức từ vựng</b>: như mức nhưng trên tỷ lệ từ không đánh dấu, A1 → trên B2.
 * </ul>
 *
 * Kết quả không chứa đúng/sai từng câu (FR-S31: không lộ đáp án).
 */
public final class Diagnosis {

  public static final String BELOW_A1 = "BELOW_A1";

  /**
   * Thứ tự chủ đề: tỷ lệ sai giảm dần (so bằng nhân chéo, không làm tròn) → số câu sai giảm dần →
   * số câu giảm dần → {@code topicId}. Dùng chung cho kết quả lúc chấm và bộ đọc lại kết quả đã lưu
   * (003 R-04, NFR-TEST-03) để hai nơi không lệch ở ca hòa.
   */
  public static final Comparator<TopicScore> TOPIC_ORDER =
      byWrongRatioDesc()
          .thenComparing(TopicScore::wrong, Comparator.reverseOrder())
          .thenComparing(TopicScore::total, Comparator.reverseOrder())
          .thenComparing(TopicScore::topicId);

  private Diagnosis() {}

  /**
   * Một câu đã (hoặc chưa) chấm. {@code level}, {@code knowledge} null khi chưa gán nhãn; {@code
   * earned} null khi tự luận chưa chấm.
   */
  public record Item(
      UUID questionId,
      Skill skill,
      CefrLevel level,
      Knowledge knowledge,
      Collection<UUID> topicIds,
      BigDecimal points,
      BigDecimal earned) {

    boolean graded() {
      return earned != null;
    }
  }

  /** {@code cefr}: {@code A1}…{@code C2}, {@link #BELOW_A1}, hoặc null khi {@code pending}. */
  public record SkillLevel(
      Skill skill, BigDecimal earned, BigDecimal max, boolean pending, String cefr) {}

  public record KnowledgeScore(Knowledge knowledge, BigDecimal earned, BigDecimal max) {}

  public record TopicScore(UUID topicId, int wrong, int total, boolean weak) {}

  /**
   * @param topics mọi chủ đề có câu đã chấm, sắp theo tỷ lệ sai giảm dần
   * @param overallCefr null khi chưa chấm câu nào
   */
  public record Result(
      List<SkillLevel> skills,
      String overallCefr,
      boolean pending,
      List<KnowledgeScore> knowledge,
      List<TopicScore> topics) {

    public List<TopicScore> weakTopics() {
      return topics.stream().filter(TopicScore::weak).toList();
    }
  }

  /** Số từ đã hiển thị và số từ bị đánh dấu không hiểu ở một mức. */
  public record VocabCount(VocabLevel level, int seen, int unknown) {}

  public static Result evaluate(
      List<Item> items, CefrBands fallbackBands, DiagnosisProperties props) {
    boolean byQuestionLevel = !items.isEmpty() && items.stream().allMatch(i -> i.level() != null);

    Map<Skill, List<Item>> bySkill = new EnumMap<>(Skill.class);
    for (Item i : items) {
      bySkill.computeIfAbsent(i.skill(), s -> new ArrayList<>()).add(i);
    }
    List<SkillLevel> skills = new ArrayList<>();
    boolean anyPending = false;
    for (Map.Entry<Skill, List<Item>> e : bySkill.entrySet()) {
      List<Item> list = e.getValue();
      BigDecimal max = sum(list, Item::points);
      BigDecimal earned = sum(list.stream().filter(Item::graded).toList(), Item::earned);
      boolean pending = list.stream().anyMatch(i -> !i.graded());
      anyPending |= pending;
      String cefr =
          pending ? null : level(list, byQuestionLevel, fallbackBands, props.levelPassRatio());
      skills.add(new SkillLevel(e.getKey(), earned, max, pending, cefr));
    }

    List<Item> graded = items.stream().filter(Item::graded).toList();
    String overall =
        graded.isEmpty()
            ? null
            : level(graded, byQuestionLevel, fallbackBands, props.levelPassRatio());

    return new Result(
        List.copyOf(skills), overall, anyPending, knowledge(graded), topics(graded, props));
  }

  /** Mức của các câu đã chấm trong {@code list} (bỏ câu chưa chấm). */
  private static String level(
      List<Item> list, boolean byQuestionLevel, CefrBands bands, BigDecimal passRatio) {
    List<Item> graded = list.stream().filter(Item::graded).toList();
    if (graded.isEmpty()) {
      return null;
    }
    if (!byQuestionLevel) {
      BigDecimal max = sum(graded, Item::points);
      if (max.signum() == 0) {
        return null;
      }
      return bands.levelOf(TestScoring.percent(sum(graded, Item::earned), max)).name();
    }
    String achieved = BELOW_A1;
    for (CefrLevel level : CefrLevel.values()) {
      List<Item> atLevel = graded.stream().filter(i -> i.level() == level).toList();
      if (atLevel.isEmpty()) {
        continue;
      }
      if (!passes(sum(atLevel, Item::earned), sum(atLevel, Item::points), passRatio)) {
        break;
      }
      achieved = level.name();
    }
    return achieved;
  }

  private static List<KnowledgeScore> knowledge(List<Item> graded) {
    Map<Knowledge, BigDecimal[]> acc = new EnumMap<>(Knowledge.class);
    for (Item i : graded) {
      if (i.knowledge() == null) {
        continue;
      }
      BigDecimal[] a =
          acc.computeIfAbsent(
              i.knowledge(), k -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
      a[0] = a[0].add(i.earned());
      a[1] = a[1].add(i.points());
    }
    return acc.entrySet().stream()
        .map(e -> new KnowledgeScore(e.getKey(), e.getValue()[0], e.getValue()[1]))
        .toList();
  }

  private static List<TopicScore> topics(List<Item> graded, DiagnosisProperties props) {
    Map<UUID, int[]> acc = new LinkedHashMap<>(); // wrong, total
    for (Item i : graded) {
      boolean wrong = i.earned().compareTo(i.points()) < 0;
      for (UUID topic : i.topicIds() == null ? List.<UUID>of() : i.topicIds()) {
        if (topic == null) {
          continue;
        }
        int[] a = acc.computeIfAbsent(topic, t -> new int[2]);
        a[0] += wrong ? 1 : 0;
        a[1] += 1;
      }
    }
    return acc.entrySet().stream()
        .map(
            e -> {
              int wrong = e.getValue()[0];
              int total = e.getValue()[1];
              boolean weak =
                  total >= props.minQuestions()
                      && passes(
                          BigDecimal.valueOf(wrong),
                          BigDecimal.valueOf(total),
                          props.weakTopicRatio());
              return new TopicScore(e.getKey(), wrong, total, weak);
            })
        .sorted(TOPIC_ORDER)
        .toList();
  }

  /**
   * Mức từ vựng ước lượng (R-21): {@code A1}, {@code A2}, {@code B1}, {@code B2}, {@code ABOVE_B2},
   * {@link #BELOW_A1}; null khi bài không hiển thị từ nào.
   */
  public static String vocabLevel(Collection<VocabCount> counts, DiagnosisProperties props) {
    Map<VocabLevel, int[]> byLevel = new EnumMap<>(VocabLevel.class);
    for (VocabCount c : counts) {
      int[] a = byLevel.computeIfAbsent(c.level(), l -> new int[2]);
      a[0] += c.seen();
      a[1] += c.unknown();
    }
    if (byLevel.values().stream().allMatch(a -> a[0] == 0)) {
      return null;
    }
    String achieved = BELOW_A1;
    for (VocabLevel level : VocabLevel.values()) {
      int[] a = byLevel.get(level);
      if (a == null || a[0] == 0) {
        continue;
      }
      int known = Math.max(0, a[0] - a[1]);
      if (!passes(BigDecimal.valueOf(known), BigDecimal.valueOf(a[0]), props.vocabKnownRatio())) {
        break;
      }
      achieved = level.name();
    }
    return achieved;
  }

  private static Comparator<TopicScore> byWrongRatioDesc() {
    return (x, y) ->
        BigDecimal.valueOf(y.wrong())
            .multiply(BigDecimal.valueOf(x.total()))
            .compareTo(BigDecimal.valueOf(x.wrong()).multiply(BigDecimal.valueOf(y.total())));
  }

  /** {@code part / whole ≥ ratio}, so sánh bằng nhân chéo để không làm tròn. */
  private static boolean passes(BigDecimal part, BigDecimal whole, BigDecimal ratio) {
    if (whole.signum() == 0) {
      return false;
    }
    return part.compareTo(whole.multiply(ratio)) >= 0;
  }

  private static BigDecimal sum(
      List<Item> list, java.util.function.Function<Item, BigDecimal> field) {
    return list.stream()
        .map(field)
        .filter(Objects::nonNull)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }
}
