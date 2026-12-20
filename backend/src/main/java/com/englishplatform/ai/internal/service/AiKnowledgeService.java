package com.englishplatform.ai.internal.service;

import com.englishplatform.ai.internal.client.AiClient;
import com.englishplatform.ai.internal.rag.KnowledgeCategory;
import com.englishplatform.ai.internal.rag.KnowledgeDoc;
import com.englishplatform.ai.internal.rag.KnowledgeDocRepository;
import com.englishplatform.ai.internal.rag.RagRetriever;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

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
  private final TransactionTemplate txTemplate;

  public AiKnowledgeService(
      KnowledgeDocRepository repository,
      AiClient aiClient,
      RagRetriever retriever,
      TransactionTemplate txTemplate) {
    this.repository = repository;
    this.aiClient = aiClient;
    this.retriever = retriever;
    this.txTemplate = txTemplate;
  }

  @Transactional(readOnly = true)
  public List<KnowledgeDocDto> listAll() {
    return repository.findAllByOrderByCategoryAscTitleAsc().stream()
        .map(KnowledgeDocDto::of)
        .toList();
  }

  public KnowledgeDocDto create(
      String title, KnowledgeCategory category, String content, boolean active) {
    Optional<String> embedding = computeEmbedding(title, content);
    KnowledgeDoc doc = new KnowledgeDoc(title, category, content, active);
    embedding.ifPresent(doc::setEmbedding);
    return KnowledgeDocDto.of(repository.save(doc));
  }

  public KnowledgeDocDto update(
      UUID id, String title, KnowledgeCategory category, String content, boolean active) {
    if (!repository.existsById(id)) {
      throw new BusinessException(ErrorCode.NOT_FOUND);
    }
    Optional<String> embedding = computeEmbedding(title, content);
    return txTemplate.execute(
        status -> {
          KnowledgeDoc doc =
              repository.findById(id).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
          doc.update(title, category, content, active);
          embedding.ifPresent(doc::setEmbedding);
          return KnowledgeDocDto.of(repository.save(doc));
        });
  }

  @Transactional
  public void delete(UUID id) {
    if (!repository.existsById(id)) {
      throw new BusinessException(ErrorCode.NOT_FOUND);
    }
    repository.deleteById(id);
  }

  public int reindexAll() {
    List<KnowledgeDoc> docs = repository.findAllByOrderByCategoryAscTitleAsc();
    int embedded = 0;
    for (KnowledgeDoc doc : docs) {
      Optional<String> embedding = computeEmbedding(doc.getTitle(), doc.getContent());
      if (embedding.isPresent()) {
        String value = embedding.get();
        UUID docId = doc.getId();
        txTemplate.executeWithoutResult(
            status ->
                repository
                    .findById(docId)
                    .ifPresent(
                        current -> {
                          current.setEmbedding(value);
                          repository.save(current);
                        }));
        embedded++;
      }
    }
    return embedded;
  }

  private Optional<String> computeEmbedding(String title, String content) {
    return aiClient.embed(title + "\n" + content).map(retriever::serializeEmbedding);
  }
}
