package com.englishplatform.learning.internal.test.delivery;

import com.englishplatform.learning.internal.test.authoring.Knowledge;
import com.englishplatform.learning.internal.test.authoring.QuestionType;
import com.englishplatform.learning.internal.test.authoring.TestVersion;
import com.englishplatform.learning.internal.test.scoring.Diagnosis;
import com.englishplatform.learning.internal.test.vocab.VocabLevel;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Dựng {@link ResultView} và {@link AttemptView} từ dữ liệu đã nạp; không I/O. */
public final class ResultAssembler {

  private ResultAssembler() {}

  /** Kỹ năng, loại kiến thức, chủ đề: từ lần chấm vừa chạy hoặc từ các bảng kết quả đã lưu. */
  public record Outcome(
      List<Diagnosis.SkillLevel> skills,
      List<Diagnosis.KnowledgeScore> knowledge,
      List<Diagnosis.TopicScore> topics) {

    static Outcome of(Diagnosis.Result r) {
      return new Outcome(r.skills(), r.knowledge(), r.topics());
    }

    static Outcome stored(
        List<AttemptSkill> skills, List<AttemptKnowledge> knowledge, List<AttemptTopic> topics) {
      return new Outcome(
          skills.stream()
              .sorted(Comparator.comparing(AttemptSkill::getSkill))
              .map(
                  s ->
                      new Diagnosis.SkillLevel(
                          s.getSkill(), s.getEarned(), s.getMax(), s.isPending(), s.getCefr()))
              .toList(),
          knowledge.stream()
              .sorted(Comparator.comparing(AttemptKnowledge::getKnowledge))
              .map(k -> new Diagnosis.KnowledgeScore(k.getKnowledge(), k.getEarned(), k.getMax()))
              .toList(),
          topics.stream()
              .map(
                  t ->
                      new Diagnosis.TopicScore(
                          t.getTopicId(), t.getWrong(), t.getTotal(), t.isWeak()))
              .sorted(
                  Comparator.comparing(
                          (Diagnosis.TopicScore t) ->
                              BigDecimal.valueOf(t.wrong())
                                  .divide(
                                      BigDecimal.valueOf(t.total()),
                                      4,
                                      java.math.RoundingMode.HALF_UP))
                      .reversed()
                      .thenComparing(Diagnosis.TopicScore::wrong, Comparator.reverseOrder())
                      .thenComparing(Diagnosis.TopicScore::topicId))
              .toList());
    }
  }

  /** Hạt xáo lựa chọn cố định theo lượt: tải lại không đổi thứ tự. */
  static long shuffleSeed(UUID attemptId) {
    return attemptId.getMostSignificantBits() ^ attemptId.getLeastSignificantBits();
  }

  static PaperView paper(TestAttempt attempt, String title, TestVersion version) {
    Integer duration =
        attempt.getDeadlineAt() != null
            ? Integer.valueOf(
                (int)
                    Math.max(
                        1,
                        java.time.Duration.between(attempt.getStartedAt(), attempt.getDeadlineAt())
                            .toMinutes()))
            : version.getDurationMinutes();
    return PaperView.of(
        title, version, shuffleSeed(attempt.getId()), attempt.selectedQuestionIdSet(), duration);
  }

  static PlacementAimView aimView(TestAttempt attempt, TestVersion version) {
    if (!attempt.hasAim()) {
      return null;
    }
    int total = version.allQuestions().size();
    java.util.Set<UUID> allowed = attempt.selectedQuestionIdSet();
    int selected = allowed == null ? total : allowed.size();
    return new PlacementAimView(
        attempt.getAimGoalType(),
        attempt.getAimTargetCefr(),
        attempt.getAimTargetLabel(),
        attempt.getAimSelfLevel(),
        attempt.getAimWeeklyHours(),
        allowed != null && selected < total,
        total,
        selected);
  }

