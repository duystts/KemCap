package com.englishplatform.learning.internal.test.authoring;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TestVersionRepository extends JpaRepository<TestVersion, UUID> {

  /** Phiên bản kèm nhóm → câu → lựa chọn trong một truy vấn (NFR-PERF-01, không N+1). */
  @Query(
      """
      select v from TestVersion v
      left join fetch v.groups g
      left join fetch g.questions q
      left join fetch q.options
      where v.id = :id
      """)
  Optional<TestVersion> findWithContent(@Param("id") UUID id);

  List<TestVersion> findByTestIdOrderByNumber(UUID testId);

  /** Người gọi là chủ một bài có phiên bản dùng asset này (NFR-SEC-09). */
  @Query(
      """
      select count(g) > 0 from TestGroup g, Test t
      where g.audioAssetId = :assetId
        and t.id = g.version.testId
        and t.ownerId = :caller
      """)
  boolean isUsedByTestOf(@Param("assetId") UUID assetId, @Param("caller") UUID caller);
}
