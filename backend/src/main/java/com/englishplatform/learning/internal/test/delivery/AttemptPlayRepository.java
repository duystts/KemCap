package com.englishplatform.learning.internal.test.delivery;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AttemptPlayRepository extends JpaRepository<AttemptPlay, AttemptPlay.Key> {

  List<AttemptPlay> findByAttemptId(UUID attemptId);

  /**
   * Tăng số lần nghe có điều kiện (M-13, NFR-REL-09): trả 1 khi tăng được, 0 khi đã đủ {@code max}.
   * Khóa dòng của {@code ON CONFLICT DO UPDATE} khiến các lần bấm song song đánh giá lại điều kiện
   * lần lượt.
   */
  @Modifying
  @Query(
      value =
          """
          insert into test_attempt_play (attempt_id, group_id, plays) values (:attemptId, :groupId, 1)
          on conflict (attempt_id, group_id) do update
            set plays = test_attempt_play.plays + 1
            where test_attempt_play.plays < :max
          """,
      nativeQuery = true)
  int increment(
      @Param("attemptId") UUID attemptId, @Param("groupId") UUID groupId, @Param("max") int max);

  @Query(
      value =
          "select plays from test_attempt_play where attempt_id = :attemptId and group_id = :groupId",
      nativeQuery = true)
  int plays(@Param("attemptId") UUID attemptId, @Param("groupId") UUID groupId);
}
