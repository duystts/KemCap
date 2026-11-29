package com.englishplatform.learning.internal.test.delivery;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Chỉ đọc; ghi bằng {@link AttemptResultWriter}. */
public interface AttemptKnowledgeRepository extends JpaRepository<AttemptKnowledge, UUID> {

  List<AttemptKnowledge> findByAttemptId(UUID attemptId);
}
