package com.englishplatform.learning.internal.test.authoring;

import com.englishplatform.shared.persistence.BaseEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Câu hỏi (FR-S09). Ở bản nháp {@code skill}/{@code points} có thể trống; {@link TestValidator}
 * chặn lúc xuất bản. {@code explanation}, {@code rubric} và {@code correct} của lựa chọn không bao
 * giờ đi vào đề cho người làm (NFR-SEC-03).
 */
@Entity
@Table(name = "test_question")
public class TestQuestion extends BaseEntity {

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "group_id", nullable = false, updatable = false)
  private TestGroup group;

  @Column(nullable = false)
  private int position;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private QuestionType type;

  @Column(nullable = false)
  private String prompt;

  @Enumerated(EnumType.STRING)
  private Skill skill;

  @Column(precision = 6, scale = 2)
  private BigDecimal points;

  private String explanation;

  private String rubric;

  @Column(name = "word_limit")
  private Integer wordLimit;

  @OneToMany(mappedBy = "question", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("position")
  private Set<TestOption> options = new LinkedHashSet<>();

  protected TestQuestion() {}

  TestQuestion(
      TestGroup group,
      int position,
      QuestionType type,
      String prompt,
      Skill skill,
      BigDecimal points,
      String explanation,
      String rubric,
      Integer wordLimit) {
    this.group = group;
    this.position = position;
    this.type = type;
    this.prompt = prompt;
    this.skill = skill;
    this.points = points;
    this.explanation = explanation;
    this.rubric = rubric;
    this.wordLimit = wordLimit;
  }

  public TestOption addOption(String text, boolean correct) {
    group.getVersion().requireDraft();
    TestOption option = new TestOption(this, options.size(), text == null ? "" : text, correct);
    options.add(option);
    return option;
  }

  /** Id các lựa chọn đúng (cho chấm điểm). */
  public Set<UUID> correctOptionIds() {
    return options.stream()
        .filter(TestOption::isCorrect)
        .map(TestOption::getId)
        .collect(Collectors.toUnmodifiableSet());
  }

  public int getPosition() {
    return position;
  }

  public QuestionType getType() {
    return type;
  }

  public String getPrompt() {
    return prompt;
  }

  public Skill getSkill() {
    return skill;
  }

  public BigDecimal getPoints() {
    return points;
  }

  public String getExplanation() {
    return explanation;
  }

  public String getRubric() {
    return rubric;
  }

  public Integer getWordLimit() {
    return wordLimit;
  }

  public List<TestOption> getOptions() {
    return options.stream().sorted(Comparator.comparingInt(TestOption::getPosition)).toList();
  }
}
