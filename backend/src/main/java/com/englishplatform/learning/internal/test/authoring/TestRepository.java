package com.englishplatform.learning.internal.test.authoring;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TestRepository extends JpaRepository<Test, UUID> {

  /** Khóa dòng bài khi ghi (lưu nháp, xuất bản…) để hai lần tự lưu không chen nhau. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select t from Test t where t.id = :id")
  Optional<Test> findForUpdate(@Param("id") UUID id);

  /**
   * Thư viện lọc theo người gọi ngay trong SQL (FR-S07, M-15): giáo vụ thấy mọi bài; giáo viên thấy
   * bài thư viện đã xuất bản và bài riêng của mình. {@code titlePattern} luôn khác null ({@code %}
   * = không lọc).
   */
  @Query(
      """
      select t from Test t
      where (:admin = true
             or (t.scope = com.englishplatform.learning.internal.test.authoring.TestScope.LIBRARY
                 and t.status = com.englishplatform.learning.internal.test.authoring.TestStatus.PUBLISHED)
             or (t.scope = com.englishplatform.learning.internal.test.authoring.TestScope.PRIVATE
                 and t.ownerId = :caller))
        and (:purpose is null or t.purpose = :purpose)
        and (:status is null or t.status = :status)
        and (:scope is null or t.scope = :scope)
        and lower(t.title) like :titlePattern
      order by t.updatedAt desc, t.id
      """)
  List<Test> search(
      @Param("admin") boolean admin,
      @Param("caller") UUID caller,
      @Param("purpose") TestPurpose purpose,
      @Param("status") TestStatus status,
      @Param("scope") TestScope scope,
      @Param("titlePattern") String titlePattern);
}
