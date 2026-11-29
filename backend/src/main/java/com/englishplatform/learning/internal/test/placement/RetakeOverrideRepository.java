package com.englishplatform.learning.internal.test.placement;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RetakeOverrideRepository extends JpaRepository<RetakeOverride, UUID> {

  /** Cho phép chưa dùng; đã có thì giữ nguyên (idempotent, unique một phần). */
  @Modifying
  @Query(
      value =
          """
          insert into placement_retake_override (id, student_id, granted_by, granted_at)
          values (gen_random_uuid(), :studentId, :grantedBy, cast(:now as timestamptz))
          on conflict (student_id) where used_at is null do nothing
          """,
      nativeQuery = true)
  int grant(
      @Param("studentId") UUID studentId,
      @Param("grantedBy") UUID grantedBy,
      @Param("now") Instant now);

  /**
   * Dùng quyền làm lại sớm: đặt {@code used_at} có điều kiện; trả 1 khi dùng được, 0 khi không có
   * hoặc request song song đã dùng (NFR-REL-09).
   */
  @Modifying
  @Query(
      value =
          """
          update placement_retake_override set used_at = cast(:now as timestamptz)
          where student_id = :studentId and used_at is null
          """,
      nativeQuery = true)
  int consume(@Param("studentId") UUID studentId, @Param("now") Instant now);

  @Query(
      value =
          "select count(*) > 0 from placement_retake_override"
              + " where student_id = :studentId and used_at is null",
      nativeQuery = true)
  boolean hasUnused(@Param("studentId") UUID studentId);
}
