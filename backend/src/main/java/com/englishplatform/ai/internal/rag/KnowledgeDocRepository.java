package com.englishplatform.ai.internal.rag;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface KnowledgeDocRepository extends JpaRepository<KnowledgeDoc, UUID> {

  List<KnowledgeDoc> findByActiveTrueOrderByCategoryAscTitleAsc();

  List<KnowledgeDoc> findAllByOrderByCategoryAscTitleAsc();

  long countByActiveTrue();
}
