package com.englishplatform.learning.internal.test.authoring;

import com.englishplatform.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Lựa chọn của câu trắc nghiệm; {@code correct} chỉ người soạn thấy (NFR-SEC-03). */
@Entity
@Table(name = "test_option")
public class TestOption extends BaseEntity {

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "question_id", nullable = false, updatable = false)
  private TestQuestion question;

  @Column(nullable = false)
  private int position;

  @Column(nullable = false)
  private String text;

  @Column(nullable = false)
  private boolean correct;

  protected TestOption() {}

  TestOption(TestQuestion question, int position, String text, boolean correct) {
    this.question = question;
    this.position = position;
    this.text = text;
    this.correct = correct;
  }

  public int getPosition() {
    return position;
  }

  public String getText() {
    return text;
  }

  public boolean isCorrect() {
    return correct;
  }
}
