package com.englishplatform.learning.internal.test.delivery;

import com.englishplatform.learning.internal.path.DiagnosisSnapshot;
import com.englishplatform.learning.internal.test.authoring.Skill;
import com.englishplatform.learning.internal.test.scoring.Diagnosis;
import com.englishplatform.learning.internal.test.vocab.VocabLevel;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Đọc lại kết quả chẩn đoán <b>đã lưu</b> của một lượt test đầu vào thành {@link DiagnosisSnapshot}
 * cho bộ sinh bản nháp lộ trình (003 R-04). Không dùng {@code ResultView} (mang cả đề và câu trả
 * lời). Số câu SQL cố định (5), không phụ thuộc số chủ đề/từ (NFR-PERF-03).
 */
@Component
public class PlacementDiagnosisReader {

  /** Chẩn đoán của một lượt kèm học viên làm bài. */
  public record PlacementDiagnosis(UUID studentId, DiagnosisSnapshot snapshot) {}

  /** Chẩn đoán kèm trạng thái sơ bộ và mục tiêu (aim) của lượt test đầu vào cho trợ lý AI. */
  public record PlacementDiagnosisForAi(
      UUID studentId,
      boolean preliminary,
      String aimGoalType,
      String aimTargetCefr,
      String aimTargetLabel,
      String aimSelfLevel,
      Integer aimWeeklyHours,
      DiagnosisSnapshot snapshot) {}

  /** Lượt test đầu vào đã chấm xong hoặc đã nộp gần nhất. */
  public record LatestPlacement(UUID attemptId, Instant submittedAt) {}

  private final TestAttemptRepository attempts;
  private final AttemptSkillRepository skills;
  private final AttemptKnowledgeRepository knowledge;

  @PersistenceContext private EntityManager em;

  PlacementDiagnosisReader(
      TestAttemptRepository attempts,
      AttemptSkillRepository skills,
      AttemptKnowledgeRepository knowledge) {
    this.attempts = attempts;
    this.skills = skills;
    this.knowledge = knowledge;
  }

  /**
   * Bản chụp của lượt {@code attemptId}; rỗng khi không có lượt, không phải lượt test đầu vào hoặc
   * chưa chấm xong ({@code COMPLETED}).
   */
  @Transactional(readOnly = true)
  public Optional<PlacementDiagnosis> snapshot(UUID attemptId) {
    TestAttempt attempt = attempts.findById(attemptId).orElse(null);
    if (attempt == null
        || attempt.getSource() != AttemptSource.PLACEMENT
        || attempt.getStatus() != AttemptStatus.COMPLETED) {
      return Optional.empty();
    }
    return Optional.of(new PlacementDiagnosis(attempt.getStudentId(), buildSnapshot(attempt)));
  }

  /**
   * Bản chụp dành cho trợ lý AI: chấp nhận cả lượt {@code COMPLETED} lẫn {@code AWAITING_GRADING}
   * (kết quả sơ bộ ngay sau khi nộp bài có câu tự luận) và giữ nguyên mục tiêu (aim) của lượt.
   */
  @Transactional(readOnly = true)
  public Optional<PlacementDiagnosisForAi> snapshotForAi(UUID attemptId) {
    TestAttempt attempt = attempts.findById(attemptId).orElse(null);
    if (attempt == null
        || attempt.getSource() != AttemptSource.PLACEMENT
        || (attempt.getStatus() != AttemptStatus.COMPLETED
            && attempt.getStatus() != AttemptStatus.AWAITING_GRADING)) {
      return Optional.empty();
    }
    return Optional.of(
        new PlacementDiagnosisForAi(
            attempt.getStudentId(),
            attempt.getStatus() != AttemptStatus.COMPLETED,
            attempt.getAimGoalType(),
            attempt.getAimTargetCefr(),
            attempt.getAimTargetLabel(),
            attempt.getAimSelfLevel(),
            attempt.getAimWeeklyHours(),
            buildSnapshot(attempt)));
  }

