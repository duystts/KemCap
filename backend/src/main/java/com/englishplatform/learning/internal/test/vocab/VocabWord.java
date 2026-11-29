package com.englishplatform.learning.internal.test.vocab;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Dữ liệu tham chiếu chỉ đọc (data-model "Bổ sung 2026-11-25"): từ viết thường → mức CEFR-J. */
@Entity
@Table(name = "vocab_word")
public class VocabWord {

  @Id
  @Column(nullable = false, length = 64)
  private String word;

  @Column(nullable = false, length = 2)
  private String cefr;

  @Column(nullable = false, length = 20)
  private String source;

  protected VocabWord() {}

  public String getWord() {
    return word;
  }

  public String getCefr() {
    return cefr;
  }

  public String getSource() {
    return source;
  }
}
