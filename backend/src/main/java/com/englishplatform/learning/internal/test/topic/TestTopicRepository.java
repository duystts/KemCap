package com.englishplatform.learning.internal.test.topic;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TestTopicRepository extends JpaRepository<TestTopic, UUID> {

  @Query("select t from TestTopic t where lower(t.name) = lower(:name)")
  Optional<TestTopic> findByNameIgnoreCase(@Param("name") String name);

  @Query(
      """
      select t from TestTopic t
      where (:active is null or t.active = :active)
      order by lower(t.name)
      """)
  List<TestTopic> search(@Param("active") Boolean active);

  @Query("select t.id from TestTopic t where t.id in :ids and t.active = false")
  List<UUID> findInactiveIds(@Param("ids") Collection<UUID> ids);

  @Query("select t.id from TestTopic t where t.id in :ids")
  List<UUID> findExistingIds(@Param("ids") Collection<UUID> ids);
}
