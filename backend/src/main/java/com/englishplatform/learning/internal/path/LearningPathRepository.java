package com.englishplatform.learning.internal.path;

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