  static Map<UUID, List<String>> wordsByQuestion(List<AttemptUnknownWord> words) {
    return words.stream()
        .collect(
            Collectors.groupingBy(
                AttemptUnknownWord::getQuestionId,
                LinkedHashMap::new,
                Collectors.mapping(AttemptUnknownWord::getWord, Collectors.toList())));
  }

  static AttemptView attemptView(
      TestAttempt attempt,
      String title,
      TestVersion version,
      List<TestAnswer> answers,
      List<AttemptPlay> plays,
      List<AttemptUnknownWord> words,
      java.time.Instant now) {
    Map<UUID, Integer> playCount =
        plays.stream()
            .collect(Collectors.toMap(AttemptPlay::getGroupId, AttemptPlay::getPlays, (x, y) -> x));
    PaperView paper = paper(attempt, title, version);
    java.util.Set<UUID> visibleGroupIds =
        paper.groups().stream().map(PaperView.PaperGroup::id).collect(Collectors.toSet());
    return new AttemptView(
        attempt.getId(),
        attempt.getId(),
        attempt.getSource(),
        attempt.getStatus(),
        attempt.getStartedAt(),
        attempt.getDeadlineAt(),
        now,
        attempt.isAudioIssueReported(),
        paper,
        answers.stream()
            .map(
                a ->
                    new AttemptView.SavedAnswer(
                        a.getQuestionId(), a.getSelectedOptionIds(), a.getTextAnswer()))
            .toList(),
        version.getGroups().stream()
            .filter(g -> g.getAudioAssetId() != null && visibleGroupIds.contains(g.getId()))
            .map(
                g ->
                    new AttemptView.Play(
                        g.getId(), playCount.getOrDefault(g.getId(), 0), g.getMaxPlays()))
            .toList(),
        wordsByQuestion(words),
        aimView(attempt, version));
  }

  /**
   * Đáp án đúng và giải thích chỉ trả khi lượt là bài được giao ({@code ASSIGNMENT}), lần giao cho
   * xem đáp án và lượt đã {@code COMPLETED} (NFR-SEC-03, FR-S25, FR-S27). Test đầu vào không bao
   * giờ có (FR-S20).
   */
  static boolean revealsAnswers(AttemptSource source, AttemptStatus status, boolean revealAnswers) {
    return revealAnswers && source == AttemptSource.ASSIGNMENT && status == AttemptStatus.COMPLETED;
  }

