package com.englishplatform.catalog.internal.consultation;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ConsultationRequestRepository extends JpaRepository<ConsultationRequest, UUID> {

  boolean existsByStudentIdAndStatusIn(UUID studentId, Collection<ConsultationStatus> statuses);

  List<ConsultationRequest> findByStudentIdOrderByCreatedAtDesc(UUID studentId);

  /**
   * {@code status}, {@code studentId} null = bỏ qua bộ lọc; cũ nhất trước để xử lý theo thứ tự đến.
   */
  @Query(
      """
      select c from ConsultationRequest c
      where (:status is null or c.status = :status)
        and (:studentId is null or c.studentId = :studentId)
      order by c.createdAt
      """)
  List<ConsultationRequest> search(
      @Param("status") ConsultationStatus status, @Param("studentId") UUID studentId);

  /** Đọc và khóa dòng: hai giáo vụ cập nhật cùng yêu cầu thì người sau thấy trạng thái mới. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select c from ConsultationRequest c where c.id = :id")
  Optional<ConsultationRequest> lockById(@Param("id") UUID id);

  /** Ẩn danh hóa (review U7 F9): đóng yêu cầu đang mở để không còn trong hàng đợi của giáo vụ. */
  @Modifying
  @Query(
      """
      update ConsultationRequest c
      set c.status = com.englishplatform.catalog.internal.consultation.ConsultationStatus.CLOSED,
          c.handledAt = :now, c.updatedAt = :now
      where c.studentId = :studentId and c.status in :open
      """)
  int closeOpenOf(
      @Param("studentId") UUID studentId,
      @Param("open") Collection<ConsultationStatus> open,
      @Param("now") Instant now);

  /** Ẩn danh hóa (NFR-PRIV-02): idempotent, chạy lại không đổi gì thêm. */
  @Modifying
  @Query(
      """
      update ConsultationRequest c
      set c.phone = null, c.preferredTime = null, c.note = null, c.handlerNote = null
      where c.studentId = :studentId
      """)
  int anonymizeOf(@Param("studentId") UUID studentId);
}
