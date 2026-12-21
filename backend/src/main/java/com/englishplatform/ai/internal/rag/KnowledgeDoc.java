package com.englishplatform.ai.internal.rag;

import com.englishplatform.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/** Tài liệu tri thức website dùng cho RAG hỏi đáp của trợ lý AI. */
@Entity
@Table(name = "ai_knowledge_doc")
public class KnowledgeDoc extends BaseEntity {

  @Column(nullable = false, length = 200)
  private String title;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 50)
  private KnowledgeCategory category;

  @Column(nullable = false)
  private String content;

  @Column private String embedding;

  @Column(nullable = false)
  private boolean active = true;

  protected KnowledgeDoc() {}

  public KnowledgeDoc(String title, KnowledgeCategory category, String content, boolean active) {
    this.title = title.trim();
    this.category = category;
    this.content = content.trim();
    this.active = active;
  }

  public void update(String title, KnowledgeCategory category, String content, boolean active) {
    this.title = title.trim();
    this.category = category;
    this.content = content.trim();
    this.active = active;
  }

  public void setEmbedding(String embedding) {
    this.embedding = embedding;
  }

  public String getTitle() {
    return title;
  }

  public KnowledgeCategory getCategory() {
    return category;
  }

  public String getContent() {
    return content;
  }

  public String getEmbedding() {
    return embedding;
  }

  public boolean isActive() {
    return active;
  }
}
