package com.englishplatform.learning.internal.test.authoring;

import com.englishplatform.shared.persistence.BaseEntity;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

/**
 * Bài kiểm tra (FR-S07, FR-S08). Nội dung nằm ở {@link TestVersion}: {@code currentVersionId} là
 * bản đã xuất bản mới nhất, {@code draftVersionId} là bản nháp đang soạn (R-13).
 */
@Entity
@Table(name = "test")
public class Test extends BaseEntity {

  @Column(nullable = false, length = 200)
  private String title;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, updatable = false)
  private TestPurpose purpose;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, updatable = false)
  private TestScope scope;

  @Column(name = "owner_id", nullable = false, updatable = false)
  private UUID ownerId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private TestStatus status;

  @Column(name = "current_version_id")
  private UUID currentVersionId;

  @Column(name = "draft_version_id")
  private UUID draftVersionId;

  @Version private long version;

  protected Test() {}

  public Test(String title, TestPurpose purpose, TestScope scope, UUID ownerId) {
    this.title = title;
    this.purpose = purpose;
    this.scope = scope;
    this.ownerId = ownerId;
    this.status = TestStatus.DRAFT;
  }

  /** Gắn bản nháp (mới tạo hoặc sao chép từ bản hiện hành). */
  public void attachDraft(TestVersion draft) {
    draft.requireDraft();
    this.draftVersionId = draft.getId();
  }

  /**
   * Xuất bản bản nháp: số phiên bản = phiên bản hiện hành + 1 (hoặc 1), đóng băng nội dung, bỏ con
   * trỏ nháp (FR-S14, M-7).
   */
  public void publish(TestVersion draft, TestVersion current, Instant now) {
    if (!draft.getId().equals(draftVersionId)) {
      throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION);
    }
    draft.publish(current == null ? 1 : current.getNumber() + 1, now);
    this.currentVersionId = draft.getId();
    this.draftVersionId = null;
    this.status = TestStatus.PUBLISHED;
  }

  /** Gỡ xuất bản: chỉ từ {@code PUBLISHED}; kiểm "đang là test công khai" ở service (M-8). */
  public void unpublish() {
    if (status != TestStatus.PUBLISHED) {
      throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION);
    }
    this.status = TestStatus.UNPUBLISHED;
  }

  /** Đã từng xuất bản thì không xóa được (NFR-PRIV-06). */
  public boolean wasEverPublished() {
    return currentVersionId != null;
  }

  /** Đổi tên bài (T246); tên đã kiểm ở service. */
  public void rename(String title) {
    this.title = title;
  }

  public String getTitle() {
    return title;
  }

  public TestPurpose getPurpose() {
    return purpose;
  }

  public TestScope getScope() {
    return scope;
  }

  public UUID getOwnerId() {
    return ownerId;
  }

  public TestStatus getStatus() {
    return status;
  }

  public UUID getCurrentVersionId() {
    return currentVersionId;
  }

  public UUID getDraftVersionId() {
    return draftVersionId;
  }
}
