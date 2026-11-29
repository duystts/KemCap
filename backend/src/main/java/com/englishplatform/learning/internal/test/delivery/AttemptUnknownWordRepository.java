package com.englishplatform.learning.internal.test.delivery;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AttemptUnknownWordRepository extends JpaRepository<AttemptUnknownWord, UUID> {

  List<AttemptUnknownWord> findByAttemptIdOrderByCreatedAtAscWordAsc(UUID attemptId);

  @Modifying
  @Query(
      value =
          "delete from attempt_unknown_word where attempt_id = :attemptId"
              + " and question_id = :questionId",
      nativeQuery = true)
  int deleteAllOf(@Param("attemptId") UUID attemptId, @Param("questionId") UUID questionId);

  @Modifying
  @Query(
      value =
          "delete from attempt_unknown_word where attempt_id = :attemptId"
              + " and question_id = :questionId and word not in (:keep)",
      nativeQuery = true)
  int deleteOthers(
      @Param("attemptId") UUID attemptId,
      @Param("questionId") UUID questionId,
      @Param("keep") Collection<String> keep);

  /**
   * Thêm các từ chưa có (từ đã có giữ nguyên {@code created_at}): gửi lại cùng danh sách không đổi
   * gì (idempotent, FR-S30). Hai mảng song song dạng literal Postgres.
   */
  @Modifying
  @Query(
      value =
          """
          insert into attempt_unknown_word
            (attempt_id, question_id, word, cefr, marked_after_submit, created_at)
          select :attemptId, :questionId, w.word, w.cefr, :afterSubmit, cast(:now as timestamptz)
          from unnest(cast(:words as text[]), cast(:cefrs as text[])) as w(word, cefr)
          on conflict (attempt_id, question_id, word) do nothing
          """,
      nativeQuery = true)
  int insertMissing(
      @Param("attemptId") UUID attemptId,
      @Param("questionId") UUID questionId,
      @Param("words") String words,
      @Param("cefrs") String cefrs,
      @Param("afterSubmit") boolean afterSubmit,
      @Param("now") Instant now);

  /** Ẩn danh hóa (FR-S28, NFR-PRIV-07): xóa mọi từ đã đánh dấu của học viên. */
  @Modifying
  @Query(
      value =
          "delete from attempt_unknown_word where attempt_id in"
              + " (select id from test_attempt where student_id = :studentId)",
      nativeQuery = true)
  int deleteByStudent(@Param("studentId") UUID studentId);
}
