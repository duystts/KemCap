package com.englishplatform.learning.internal.test.topic;

import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Danh mục chủ đề (FR-S29, S-US2.16). Ghi chỉ giáo vụ (kiểm ở controller); không có xóa vì chủ đề
 * đã gán phải giữ trên câu cũ. Chủ đề ngừng dùng không hiện để chọn mới, câu đang gắn thì xuất bản
 * bị chặn bằng {@code TOPIC_INACTIVE}.
 */
@Service
public class TopicService {

  private final TestTopicRepository topics;

  TopicService(TestTopicRepository topics) {
    this.topics = topics;
  }

  public record TopicView(UUID id, String name, boolean active) {
    static TopicView of(TestTopic t) {
      return new TopicView(t.getId(), t.getName(), t.isActive());
    }
  }

  @Transactional(readOnly = true)
  public List<TopicView> list(Boolean active) {
    return topics.search(active).stream().map(TopicView::of).toList();
  }

  @Transactional
  public TopicView create(String name) {
    String clean = requireName(name);
    if (topics.findByNameIgnoreCase(clean).isPresent()) {
      throw nameTaken();
    }
    return TopicView.of(saveUnique(new TestTopic(clean)));
  }

  /** Đổi tên và/hoặc bật tắt; trường {@code null} giữ nguyên. */
  @Transactional
  public TopicView update(UUID id, String name, Boolean active) {
    TestTopic topic =
        topics.findById(id).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
    if (name != null) {
      String clean = requireName(name);
      topics
          .findByNameIgnoreCase(clean)
          .filter(other -> !other.getId().equals(id))
          .ifPresent(
              other -> {
                throw nameTaken();
              });
      topic.rename(clean);
    }
    if (active != null) {
      topic.setActive(active);
    }
    return TopicView.of(saveUnique(topic));
  }

  /**
   * Tìm hoặc tạo chủ đề theo tên (không phân biệt hoa thường); dùng cho seed demo, không đổi trạng
   * thái chủ đề đã có.
   */
  @Transactional
  public UUID ensure(String name) {
    String clean = requireName(name);
    return topics
        .findByNameIgnoreCase(clean)
        .map(TestTopic::getId)
        .orElseGet(() -> saveUnique(new TestTopic(clean)).getId());
  }

  /** Các id trong {@code ids} không có trong danh mục. */
  @Transactional(readOnly = true)
  public Set<UUID> unknownAmong(Collection<UUID> ids) {
    if (ids.isEmpty()) {
      return Set.of();
    }
    Set<UUID> missing = new HashSet<>(ids);
    topics.findExistingIds(Set.copyOf(ids)).forEach(missing::remove);
    return missing;
  }

  /** Các id trong {@code ids} đang ở trạng thái ngừng dùng. */
  @Transactional(readOnly = true)
  public Set<UUID> inactiveAmong(Collection<UUID> ids) {
    if (ids.isEmpty()) {
      return Set.of();
    }
    return Set.copyOf(topics.findInactiveIds(Set.copyOf(ids)));
  }

  private TestTopic saveUnique(TestTopic topic) {
    try {
      return topics.saveAndFlush(topic);
    } catch (DataIntegrityViolationException e) {
      // hai request cùng tên chạy song song: unique lower(name) chặn ở DB
      throw nameTaken();
    }
  }

  private static String requireName(String name) {
    String clean = name == null ? "" : name.strip();
    if (clean.isEmpty()) {
      throw BusinessException.validation("name", "Chưa nhập tên chủ đề");
    }
    if (clean.length() > TestTopic.MAX_NAME) {
      throw BusinessException.validation(
          "name", "Tên chủ đề tối đa " + TestTopic.MAX_NAME + " ký tự");
    }
    return clean;
  }

  private static BusinessException nameTaken() {
    return new BusinessException(ErrorCode.TOPIC_NAME_TAKEN);
  }
}
