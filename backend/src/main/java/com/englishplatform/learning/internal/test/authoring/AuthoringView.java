package com.englishplatform.learning.internal.test.authoring;

import com.englishplatform.learning.internal.test.scoring.CefrLevel;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Nội dung đầy đủ của một phiên bản cho người soạn, <b>có</b> đáp án, giải thích và hướng dẫn chấm.
 * Chỉ trả cho người quản lý bài (giáo vụ hoặc chủ bài). Đề cho người làm dùng {@code
 * delivery.PaperView}.
 */
public record AuthoringView(
    UUID versionId,
    int number,
    String title,
    String description,
    Integer durationMinutes,
    int[] cefrBands,
    boolean shuffleOptions,
    List<Group> groups) {

  public record Group(
      UUID id,
      GroupKind kind,
      String passage,
      UUID audioAssetId,
      Integer maxPlays,
      List<Question> questions) {}

  public record Question(
      UUID id,
      QuestionType type,
      String prompt,
      Skill skill,
      BigDecimal points,
      String explanation,
      String rubric,
      Integer wordLimit,
      List<Option> options,
      CefrLevel level,
      Knowledge knowledge,
      List<UUID> topicIds) {}

  public record Option(UUID id, String text, boolean correct) {}

  /** {@code title}: tên bài (thuộc bài, không theo phiên bản), gửi lại trong PUT draft (T246). */
  public static AuthoringView of(String title, TestVersion v) {
    return new AuthoringView(
        v.getId(),
        v.getNumber(),
        title,
        v.getDescription(),
        v.getDurationMinutes(),
        v.getCefrBands(),
        v.isShuffleOptions(),
        v.getGroups().stream()
            .map(
                g ->
                    new Group(
                        g.getId(),
                        g.getKind(),
                        g.getPassage(),
                        g.getAudioAssetId(),
                        g.getMaxPlays(),
                        g.getQuestions().stream()
                            .map(
                                q ->
                                    new Question(
                                        q.getId(),
                                        q.getType(),
                                        q.getPrompt(),
                                        q.getSkill(),
                                        q.getPoints(),
                                        q.getExplanation(),
                                        q.getRubric(),
                                        q.getWordLimit(),
                                        q.getOptions().stream()
                                            .map(
                                                o ->
                                                    new Option(
                                                        o.getId(), o.getText(), o.isCorrect()))
                                            .toList(),
                                        q.getLevel(),
                                        q.getKnowledge(),
                                        q.getTopicIds()))
                            .toList()))
            .toList());
  }
}
