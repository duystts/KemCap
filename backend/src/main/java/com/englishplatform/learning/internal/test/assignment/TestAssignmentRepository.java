package com.englishplatform.learning.internal.test.assignment;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TestAssignmentRepository extends JpaRepository<TestAssignment, UUID> {

  /**
   * Khóa dòng lần giao khi bắt đầu lượt và khi hủy: hai request "bắt đầu" song song chỉ tạo một
   * lượt, và không hủy được lần giao vừa có lượt (NFR-REL-09).
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select ta from TestAssignment ta where ta.id = :id")
  Optional<TestAssignment> findForUpdate(@Param("id") UUID id);

  /**
   * Lần giao của một học viên kèm tên bài và lượt làm (nếu có), mới nhất trước; một truy vấn. Phần
   * tử: {@code [TestAssignment, String title, TestAttempt|null]}.
   */
  @Query(
      """
      select ta, t.title, a from TestAssignment ta
        join Test t on t.id = ta.testId
        left join TestAttempt a on a.assignmentId = ta.id
      where ta.studentId = :studentId
        and (:includeCancelled = true or ta.cancelledAt is null)
      order by ta.createdAt desc, ta.id
      """)
  List<Object[]> findRowsOfStudent(
      @Param("studentId") UUID studentId, @Param("includeCancelled") boolean includeCancelled);

  /** Một lần giao kèm tên bài và lượt làm (như {@link #findRowsOfStudent}). */
  @Query(
      """
      select ta, t.title, a from TestAssignment ta
        join Test t on t.id = ta.testId
        left join TestAttempt a on a.assignmentId = ta.id
      where ta.id = :id
      """)
  List<Object[]> findRow(@Param("id") UUID id);

  /** Lần giao kèm mục đích hiện tại của bài: {@code [TestAssignment, TestPurpose]}. */
  @Query(
      """
      select ta, t.purpose from TestAssignment ta
        join Test t on t.id = ta.testId
      where ta.id = :id
      """)
  List<Object[]> findWithPurpose(@Param("id") UUID id);

  /**
   * Ẩn danh hóa (NFR-PRIV-02): hủy các lần giao còn mở (chưa hủy, chưa có lượt làm). Chạy lại không
   * đổi gì.
   */
  @Modifying
  @Query(
      value =
          """
          update test_assignment ta set cancelled_at = :now, updated_at = :now
          where ta.student_id = :studentId and ta.cancelled_at is null
            and not exists (select 1 from test_attempt a where a.assignment_id = ta.id)
          """,
      nativeQuery = true)
  int cancelOpenOf(@Param("studentId") UUID studentId, @Param("now") Instant now);
}
