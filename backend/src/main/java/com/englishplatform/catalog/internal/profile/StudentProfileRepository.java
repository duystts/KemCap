package com.englishplatform.catalog.internal.profile;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StudentProfileRepository extends JpaRepository<StudentProfile, UUID> {

  /**
   * Hồ sơ có thể chưa có (giáo vụ chưa nhập); tạo dòng rỗng để còn khóa được. Hai giao dịch cùng
   * chèn thì giao dịch sau chờ giao dịch trước rồi bỏ qua (R-22).
   */
  @Modifying
  @Query(
      value =
          "insert into student_profile (user_id, created_at, updated_at)"
              + " values (:studentId, now(), now()) on conflict (user_id) do nothing",
      nativeQuery = true)
  int insertIfMissing(@Param("studentId") UUID studentId);

  /**
   * Khóa dòng hồ sơ học viên tới hết giao dịch: tuần tự hóa tạo ghi danh và đổi giáo viên của cùng
   * một học viên (R-22, NFR-REL-12).
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from StudentProfile p where p.userId = :studentId")
  Optional<StudentProfile> lockById(@Param("studentId") UUID studentId);
}
