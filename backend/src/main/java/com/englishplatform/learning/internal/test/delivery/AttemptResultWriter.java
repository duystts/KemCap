package com.englishplatform.learning.internal.test.delivery;

import com.englishplatform.learning.internal.test.delivery.AttemptEvaluator.Evaluation;
import com.englishplatform.learning.internal.test.scoring.Diagnosis;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Ghi kết quả chấm của một lượt bằng <b>một</b> câu SQL (NFR-PERF-01): điểm từng câu ({@code
 * test_answer}, thêm dòng cho câu bỏ trống), kỹ năng, loại kiến thức, chủ đề — các CTE ghi dữ liệu
 * của Postgres — và đọc luôn tên chủ đề cho kết quả. Upsert nên chạy lại (chấm tự luận, đánh dấu
 * từ) chỉ ghi đè giá trị.
 */
@Component
class AttemptResultWriter {

  @PersistenceContext private EntityManager em;

  /** Trả tên các chủ đề có trong kết quả. */
  Map<UUID, String> write(UUID attemptId, Evaluation evaluation, Instant now) {
    em.flush(); // điểm chấm tay vừa sửa phải nằm trong DB trước câu ghi gộp
    List<Object> params = new ArrayList<>();
    String a = param(params, attemptId);
    String n = param(params, now);

    StringJoiner answers = new StringJoiner(", ");
    evaluation
        .points()
        .forEach(
            (questionId, points) ->
                answers.add(
                    "(gen_random_uuid(), cast(%s as uuid), cast(%s as uuid), %s,"
                            .formatted(a, param(params, questionId), numeric(params, points))
                        + " cast(%s as timestamptz), cast(%s as timestamptz))".formatted(n, n)));

    StringJoiner skills = new StringJoiner(", ");
    for (Diagnosis.SkillLevel s : evaluation.diagnosis().skills()) {
      skills.add(
          "(cast(%s as uuid), %s, %s, %s, %s, %s)"
              .formatted(
                  a,
                  param(params, s.skill().name()),
                  numeric(params, s.earned()),
                  numeric(params, s.max()),
                  param(params, s.pending()),
                  text(params, s.cefr())));
    }

    StringBuilder sql =
        new StringBuilder("with ans as (")
            .append(
                "insert into test_answer (id, attempt_id, question_id, points, created_at, updated_at)"
                    + " values ")
            .append(answers)
            .append(
                " on conflict (attempt_id, question_id) do update"
                    + " set points = excluded.points, updated_at = excluded.updated_at returning 1)")
            .append(
                ", sk as (insert into test_attempt_skill (attempt_id, skill, earned, max, pending,")
            .append(" cefr) values ")
            .append(skills)
            .append(
                " on conflict (attempt_id, skill) do update set earned = excluded.earned,"
                    + " max = excluded.max, pending = excluded.pending, cefr = excluded.cefr"
                    + " returning 1)");

    List<Diagnosis.KnowledgeScore> knowledge = evaluation.diagnosis().knowledge();
    if (!knowledge.isEmpty()) {
      StringJoiner rows = new StringJoiner(", ");
      for (Diagnosis.KnowledgeScore k : knowledge) {
        rows.add(
            "(cast(%s as uuid), %s, %s, %s)"
                .formatted(
                    a,
                    param(params, k.knowledge().name()),
                    numeric(params, k.earned()),
                    numeric(params, k.max())));
      }
      sql.append(", kn as (insert into test_attempt_knowledge (attempt_id, knowledge, earned, max)")
          .append(" values ")
          .append(rows)
          .append(
              " on conflict (attempt_id, knowledge) do update set earned = excluded.earned,"
                  + " max = excluded.max returning 1)");
    }

    List<Diagnosis.TopicScore> topics = evaluation.diagnosis().topics();
    StringJoiner topicIds = new StringJoiner(", ");
    if (!topics.isEmpty()) {
      StringJoiner rows = new StringJoiner(", ");
      for (Diagnosis.TopicScore t : topics) {
        String id = param(params, t.topicId());
        topicIds.add("cast(%s as uuid)".formatted(id));
        rows.add(
            "(cast(%s as uuid), cast(%s as uuid), %s, %s, %s)"
                .formatted(
                    a,
                    id,
                    param(params, t.wrong()),
                    param(params, t.total()),
                    param(params, t.weak())));
      }
      sql.append(", tp as (insert into test_attempt_topic (attempt_id, topic_id, wrong, total,")
          .append(" weak) values ")
          .append(rows)
          .append(
              " on conflict (attempt_id, topic_id) do update set wrong = excluded.wrong,"
                  + " total = excluded.total, weak = excluded.weak returning 1)");
    }
    sql.append(" select id, name from test_topic where ")
        .append(topics.isEmpty() ? "false" : "id in (" + topicIds + ")");

    Query query = em.createNativeQuery(sql.toString());
    for (int i = 0; i < params.size(); i++) {
      query.setParameter(i + 1, params.get(i));
    }
    Map<UUID, String> names = new LinkedHashMap<>();
    for (Object row : query.getResultList()) {
      Object[] cols = (Object[]) row;
      names.put((UUID) cols[0], (String) cols[1]);
    }
    return names;
  }

  private static String param(List<Object> params, Object value) {
    params.add(value);
    return "?" + params.size();
  }

  /** null ghi thẳng {@code NULL} (Hibernate không suy được kiểu của tham số null). */
  private static String numeric(List<Object> params, BigDecimal value) {
    return value == null ? "null" : "cast(%s as numeric)".formatted(param(params, value));
  }

  private static String text(List<Object> params, String value) {
    return value == null ? "null" : "cast(%s as varchar)".formatted(param(params, value));
  }
}
