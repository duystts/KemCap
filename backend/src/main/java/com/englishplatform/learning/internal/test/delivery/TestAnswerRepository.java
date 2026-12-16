package com.englishplatform.learning.internal.test.delivery;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TestAnswerRepository extends JpaRepository<TestAnswer, UUID> {

  List<TestAnswer> findByAttemptId(UUID attemptId);

  Optional<TestAnswer> findByAttemptIdAndQuestionId(UUID attemptId, UUID questionId);

  /** Số câu chưa chấm theo lượt (sau khi nộp chỉ còn tự luận chờ chấm). */
  @Query(
      """
      select a.attemptId, count(a) from TestAnswer a
      where a.attemptId in :attemptIds and a.points is null
      group by a.attemptId
      """)
  List<Object[]> countUngraded(@Param("attemptIds") java.util.Collection<UUID> attemptIds);

  /**
   * Lưu một câu bằng một câu SQL (NFR-PERF-02, REL-03): chỉ khi người gọi là chủ lượt, lượt còn
   * {@code IN_PROGRESS}, chưa quá {@code deadline + 30 s} và câu thuộc phiên bản của lượt; trả 0
   * khi không đủ điều kiện. {@code FOR SHARE} chờ lần nộp đang chạy để câu lưu muộn không lọt sau
   * khi đã chấm. Hai thẻ lưu cùng câu: giá trị sau cùng thắng ({@code ON CONFLICT DO UPDATE}).
   *
   * @param optionIds mảng Postgres dạng {@code {uuid,uuid}} hoặc null
   */
  @Modifying
  @Query(
      value =
          """
          insert into test_answer
            (id, attempt_id, question_id, selected_option_ids, text_answer, created_at, updated_at)
          select gen_random_uuid(), a.id, q.id, cast(:optionIds as uuid[]), cast(:text as text),
                 cast(:now as timestamptz), cast(:now as timestamptz)
          from test_attempt a
          join test_group g on g.version_id = a.version_id
          join test_question q on q.group_id = g.id
          where a.id = :attemptId
            and q.id = :questionId
            and (a.selected_question_ids is null or q.id = any(a.selected_question_ids))
            and a.student_id = :studentId
            and a.status = 'IN_PROGRESS'
            and (a.deadline_at is null
                 or a.deadline_at + interval '30 seconds' >= cast(:now as timestamptz))
          for share of a
          on conflict (attempt_id, question_id) do update
            set selected_option_ids = excluded.selected_option_ids,
                text_answer = excluded.text_answer,
                updated_at = excluded.updated_at
          """,
      nativeQuery = true)
  int upsert(
      @Param("attemptId") UUID attemptId,
      @Param("studentId") UUID studentId,
      @Param("questionId") UUID questionId,
      @Param("optionIds") String optionIds,
      @Param("text") String text,
      @Param("now") Instant now);

  /**
   * Ẩn danh hóa (FR-S28, NFR-PRIV-02): xóa nội dung trả lời và nhận xét, giữ {@code points}.
   * Idempotent.
   */
  @Modifying
  @Query(
      value =
          """
          update test_answer set text_answer = null, grader_comment = null,
                 selected_option_ids = null
          where attempt_id in (select id from test_attempt where student_id = :studentId)
            and (text_answer is not null or grader_comment is not null
                 or selected_option_ids is not null)
          """,
      nativeQuery = true)
  int anonymize(@Param("studentId") UUID studentId);
}