  /**
   * @param points điểm từng câu (null = tự luận chưa chấm)
   * @param topicNames tên chủ đề theo id (chủ đề không còn tên thì bỏ qua)
   * @param revealAnswers lần giao của lượt có cho xem đáp án (false với test đầu vào)
   * @param hideObjectivePoints lượt bài được giao có mục đích khác Dạy học: ẩn điểm từng câu trắc
   *     nghiệm như test đầu vào (M-2, review U8 F1)
   * @param staffViewer người xem là nhân sự (giáo vụ, người chấm, giáo viên phụ trách): luôn thấy
   *     điểm từng câu; chỉ chủ lượt bị ẩn (Clarification 2026-11-29, FR-S19, T249)
   */
  public static ResultView result(
      TestAttempt attempt,
      String title,
      TestVersion version,
      List<TestAnswer> answers,
      Map<UUID, BigDecimal> points,
      Outcome outcome,
      Map<UUID, String> topicNames,
      List<AttemptUnknownWord> words,
      boolean revealAnswers,
      boolean hideObjectivePoints,
      boolean staffViewer) {
    boolean reveal = revealsAnswers(attempt.getSource(), attempt.getStatus(), revealAnswers);
    boolean hidePoints =
        !staffViewer && (hideObjectivePoints || attempt.getSource() == AttemptSource.PLACEMENT);
    Map<UUID, TestAnswer> byQuestion =
        answers.stream().collect(Collectors.toMap(TestAnswer::getQuestionId, a -> a, (x, y) -> x));
    java.util.Set<UUID> allowed = attempt.selectedQuestionIdSet();
    List<ResultView.AnswerResult> answerRows =
        version.allQuestions().stream()
            .filter(q -> allowed == null || allowed.contains(q.getId()))
            .map(
                q -> {
                  TestAnswer a = byQuestion.get(q.getId());
                  List<UUID> correct =
                      reveal && q.getType() != QuestionType.ESSAY
                          ? q.getOptions().stream()
                              .filter(o -> o.isCorrect())
                              .map(o -> o.getId())
                              .toList()
                          : null;
                  return new ResultView.AnswerResult(
                      q.getId(),
                      new ResultView.YourAnswer(
                          a == null ? null : a.getSelectedOptionIds(),
                          a == null ? null : a.getTextAnswer()),
                      // Test đầu vào và bài Cả hai được giao: không trả điểm từng câu trắc
                      // nghiệm, vì biết câu nào sai là suy ra được đáp án (FR-S20, M-2, SC-S05);
                      // câu tự luận vẫn có điểm và nhận xét.
                      hidePoints && q.getType() != QuestionType.ESSAY
                          ? null
                          : points.get(q.getId()),
                      a == null ? null : a.getGraderComment(),
                      correct,
                      reveal ? q.getExplanation() : null);
                })
            .toList();

    ResultView.DiagnosisView diagnosis = null;
    if (attempt.getSource() == AttemptSource.PLACEMENT) {
      Diagnosis.KnowledgeScore vocabScore =
          outcome.knowledge().stream()
              .filter(k -> k.knowledge() == Knowledge.VOCAB)
              .findFirst()
              .orElse(null);
      diagnosis =
          new ResultView.DiagnosisView(
              outcome.knowledge().stream()
                  .map(k -> new ResultView.KnowledgeRow(k.knowledge(), k.earned(), k.max()))
                  .toList(),
              outcome.topics().stream()
                  .filter(Diagnosis.TopicScore::weak)
                  .filter(t -> topicNames.containsKey(t.topicId()))
                  .map(
                      t ->
                          new ResultView.WeakTopic(
                              t.topicId(), topicNames.get(t.topicId()), t.wrong(), t.total()))
                  .toList(),
              attempt.getVocabLevel(),
              vocabScore == null
                  ? null
                  : new ResultView.Score(vocabScore.earned(), vocabScore.max()),
              distinctWords(words));
    }

    return new ResultView(
        attempt.getId(),
        attempt.getId(),
        attempt.getSource(),
        attempt.getStatus(),
        title,
        attempt.getStartedAt(),
        attempt.getDeadlineAt(),
        attempt.getSubmittedAt(),
        attempt.isAutoSubmitted(),
        attempt.isLate(),
        attempt.isAudioIssueReported(),
        outcome.skills().stream()
            .map(
                s -> new ResultView.SkillRow(s.skill(), s.earned(), s.max(), s.pending(), s.cefr()))
            .toList(),
        attempt.getOverallCefr(),
        attempt.getScore(),
        attempt.getMaxScore(),
        attempt.getScore10(),
        answerRows,
        paper(attempt, title, version),
        wordsByQuestion(words),
        diagnosis,
        aimView(attempt, version));
  }

  /** Từ đã đánh dấu (mỗi từ một lần), sắp theo mức rồi theo chữ. */
  static List<ResultView.Word> distinctWords(List<AttemptUnknownWord> words) {
    Map<String, String> byWord = new LinkedHashMap<>();
    words.forEach(w -> byWord.putIfAbsent(w.getWord(), w.getCefr()));
    return byWord.entrySet().stream()
        .map(e -> new ResultView.Word(e.getKey(), e.getValue()))
        .sorted(
            Comparator.comparing((ResultView.Word w) -> rank(w.cefr()))
                .thenComparing(ResultView.Word::word))
        .toList();
  }

  private static int rank(String cefr) {
    try {
      return VocabLevel.valueOf(cefr).ordinal();
    } catch (IllegalArgumentException | NullPointerException e) {
      return VocabLevel.values().length;
    }
  }
}
