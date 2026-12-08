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

/** Nhóm câu theo thứ tự trong phiên bản: câu đứng riêng, nhóm nghe hoặc nhóm đọc (FR-S09). */
@Entity
@Table(name = "test_group")
public class TestGroup extends BaseEntity {

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "version_id", nullable = false, updatable = false)
  private TestVersion version;

  @Column(nullable = false)
  private int position;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private GroupKind kind;

  private String passage;

  @Column(name = "audio_asset_id")
  private UUID audioAssetId;

  @Column(name = "max_plays")
  private Integer maxPlays;

  @OneToMany(mappedBy = "group", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("position")
  private Set<TestQuestion> questions = new LinkedHashSet<>();

  protected TestGroup() {}

  TestGroup(
      TestVersion version,
      int position,
      GroupKind kind,
      String passage,
      UUID audioAssetId,
      Integer maxPlays) {
    this.version = version;
    this.position = position;
    this.kind = kind;
    this.passage = passage;
    this.audioAssetId = audioAssetId;
    this.maxPlays = maxPlays;
  }

  public TestQuestion addQuestion(
      QuestionType type,
      String prompt,
      Skill skill,
      BigDecimal points,
      String explanation,
      String rubric,
      Integer wordLimit) {
    version.requireDraft();
    TestQuestion q =
        new TestQuestion(
            this,
            questions.size(),
            type,
            prompt == null ? "" : prompt,
            skill,
            points,
            explanation,
            rubric,
            wordLimit);
    questions.add(q);
    return q;
  }

  TestVersion getVersion() {
    return version;
  }

  public int getPosition() {
    return position;
  }

  public GroupKind getKind() {
    return kind;
  }

  public String getPassage() {
    return passage;
  }

  public UUID getAudioAssetId() {
    return audioAssetId;
  }

  public Integer getMaxPlays() {
    return maxPlays;
  }

  public List<TestQuestion> getQuestions() {
    return questions.stream().sorted(Comparator.comparingInt(TestQuestion::getPosition)).toList();
  }
}
