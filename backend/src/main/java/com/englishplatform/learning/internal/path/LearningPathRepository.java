package com.englishplatform.learning.internal.path;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LearningPathRepository extends JpaRepository<LearningPath, UUID> {

  /**
   * Lộ trình theo trạng thái — dùng cho {@code ACTIVE} và {@code DRAFT} (mỗi học viên tối đa một
   * dòng mỗi trạng thái nhờ unique partial index).
   */
  Optional<LearningPath> findByStudentIdAndStatus(UUID studentId, LearningPath.Status status);

  /**
   * Đã có lộ trình (nháp, đang dùng hoặc đã lưu trữ) sinh từ lượt test {@code attemptId} — chống
   * sinh trùng khi event được phát lại (003 NFR-REL-01).
   */
  boolean existsBySourceAttemptId(UUID attemptId);

  /**
   * Học viên đang có lộ trình lập từ test đầu vào (nháp hoặc đang dùng) với lượt nộp muộn hơn
   * {@code submittedAt} — lượt nộp sớm hơn hoàn tất muộn không sinh bản nháp (003 OQ-9, NFR-REL-02,
   * review-U2 F3).
   */
  @Query(
      """
      select count(p) > 0 from LearningPath p
      where p.studentId = :studentId
        and p.source = com.englishplatform.learning.internal.path.LearningPath.Source.PLACEMENT
        and p.status in (
          com.englishplatform.learning.internal.path.LearningPath.Status.DRAFT,
          com.englishplatform.learning.internal.path.LearningPath.Status.ACTIVE)
        and p.sourceSubmittedAt > :submittedAt
      """)
  boolean existsLaterPlacementPath(
      @Param("studentId") UUID studentId, @Param("submittedAt") Instant submittedAt);

  /**
   * Khóa lộ trình của một học viên tới hết transaction (003 review-U2 F1): sinh bản nháp và xóa lộ
   * trình khi ẩn danh hóa chạy tuần tự, nên bản nháp không thể sót lại sau ẩn danh hóa; hai lần
   * sinh cùng học viên cũng tuần tự. Khóa không gian tên riêng nên không ảnh hưởng dữ liệu; trả về
   * chuỗi rỗng.
   */
  @Query(
      value = "select cast(pg_advisory_xact_lock(hashtextextended(:key, 0)) as text)",
      nativeQuery = true)
  String lockStudentPaths(@Param("key") String studentPathsKey);

  /** Khóa của {@link #lockStudentPaths} cho học viên {@code studentId}. */
  static String lockKey(UUID studentId) {
    return "learning-path:" + studentId;
  }

  /** Lộ trình đã lưu trữ ({@code ARCHIVED}) của học viên, mới lưu trữ trước (003 FR-P13). */
  List<LearningPath> findByStudentIdAndStatusOrderByArchivedAtDesc(
      UUID studentId, LearningPath.Status status);

  /** Bản nháp của các học viên trong {@code studentIds} (giáo viên — FR-P17), mới sinh trước. */
  @Query(
      """
      select p from LearningPath p
      where p.status = com.englishplatform.learning.internal.path.LearningPath.Status.DRAFT
        and p.studentId in :studentIds
      order by p.createdAt desc, p.id
      """)
  List<LearningPath> findDraftsOf(@Param("studentIds") Collection<UUID> studentIds);

  /** Mọi bản nháp (giáo vụ — FR-P17), mới sinh trước. */
  @Query(
      """
      select p from LearningPath p
      where p.status = com.englishplatform.learning.internal.path.LearningPath.Status.DRAFT
      order by p.createdAt desc, p.id
      """)
  List<LearningPath> findAllDrafts();

  /** Ẩn danh hóa (FR-031): chặng, chủ đề, lịch sử sửa bị xóa theo ON DELETE CASCADE. */
  @Modifying
  @Query("delete from LearningPath p where p.studentId = :studentId")
  int deleteByStudent(@Param("studentId") UUID studentId);
}
