package com.englishplatform.learning.internal.test.delivery;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TestAttemptRepository extends JpaRepository<TestAttempt, UUID> {

  /**
   * Khóa dòng lượt làm khi nộp/chấm: nộp tay và job tự nộp chạy song song chỉ chấm một lần
   * (NFR-REL-04).
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select a from TestAttempt a where a.id = :id")
  Optional<TestAttempt> findForUpdate(@Param("id") UUID id);

  @Query(
      """
      select a from TestAttempt a
      where a.studentId = :studentId
        and a.source = com.englishplatform.learning.internal.test.delivery.AttemptSource.PLACEMENT
        and a.status = com.englishplatform.learning.internal.test.delivery.AttemptStatus.IN_PROGRESS
      """)
  Optional<TestAttempt> findOpenPlacement(@Param("studentId") UUID studentId);

  /** Lượt test đầu vào đã nộp gần nhất (thời hạn làm lại M-10, khối {@code preliminary}). */
  @Query(
      """
      select a from TestAttempt a
      where a.studentId = :studentId
        and a.source = com.englishplatform.learning.internal.test.delivery.AttemptSource.PLACEMENT
        and a.submittedAt is not null
      order by a.submittedAt desc, a.id
      """)
  List<TestAttempt> findSubmittedPlacements(@Param("studentId") UUID studentId, Limit limit);

  default Optional<TestAttempt> findLatestSubmittedPlacement(UUID studentId) {
    return findSubmittedPlacements(studentId, Limit.of(1)).stream().findFirst();
  }

  /**
   * Lượt test đầu vào đã chấm xong ({@code COMPLETED}), nộp gần nhất trước — nguồn cho "Sinh lại"
   * bản nháp lộ trình (003 M-5). Khác {@link #findSubmittedPlacements}: bỏ lượt còn chờ chấm.
   */
  @Query(
      """
      select a from TestAttempt a
      where a.studentId = :studentId
        and a.source = com.englishplatform.learning.internal.test.delivery.AttemptSource.PLACEMENT
        and a.status = com.englishplatform.learning.internal.test.delivery.AttemptStatus.COMPLETED
      order by a.submittedAt desc, a.id
      """)
  List<TestAttempt> findCompletedPlacements(@Param("studentId") UUID studentId, Limit limit);

  /** Lượt đang mở đã quá {@code deadline + 30 s} ({@code threshold = now − 30 s}, nfr P-3). */
  @Query(
      """
      select a.id from TestAttempt a
      where a.status = com.englishplatform.learning.internal.test.delivery.AttemptStatus.IN_PROGRESS
        and a.deadlineAt < :threshold
      order by a.deadlineAt
      """)
  List<UUID> findExpired(@Param("threshold") Instant threshold);

  /** Lịch sử của người làm kèm tên bài (một truy vấn). */
  @Query(
      """
      select a, t.title from TestAttempt a, TestVersion v, Test t
      where v.id = a.versionId and t.id = v.testId
        and a.studentId = :studentId
        and (:source is null or a.source = :source)
      order by a.startedAt desc, a.id
      """)
  List<Object[]> findMine(
      @Param("studentId") UUID studentId, @Param("source") AttemptSource source);

  /**
   * Hàng đợi chấm lọc ngay trong SQL (R-16, NFR-PRIV-04): giáo vụ thấy tất cả; giáo viên thấy lượt
   * mình được giao chấm và lượt bài được giao của học viên mình phụ trách ({@code students}, U8 —
   * không rỗng: người gọi thêm id giả khi giáo viên chưa phụ trách ai).
   */
  @Query(
      """
      select a, t.title from TestAttempt a, TestVersion v, Test t
      where v.id = a.versionId and t.id = v.testId
        and a.status in :statuses
        and (:source is null or a.source = :source)
        and (:admin = true or a.graderId = :caller
             or (a.source = com.englishplatform.learning.internal.test.delivery.AttemptSource.ASSIGNMENT
                 and a.studentId in :students))
      order by a.submittedAt, a.id
      """)
  List<Object[]> findQueue(
      @Param("statuses") Collection<AttemptStatus> statuses,
      @Param("source") AttemptSource source,
      @Param("admin") boolean admin,
      @Param("caller") UUID caller,
      @Param("students") Collection<UUID> students);

  Optional<TestAttempt> findByAssignmentId(UUID assignmentId);

  /** Lượt bài được giao đã hoàn tất của học viên kèm tên bài, mới nộp trước (FR-S26). */
  @Query(
      """
      select a, t.title from TestAttempt a, TestVersion v, Test t
      where v.id = a.versionId and t.id = v.testId
        and a.studentId = :studentId
        and a.source = com.englishplatform.learning.internal.test.delivery.AttemptSource.ASSIGNMENT
        and a.status = com.englishplatform.learning.internal.test.delivery.AttemptStatus.COMPLETED
      order by a.submittedAt desc, a.id
      """)
  List<Object[]> findCompletedAssignments(@Param("studentId") UUID studentId);

  @Query(
      """
      select t.title from TestVersion v, Test t
      where t.id = v.testId and v.id = :versionId
      """)
  Optional<String> findTitleOfVersion(@Param("versionId") UUID versionId);

  /** Ẩn danh hóa (FR-S28): bỏ cờ báo lỗi âm thanh, giữ điểm và kết quả. */
  @Modifying
  @Query(
      value =
          "update test_attempt set audio_issue_reported = false"
              + " where student_id = :studentId and audio_issue_reported",
      nativeQuery = true)
  int anonymize(@Param("studentId") UUID studentId);
}
