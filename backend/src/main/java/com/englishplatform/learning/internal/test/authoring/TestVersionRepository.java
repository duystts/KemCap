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

  /**
   * Như {@link #findWithContent} và nạp luôn chủ đề của câu: chấm và chẩn đoán một lượt làm cần cả
   * cây trong một truy vấn (NFR-PERF-01, U5).
   */
  @Query(
      """
      select v from TestVersion v
      left join fetch v.groups g
      left join fetch g.questions q
      left join fetch q.options
      left join fetch q.topicIds
      where v.id = :id
      """)
  Optional<TestVersion> findWithContentAndTopics(@Param("id") UUID id);

  /** Nhóm thuộc phiên bản (đếm lượt nghe, U5); rỗng khi nhóm không thuộc phiên bản. */
  @Query("select g from TestGroup g where g.id = :groupId and g.version.id = :versionId")
  Optional<TestGroup> findGroupOfVersion(
      @Param("versionId") UUID versionId, @Param("groupId") UUID groupId);

  /** Số câu của phiên bản (thông tin test đầu vào, U5). */
  @Query("select count(q) from TestQuestion q where q.group.version.id = :versionId")
  long countQuestions(@Param("versionId") UUID versionId);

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
