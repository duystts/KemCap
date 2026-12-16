package com.englishplatform.learning.internal.test.delivery;

import com.englishplatform.learning.internal.test.authoring.Knowledge;
import com.englishplatform.learning.internal.test.authoring.Skill;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Kết quả cho người làm (contracts/rest-api.md "Kết quả cho người làm" + bổ sung 2026-11-25).
 * {@code correctOptionIds}/{@code explanation} chỉ có ở bài được giao cho xem đáp án khi lượt đã
 * {@code COMPLETED} (U8, {@link ResultAssembler#revealsAnswers}); ngoài ra luôn null và <b>không có
 * khóa</b> trong JSON (NFR-SEC-03, FR-S20). Không bao giờ có hướng dẫn chấm. {@code diagnosis} chỉ
 * có với lượt {@code PLACEMENT} và không chứa đúng/sai từng câu (FR-S31).
 */
public record ResultView(
    UUID id,
    UUID attemptId,
    AttemptSource source,
    AttemptStatus status,
    String testTitle,
    Instant startedAt,
    Instant deadlineAt,
    Instant submittedAt,
    boolean autoSubmitted,
    boolean late,
    boolean audioIssueReported,
    List<SkillRow> skills,
    String overallCefr,
    BigDecimal score,
    BigDecimal maxScore,
    BigDecimal score10,
    List<AnswerResult> answers,
    PaperView paper,
    Map<UUID, List<String>> unknownWords,
    DiagnosisView diagnosis,
    @JsonInclude(JsonInclude.Include.NON_NULL) PlacementAimView aim) {

  /** {@code cefr}: {@code A1}…{@code C2}, {@code BELOW_A1}; null khi {@code pending}. */
  public record SkillRow(
      Skill skill, BigDecimal earned, BigDecimal max, boolean pending, String cefr) {}

  public record YourAnswer(List<UUID> selectedOptionIds, String textAnswer) {}

  public record AnswerResult(
      UUID questionId,
      YourAnswer yourAnswer,
      BigDecimal points,
      String graderComment,
      @JsonInclude(JsonInclude.Include.NON_NULL) List<UUID> correctOptionIds,
      @JsonInclude(JsonInclude.Include.NON_NULL) String explanation) {}

  public record KnowledgeRow(Knowledge knowledge, BigDecimal earned, BigDecimal max) {}

  public record WeakTopic(UUID topicId, String name, int wrong, int total) {}

  public record Score(BigDecimal earned, BigDecimal max) {}

  public record Word(String word, String cefr) {}

  /**
   * @param vocabLevel {@code A1}…{@code B2}, {@code ABOVE_B2}, {@code BELOW_A1}; null khi bài không
   *     có từ tiếng Anh
   * @param vocabCorrect điểm các câu loại Từ vựng, hiện song song với {@code vocabLevel} (R-21)
   */
  public record DiagnosisView(
      List<KnowledgeRow> knowledge,
      List<WeakTopic> weakTopics,
      String vocabLevel,
      Score vocabCorrect,
      List<Word> unknownWords) {}
}
