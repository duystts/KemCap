package com.englishplatform.ai.internal.service;

import com.englishplatform.ai.internal.client.AiClient;
import com.englishplatform.ai.internal.rag.KnowledgeCategory;
import com.englishplatform.ai.internal.rag.KnowledgeDoc;
import com.englishplatform.ai.internal.rag.KnowledgeDocRepository;
import com.englishplatform.ai.internal.rag.RagRetriever;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Quản lý tài liệu tri thức RAG cho trợ lý AI (chỉ Admin). */
@Service
public class AiKnowledgeService {

  public record KnowledgeDocDto(
      UUID id,
      String title,
      KnowledgeCategory category,
      String content,
      boolean active,
      boolean hasEmbedding) {
    public static KnowledgeDocDto of(KnowledgeDoc doc) {
      return new KnowledgeDocDto(
          doc.getId(),
          doc.getTitle(),
          doc.getCategory(),
          doc.getContent(),
          doc.isActive(),
          doc.getEmbedding() != null && !doc.getEmbedding().isBlank());
    }
  }

  private final KnowledgeDocRepository repository;
  private final AiClient aiClient;
  private final RagRetriever retriever;

  public AiKnowledgeService(
      KnowledgeDocRepository repository, AiClient aiClient, RagRetriever retriever) {
    this.repository = repository;
    this.aiClient = aiClient;
    this.retriever = retriever;
  }

  @Transactional(readOnly = true)
  public List<KnowledgeDocDto> listAll() {
    return repository.findAllByOrderByCategoryAscTitleAsc().stream()
        .map(KnowledgeDocDto::of)
        .toList();
  }

  @Transactional
  public KnowledgeDocDto create(
      String title, KnowledgeCategory category, String content, boolean active) {
    KnowledgeDoc doc = new KnowledgeDoc(title, category, content, active);
    embedInto(doc);
    return KnowledgeDocDto.of(repository.save(doc));
  }

  @Transactional
  public KnowledgeDocDto update(
      UUID id, String title, KnowledgeCategory category, String content, boolean active) {
    KnowledgeDoc doc =
        repository.findById(id).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
    doc.update(title, category, content, active);
    embedInto(doc);
    return KnowledgeDocDto.of(doc);
  }

  @Transactional
  public void delete(UUID id) {
    if (!repository.existsById(id)) {
      throw new BusinessException(ErrorCode.NOT_FOUND);
    }
    repository.deleteById(id);
  }

  @Transactional
  public int reindexAll() {
    List<KnowledgeDoc> docs = repository.findAllByOrderByCategoryAscTitleAsc();
    int embedded = 0;
    for (KnowledgeDoc doc : docs) {
      if (embedInto(doc)) {
        embedded++;
      }
    }
    return embedded;
  }

  private boolean embedInto(KnowledgeDoc doc) {
    return aiClient
        .embed(doc.getTitle() + "\n" + doc.getContent())
        .map(retriever::serializeEmbedding)
        .map(
            json -> {
              doc.setEmbedding(json);
              return true;
            })
        .orElse(false);
  }
}
