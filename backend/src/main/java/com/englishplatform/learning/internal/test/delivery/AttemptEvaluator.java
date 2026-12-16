package com.englishplatform.learning.internal.test.delivery;

import com.englishplatform.learning.internal.test.authoring.QuestionType;
import com.englishplatform.learning.internal.test.authoring.TestQuestion;
import com.englishplatform.learning.internal.test.authoring.TestVersion;
import com.englishplatform.learning.internal.test.scoring.CefrBands;
import com.englishplatform.learning.internal.test.scoring.Diagnosis;
import com.englishplatform.learning.internal.test.scoring.DiagnosisProperties;
import com.englishplatform.learning.internal.test.scoring.ScoringResult;
import com.englishplatform.learning.internal.test.scoring.TestScoring;
import com.englishplatform.learning.internal.test.vocab.VocabLevel;
import com.englishplatform.learning.internal.test.vocab.VocabService;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Ghép dữ liệu lượt làm với các hàm thuần {@link TestScoring} và {@link Diagnosis} (FR-S10, FR-S17,
 * FR-S31). Không I/O ngoài từ điển trong bộ nhớ của {@link VocabService}.
 */
@Component
@EnableConfigurationProperties(DiagnosisProperties.class)
public class AttemptEvaluator {

  private final VocabService vocab;
  private final DiagnosisProperties props;

  AttemptEvaluator(VocabService vocab, DiagnosisProperties props) {
    this.vocab = vocab;
    this.props = props;
  }

  /**
   * @param vocabLevel mức từ vựng ước lượng (R-21), null khi bài không có từ tiếng Anh
   */
  public record Evaluation(ScoringResult scoring, Diagnosis.Result diagnosis, String vocabLevel) {

    public Map<UUID, BigDecimal> points() {
      return scoring.perQuestionPoints();
    }

    public boolean pending() {
      return scoring.pending();
    }
  }

  /**
   * @param submitting lúc nộp: tự luận bỏ trống được 0 điểm ngay (không có gì để chấm)
   */
  Evaluation evaluate(
      TestVersion version,
      Collection<TestAnswer> answers,
      Collection<String> unknownWords,
      boolean submitting) {
    return evaluate(version, answers, unknownWords, submitting, null);
  }

  Evaluation evaluate(
      TestVersion version,
      Collection<TestAnswer> answers,
      Collection<String> unknownWords,
      boolean submitting,
      Set<UUID> allowedQuestionIds) {
    Map<UUID, TestAnswer> byQuestion = new HashMap<>();
    answers.forEach(a -> byQuestion.put(a.getQuestionId(), a));
    List<TestQuestion> questions =
        allowedQuestionIds == null
            ? version.allQuestions()
            : version.allQuestions().stream()
                .filter(q -> allowedQuestionIds.contains(q.getId()))
                .toList();

    Map<UUID, Set<UUID>> selections = new HashMap<>();
    Map<UUID, BigDecimal> essayPoints = new HashMap<>();
    for (TestQuestion q : questions) {
      TestAnswer a = byQuestion.get(q.getId());
      if (q.getType() == QuestionType.ESSAY) {
        if (a != null && a.getPoints() != null) {
          essayPoints.put(q.getId(), a.getPoints());
        } else if (submitting && (a == null || isBlank(a.getTextAnswer()))) {
          essayPoints.put(q.getId(), BigDecimal.ZERO);
        }
      } else if (a != null && a.getSelectedOptionIds() != null) {
        selections.put(q.getId(), new HashSet<>(a.getSelectedOptionIds()));
      }
    }
    return score(
        questions,
        selections,
        essayPoints,
        CefrBands.of(version.getCefrBands()),
        vocabLevel(version, unknownWords, allowedQuestionIds));
  }

  /**
   * Chấm thử khi xem trước (T248): cùng {@link TestScoring} và {@link Diagnosis} như chấm thật để
   * mức CEFR khớp (bài đủ nhãn tính theo mức câu). Bỏ câu nháp chưa đủ kỹ năng/điểm; tự luận để chờ
   * chấm; không tính mức từ vựng.
   */
  public Evaluation preview(TestVersion version, Map<UUID, Set<UUID>> selections) {
    List<TestQuestion> questions =
        version.allQuestions().stream()
            .filter(
                q -> q.getSkill() != null && q.getPoints() != null && q.getPoints().signum() > 0)
            .toList();
    int[] raw = version.getCefrBands();
    CefrBands bands = CefrBands.isValid(raw) ? CefrBands.of(raw) : CefrBands.DEFAULT;
    return score(questions, selections, Map.of(), bands, null);
  }

  private Evaluation score(
      List<TestQuestion> questions,
      Map<UUID, Set<UUID>> selections,
      Map<UUID, BigDecimal> essayPoints,
      CefrBands bands,
      String vocabLevel) {
    ScoringResult scoring =
        TestScoring.score(
            questions.stream()
                .map(
                    q ->
                        new TestScoring.Question(
                            q.getId(),
                            q.getType(),
                            q.getSkill(),
                            q.getPoints(),
                            q.correctOptionIds()))
                .toList(),
            selections,
            essayPoints,
            bands);
    List<Diagnosis.Item> items =
        questions.stream()
            .map(
                q ->
                    new Diagnosis.Item(
                        q.getId(),
                        q.getSkill(),
                        q.getLevel(),
                        q.getKnowledge(),
                        q.getTopicIds(),
                        q.getPoints(),
                        scoring.perQuestionPoints().get(q.getId())))
            .toList();
    return new Evaluation(scoring, Diagnosis.evaluate(items, bands, props), vocabLevel);
  }

  /** Mức từ vựng từ các từ đã hiển thị trong phiên bản và các từ bị đánh dấu (R-21). */
  String vocabLevel(TestVersion version, Collection<String> unknownWords) {
    return vocabLevel(version, unknownWords, null);
  }

  String vocabLevel(
      TestVersion version, Collection<String> unknownWords, Set<UUID> allowedQuestionIds) {
    Map<String, VocabLevel> shown = vocab.levelsOf(PaperWords.of(version, allowedQuestionIds));
    Set<String> unknown = new LinkedHashSet<>();
    for (String w : unknownWords) {
      String key = PaperWords.normalize(w);
      if (shown.containsKey(key)) {
        unknown.add(key);
      }
    }
    Map<VocabLevel, int[]> counts = new EnumMap<>(VocabLevel.class);
    shown.forEach(
        (word, level) -> {
          int[] c = counts.computeIfAbsent(level, l -> new int[2]);
          c[0]++;
          if (unknown.contains(word)) {
            c[1]++;
          }
        });
    return Diagnosis.vocabLevel(
        counts.entrySet().stream()
            .map(e -> new Diagnosis.VocabCount(e.getKey(), e.getValue()[0], e.getValue()[1]))
            .toList(),
        props);
  }

  VocabLevel levelOf(String word) {
    return vocab.levelOf(word);
  }

  private static boolean isBlank(String s) {
    return s == null || s.isBlank();
  }
}
