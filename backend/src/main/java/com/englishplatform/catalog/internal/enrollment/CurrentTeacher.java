package com.englishplatform.catalog.internal.enrollment;

import com.englishplatform.identity.UserDirectory;
import com.englishplatform.identity.UserStatus;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Giáo viên hiện tại của học viên (FR-S32, R-22) dùng chung cho giáo vụ tạo ghi danh, học viên tự
 * đăng ký và đổi giáo viên theo học viên. Giáo viên đã ngừng ({@code INACTIVE}) không còn là "giáo
 * viên hiện tại": ghi danh mới để trống giáo viên cho giáo vụ phân công, phân công sau đó là lần
 * đầu (không cần lý do) — review U7 F2.
 */
@Component
class CurrentTeacher {

  private final UserDirectory userDirectory;

  CurrentTeacher(UserDirectory userDirectory) {
    this.userDirectory = userDirectory;
  }

  /** Giáo viên {@code ACTIVE} đầu tiên trên các ghi danh chưa hủy; null nếu không có. */
  UUID of(List<Enrollment> notCancelled) {
    return notCancelled.stream()
        .map(Enrollment::getTeacherId)
        .filter(Objects::nonNull)
        .distinct()
        .filter(this::isActive)
        .findFirst()
        .orElse(null);
  }

  /** Giáo viên còn {@code ACTIVE} (null → false). */
  boolean isActive(UUID teacherId) {
    return teacherId != null
        && userDirectory.find(teacherId).filter(u -> u.status() == UserStatus.ACTIVE).isPresent();
  }
}
