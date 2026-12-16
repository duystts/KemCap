package com.englishplatform.learning.internal.test.delivery;

import com.englishplatform.learning.internal.test.authoring.GroupKind;
import com.englishplatform.learning.internal.test.authoring.QuestionType;
import com.englishplatform.learning.internal.test.authoring.Skill;
import com.englishplatform.learning.internal.test.authoring.TestVersion;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Đề cho người làm (NFR-SEC-03): nhóm, câu, lựa chọn {@code {id, text}} theo thứ tự (xáo khi bật
 * {@code shuffleOptions}). Kiểu dữ liệu <b>không có</b> trường đáp án đúng, giải thích hay hướng
 * dẫn chấm, nên không thể lộ qua JSON. Dùng cho xem trước (U3) và lượt làm (U5).
 */
public record PaperView(
    String title, String description, Integer durationMinutes, List<PaperGroup> groups) {

  public record PaperGroup(
      UUID id,
      GroupKind kind,
      String passage,
      UUID audioAssetId,
      Integer maxPlays,
      List<PaperQuestion> questions) {}

  public record PaperQuestion(
      UUID id,
      QuestionType type,
      String prompt,
      Skill skill,
      BigDecimal points,
      Integer wordLimit,
      List<PaperOption> options) {}

  public record PaperOption(UUID id, String text) {}

  /**
   * @param shuffleSeed hạt xáo trộn; lượt làm nên dùng giá trị cố định theo lượt để thứ tự không
   *     đổi khi tải lại
   */
  public static PaperView of(String title, TestVersion version, long shuffleSeed) {
    return of(title, version, shuffleSeed, null, version.getDurationMinutes());
  }

  public static PaperView of(
      String title,
      TestVersion version,
      long shuffleSeed,
      Set<UUID> allowedQuestionIds,
      Integer durationMinutes) {
    Random random = new Random(shuffleSeed);
    List<PaperGroup> groups =
        version.getGroups().stream()
            .map(
                g -> {
                  List<PaperQuestion> qs =
                      g.getQuestions().stream()
                          .filter(
                              q ->
                                  allowedQuestionIds == null
                                      || allowedQuestionIds.contains(q.getId()))
                          .map(
                              q -> {
                                List<PaperOption> options =
                                    new ArrayList<>(
                                        q.getOptions().stream()
                                            .map(o -> new PaperOption(o.getId(), o.getText()))
                                            .toList());
                                if (version.isShuffleOptions()) {
                                  Collections.shuffle(options, random);
                                }
                                return new PaperQuestion(
                                    q.getId(),
                                    q.getType(),
                                    q.getPrompt(),
                                    q.getSkill(),
                                    q.getPoints(),
                                    q.getWordLimit(),
                                    List.copyOf(options));
                              })
                          .toList();
                  if (qs.isEmpty()) {
                    return null;
                  }
                  return new PaperGroup(
                      g.getId(),
                      g.getKind(),
                      g.getPassage(),
                      g.getAudioAssetId(),
                      g.getMaxPlays(),
                      qs);
                })
            .filter(java.util.Objects::nonNull)
            .toList();
    return new PaperView(title, version.getDescription(), durationMinutes, groups);
  }
}
