package com.englishplatform.learning.internal.test.authoring;

import com.englishplatform.shared.persistence.BaseEntity;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Một phiên bản nội dung của bài (R-13). {@code publishedAt == null} là bản nháp; đã xuất bản thì
 * mọi thao tác ghi ném {@code TEST_NOT_EDITABLE} (NFR-REL-06). Sửa bài đã xuất bản = {@link
 * #deepCopyAsDraft()}.
 */
@Entity
@Table(name = "test_version")
public class TestVersion extends BaseEntity {

  public static final int[] DEFAULT_CEFR_BANDS = {20, 40, 60, 75, 90};

  @Column(name = "test_id", nullable = false, updatable = false)
  private UUID testId;

  @Column(nullable = false)
  private int number;

  private String description;

  @Column(name = "duration_minutes")
  private Integer durationMinutes;

  @JdbcTypeCode(SqlTypes.ARRAY)
  @Column(name = "cefr_bands", nullable = false)
  private int[] cefrBands = DEFAULT_CEFR_BANDS.clone();

  @Column(name = "shuffle_options", nullable = false)
  private boolean shuffleOptions;

  @Column(name = "published_at")
  private Instant publishedAt;

  @OneToMany(mappedBy = "version", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("position")
  private Set<TestGroup> groups = new LinkedHashSet<>();

  @Version private long version;

  protected TestVersion() {}

  public TestVersion(UUID testId, int number) {
    this.testId = testId;
    this.number = number;
  }

  public boolean isDraft() {
    return publishedAt == null;
  }

  /** Mọi thao tác ghi nội dung đi qua đây (NFR-REL-06). */
  public void requireDraft() {
    if (!isDraft()) {
      throw new BusinessException(ErrorCode.TEST_NOT_EDITABLE);
    }
  }

  public void setContent(
      String description, Integer durationMinutes, int[] cefrBands, boolean shuffleOptions) {
    requireDraft();
    this.description = description;
    this.durationMinutes = durationMinutes;
    this.cefrBands = cefrBands == null ? DEFAULT_CEFR_BANDS.clone() : cefrBands.clone();
    this.shuffleOptions = shuffleOptions;
  }

  public TestGroup addGroup(GroupKind kind, String passage, UUID audioAssetId, Integer maxPlays) {
    requireDraft();
    TestGroup group = new TestGroup(this, groups.size(), kind, passage, audioAssetId, maxPlays);
    groups.add(group);
    return group;
  }

  /** Xóa toàn bộ cây để lưu lại cả bản nháp (PUT draft thay toàn bộ cây). */
  public void clearGroups() {
    requireDraft();
    groups.clear();
  }

  void publish(int number, Instant now) {
    requireDraft();
    this.number = number;
    this.publishedAt = now;
  }

  /** Bản nháp mới của cùng bài từ phiên bản này; dùng chung âm thanh (R-13). */
  public TestVersion deepCopyAsDraft() {
    return copyTo(testId, number + 1);
  }

  /**
   * Sao chép sâu sang bài khác (nhân bản bài, M-15) hoặc cùng bài; luôn là bản nháp. Nhãn chẩn đoán
   * (mức, loại kiến thức, chủ đề) đi theo câu (FR-S29).
   */
  public TestVersion copyTo(UUID targetTestId, int targetNumber) {
    TestVersion copy = new TestVersion(targetTestId, targetNumber);
    copy.description = description;
    copy.durationMinutes = durationMinutes;
    copy.cefrBands = cefrBands.clone();
    copy.shuffleOptions = shuffleOptions;
    for (TestGroup g : getGroups()) {
      TestGroup cg =
          copy.addGroup(g.getKind(), g.getPassage(), g.getAudioAssetId(), g.getMaxPlays());
      for (TestQuestion q : g.getQuestions()) {
        TestQuestion cq =
            cg.addQuestion(
                q.getType(),
                q.getPrompt(),
                q.getSkill(),
                q.getPoints(),
                q.getExplanation(),
                q.getRubric(),
                q.getWordLimit());
        cq.setLabels(q.getLevel(), q.getKnowledge(), q.getTopicIds());
        for (TestOption o : q.getOptions()) {
          cq.addOption(o.getText(), o.isCorrect());
        }
      }
    }
    return copy;
  }

  /** Tất cả câu theo thứ tự đề. */
  public List<TestQuestion> allQuestions() {
    return getGroups().stream().flatMap(g -> g.getQuestions().stream()).toList();
  }

  public UUID getTestId() {
    return testId;
  }

  public int getNumber() {
    return number;
  }

  public String getDescription() {
    return description;
  }

  public Integer getDurationMinutes() {
    return durationMinutes;
  }

  public int[] getCefrBands() {
    return cefrBands.clone();
  }

  public boolean isShuffleOptions() {
    return shuffleOptions;
  }

  public Instant getPublishedAt() {
    return publishedAt;
  }

  public List<TestGroup> getGroups() {
    return groups.stream().sorted(Comparator.comparingInt(TestGroup::getPosition)).toList();
  }
}