  private DiagnosisSnapshot buildSnapshot(TestAttempt attempt) {
    UUID attemptId = attempt.getId();
    List<DiagnosisSnapshot.SkillScore> skillScores =
        skills.findByAttemptId(attemptId).stream()
            .sorted(Comparator.comparing(AttemptSkill::getSkill))
            .map(
                s ->
                    new DiagnosisSnapshot.SkillScore(
                        s.getSkill(), s.getCefr(), s.getEarned(), s.getMax()))
            .toList();
    Set<Skill> assessed = EnumSet.noneOf(Skill.class);
    skillScores.forEach(s -> assessed.add(s.skill()));
    // kỹ năng không có dòng = bài không có câu kỹ năng đó → "chưa đánh giá"
    List<Skill> notAssessed =
        Arrays.stream(Skill.values()).filter(s -> !assessed.contains(s)).toList();

    List<DiagnosisSnapshot.KnowledgeScore> knowledgeScores =
        knowledge.findByAttemptId(attemptId).stream()
            .sorted(Comparator.comparing(AttemptKnowledge::getKnowledge))
            .map(
                k ->
                    new DiagnosisSnapshot.KnowledgeScore(
                        k.getKnowledge(), k.getEarned(), k.getMax()))
            .toList();

    return new DiagnosisSnapshot(
        attempt.getId(),
        attempt.getSubmittedAt(),
        attempt.getOverallCefr(),
        skillScores,
        notAssessed,
        knowledgeScores,
        weakTopics(attemptId),
        attempt.getVocabLevel(),
        unknownWords(attemptId));
  }

  /** Lượt test đầu vào {@code COMPLETED} nộp gần nhất của học viên (nguồn "Sinh lại", M-5). */
  @Transactional(readOnly = true)
  public Optional<LatestPlacement> latestCompletedPlacement(UUID studentId) {
    return attempts.findCompletedPlacements(studentId, Limit.of(1)).stream()
        .findFirst()
        .map(a -> new LatestPlacement(a.getId(), a.getSubmittedAt()));
  }

  /** Lượt test đầu vào đã nộp gần nhất (gồm cả {@code AWAITING_GRADING}) cho trợ lý AI. */
  @Transactional(readOnly = true)
  public Optional<LatestPlacement> latestSubmittedPlacement(UUID studentId) {
    return attempts
        .findLatestSubmittedPlacement(studentId)
        .map(a -> new LatestPlacement(a.getId(), a.getSubmittedAt()));
  }

  /**
   * Chủ đề yếu kèm tên hiện tại trong danh mục; chủ đề không còn trong danh mục bị bỏ (như kết quả
   * hiện cho người làm). Sắp bằng {@link Diagnosis#TOPIC_ORDER} để trùng thứ tự lúc chấm.
   */
  private List<DiagnosisSnapshot.WeakTopic> weakTopics(UUID attemptId) {
    List<Object[]> rows =
        em.createQuery(
                """
                select t.topicId, c.name, t.wrong, t.total
                from AttemptTopic t, TestTopic c
                where c.id = t.topicId and t.attemptId = :attemptId and t.weak = true
                """,
                Object[].class)
            .setParameter("attemptId", attemptId)
            .getResultList();
    Map<UUID, String> names = new HashMap<>();
    List<Diagnosis.TopicScore> scores = new ArrayList<>();
    for (Object[] r : rows) {
      UUID topicId = (UUID) r[0];
      names.put(topicId, (String) r[1]);
      scores.add(new Diagnosis.TopicScore(topicId, (Integer) r[2], (Integer) r[3], true));
    }
    return scores.stream()
        .sorted(Diagnosis.TOPIC_ORDER)
        .map(
            s ->
                new DiagnosisSnapshot.WeakTopic(
                    s.topicId(), names.get(s.topicId()), s.wrong(), s.total()))
        .toList();
  }

  /** Mỗi từ một lần (cùng từ có thể đánh dấu ở nhiều câu), sắp theo mức rồi chữ cái. */
  private List<DiagnosisSnapshot.UnknownWord> unknownWords(UUID attemptId) {
    return em
        .createQuery(
            """
            select distinct w.word, w.cefr from AttemptUnknownWord w
            where w.attemptId = :attemptId
            """,
            Object[].class)
        .setParameter("attemptId", attemptId)
        .getResultList()
        .stream()
        .map(
            r ->
                new DiagnosisSnapshot.UnknownWord((String) r[0], VocabLevel.valueOf((String) r[1])))
        .sorted(
            Comparator.comparing(DiagnosisSnapshot.UnknownWord::level)
                .thenComparing(DiagnosisSnapshot.UnknownWord::word))
        .toList();
  }
}
