package com.englishplatform.catalog.internal.enrollment;

import com.englishplatform.catalog.EnrollmentSource;
import com.englishplatform.catalog.EnrollmentStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EnrollmentRepository extends JpaRepository<Enrollment, UUID> {

  /** Đọc và khóa dòng ({@code SELECT … FOR UPDATE}) — hủy không chen với thanh toán đầu tiên. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from Enrollment e where e.id = :id")
  Optional<Enrollment> lockById(@Param("id") UUID id);

  boolean existsByTeacherIdAndStudentIdAndStatusIn(
      UUID teacherId, UUID studentId, Collection<EnrollmentStatus> statuses);

  boolean existsByTeacherIdAndStatusIn(UUID teacherId, Collection<EnrollmentStatus> statuses);

  @Query(
      "select distinct e.studentId from Enrollment e"
          + " where e.teacherId = :teacherId and e.status in :statuses")
  List<UUID> findStudentIdsByTeacher(
      @Param("teacherId") UUID teacherId, @Param("statuses") Collection<EnrollmentStatus> statuses);

  /** Gói hết hạn hoặc dùng hết nhưng còn buổi đã đặt: giáo viên vẫn còn việc phải dạy (FR-004). */
  @Query(
      "select distinct e.studentId from Enrollment e where e.teacherId = :teacherId"
          + " and e.sessionsReserved > 0")
  List<UUID> findStudentIdsWithBookedSessions(@Param("teacherId") UUID teacherId);

  @Query(
      "select distinct e.teacherId from Enrollment e"
          + " where e.studentId = :studentId and e.status in :statuses"
          + " and e.teacherId is not null")
  List<UUID> findTeacherIdsByStudent(
      @Param("studentId") UUID studentId, @Param("statuses") Collection<EnrollmentStatus> statuses);

  /** Ghi danh chưa hủy của học viên (R-22: cùng một giáo viên), cũ nhất trước. */
  List<Enrollment> findByStudentIdAndStatusNotOrderByCreatedAt(
      UUID studentId, EnrollmentStatus status);

  /** Mọi tham số tùy chọn (null = bỏ qua); mới nhất trước. */
  default List<Enrollment> search(UUID studentId, UUID teacherId, EnrollmentStatus status) {
    return search(studentId, teacherId, status, null, false);
  }

  /** Như trên, thêm nguồn và "chưa có giáo viên" (002 FR-S22/S23). */
  @Query(
      """
      select e from Enrollment e
      where (:studentId is null or e.studentId = :studentId)
        and (:teacherId is null or e.teacherId = :teacherId)
        and (:status is null or e.status = :status)
        and (:source is null or e.source = :source)
        and (:teacherMissing = false or e.teacherId is null)
      order by e.createdAt desc
      """)
  List<Enrollment> search(
      @Param("studentId") UUID studentId,
      @Param("teacherId") UUID teacherId,
      @Param("status") EnrollmentStatus status,
      @Param("source") EnrollmentSource source,
      @Param("teacherMissing") boolean teacherMissing);

  /** Ghi danh tự đăng ký đang chờ thanh toán của học viên (tối đa một, FR-S22). */
  Optional<Enrollment> findFirstByStudentIdAndSourceAndStatus(
      UUID studentId, EnrollmentSource source, EnrollmentStatus status);

  @Query("select e.id from Enrollment e where e.source = :source")
  List<UUID> findIdsBySource(@Param("source") EnrollmentSource source);

  List<Enrollment> findByStudentIdIn(Collection<UUID> studentIds);

  /** 002 R-01, spec M-1: có ghi danh nào từng được kích hoạt (kể cả đã hết hạn/hủy sau đó). */
  boolean existsByStudentIdAndActivatedAtIsNotNull(UUID studentId);

  /**
   * 002 T244 (FR-S06): mỗi học viên từng có ghi danh được kích hoạt (không còn tiềm năng) kèm cờ
   * đang có ghi danh {@code ACTIVE}.
   */
  @Query(
      "select e.studentId as studentId,"
          + " max(case when e.status = com.englishplatform.catalog.EnrollmentStatus.ACTIVE"
          + " then 1 else 0 end) as learning"
          + " from Enrollment e where e.activatedAt is not null group by e.studentId")
  List<StudentEnrollmentFlag> findActivatedStudentFlags();

  /** Dòng của {@link #findActivatedStudentFlags()}; {@code learning} là 1 hoặc 0. */
  interface StudentEnrollmentFlag {
    UUID getStudentId();

    int getLearning();
  }

  @Query("select e.id from Enrollment e where e.status in :statuses")
  List<UUID> findIdsByStatusIn(@Param("statuses") Collection<EnrollmentStatus> statuses);

  /** FR-031: lý do hủy là văn bản tự do, có thể nhắc học viên; giữ ai hủy và khi nào. */
  @Modifying
  @Query(
      "update Enrollment e set e.cancelReason = null"
          + " where e.studentId = :studentId and e.cancelReason is not null")
  int clearCancelReasonsOf(@Param("studentId") UUID studentId);
}
