package com.englishplatform.learning.internal.test.delivery;

import com.englishplatform.learning.internal.test.authoring.Skill;
import com.englishplatform.learning.internal.test.topic.TestTopic;
import com.englishplatform.learning.internal.test.topic.TestTopicRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Trình độ sơ bộ (test thử)" cho hồ sơ năng lực (FR-S19, R-06): lượt test đầu vào đã nộp gần nhất,
 * không thay đánh giá chính thức. Người gọi đã kiểm quyền đọc hồ sơ học viên.
 */
@Component
public class PreliminaryResults {

  /**
   * Chủ đề sai nhiều nhất trước: so tỷ lệ sai bằng nhân chéo {@code BigDecimal} (không double,
   * NFR-REL-11), bằng nhau thì chủ đề sai nhiều câu hơn trước.
   */
  static final Comparator<AttemptTopic> WEAKEST_FIRST =
      ((Comparator<AttemptTopic>)
              (a, b) ->
                  BigDecimal.valueOf(b.getWrong())
                      .multiply(BigDecimal.valueOf(a.getTotal()))
                      .compareTo(
                          BigDecimal.valueOf(a.getWrong())
                              .multiply(BigDecimal.valueOf(b.getTotal()))))
          .thenComparing(AttemptTopic::getWrong, Comparator.reverseOrder());

  private final TestAttemptRepository attempts;
  private final AttemptSkillRepository skills;
  private final AttemptTopicRepository topics;
  private final TestTopicRepository topicCatalog;

  PreliminaryResults(
      TestAttemptRepository attempts,
      AttemptSkillRepository skills,
      AttemptTopicRepository topics,
      TestTopicRepository topicCatalog) {
    this.attempts = attempts;
    this.skills = skills;
    this.topics = topics;
    this.topicCatalog = topicCatalog;
  }

  public record SkillLevel(Skill skill, String cefr, boolean pending) {}

  public record WeakTopic(UUID topicId, String name, int wrong, int total) {}

  /**
   * @param status {@code AWAITING_GRADING} khi còn tự luận chờ chấm
   */
  public record Preliminary(
      UUID attemptId,
      Instant submittedAt,
      AttemptStatus status,
      String overallCefr,
      List<SkillLevel> skills,
      List<WeakTopic> weakTopics,
      String vocabLevel) {}

  @Transactional(readOnly = true)
  public Optional<Preliminary> latest(UUID studentId) {
    return attempts.findLatestSubmittedPlacement(studentId).map(this::of);
  }

  private Preliminary of(TestAttempt a) {
    List<AttemptTopic> weak =
        topics.findByAttemptId(a.getId()).stream().filter(AttemptTopic::isWeak).toList();
    Map<UUID, String> names =
        weak.isEmpty()
            ? Map.of()
            : topicCatalog
                .findAllById(weak.stream().map(AttemptTopic::getTopicId).toList())
                .stream()
                .collect(Collectors.toMap(TestTopic::getId, TestTopic::getName, (x, y) -> x));
    return new Preliminary(
        a.getId(),
        a.getSubmittedAt(),
        a.getStatus(),
        a.getOverallCefr(),
        skills.findByAttemptId(a.getId()).stream()
            .sorted(Comparator.comparing(AttemptSkill::getSkill))
            .map(s -> new SkillLevel(s.getSkill(), s.getCefr(), s.isPending()))
            .toList(),
        weak.stream()
            .filter(t -> names.containsKey(t.getTopicId()))
            .sorted(WEAKEST_FIRST)
            .map(
                t ->
                    new WeakTopic(
                        t.getTopicId(), names.get(t.getTopicId()), t.getWrong(), t.getTotal()))
            .toList(),
        a.getVocabLevel());
  }
}
