package com.englishplatform.learning.internal.path.draft;

import com.englishplatform.learning.internal.test.authoring.Knowledge;
import com.englishplatform.learning.internal.test.authoring.Skill;
import com.englishplatform.learning.internal.test.vocab.VocabLevel;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Bản chụp chẩn đoán của một lượt test đầu vào lúc sinh bản nháp (003 data-model.md, FR-P11, M-1):
 * lưu JSON trong {@code learning_path.diagnosis_snapshot} và trả nguyên cho giáo viên. Chỉ gồm số
 * liệu tổng hợp — không có câu hỏi, đáp án hay câu trả lời (NFR-SEC-03).
 *
 * @param overallCefr {@code A1}…{@code C2} hoặc {@code BELOW_A1}
 * @param skills kỹ năng có câu trong bài, theo thứ tự enum {@link Skill}
 * @param notAssessed kỹ năng không có câu nào, theo thứ tự enum {@link Skill}
 * @param knowledge theo thứ tự enum {@link Knowledge}
 * @param weakTopics chủ đề yếu còn trong danh mục, theo thứ tự của {@code Diagnosis.TOPIC_ORDER}
 * @param vocabLevel {@code A1}…{@code B2}, {@code ABOVE_B2}, {@code BELOW_A1}; null khi bài không
 *     hiển thị từ nào
 * @param unknownWords từ học viên đánh dấu không hiểu (mỗi từ một lần), theo mức rồi chữ cái
 */
public record DiagnosisSnapshot(
    UUID attemptId,
    Instant submittedAt,
    String overallCefr,
    List<SkillScore> skills,
    List<Skill> notAssessed,
    List<KnowledgeScore> knowledge,
    List<WeakTopic> weakTopics,
    String vocabLevel,
    List<UnknownWord> unknownWords) {

  public DiagnosisSnapshot {
    skills = skills == null ? List.of() : List.copyOf(skills);
    notAssessed = notAssessed == null ? List.of() : List.copyOf(notAssessed);
    knowledge = knowledge == null ? List.of() : List.copyOf(knowledge);
    weakTopics = weakTopics == null ? List.of() : List.copyOf(weakTopics);
    unknownWords = unknownWords == null ? List.of() : List.copyOf(unknownWords);
  }

  /** {@code cefr}: {@code A1}…{@code C2}, {@code BELOW_A1}; null khi kỹ năng còn câu chờ chấm. */
  public record SkillScore(Skill skill, String cefr, BigDecimal earned, BigDecimal max) {}

  public record KnowledgeScore(Knowledge knowledge, BigDecimal earned, BigDecimal max) {}

  /** {@code name}: tên hiện tại trong danh mục chủ đề lúc chụp. */
  public record WeakTopic(UUID topicId, String name, int wrong, int total) {}

  public record UnknownWord(String word, VocabLevel level) {}
}
