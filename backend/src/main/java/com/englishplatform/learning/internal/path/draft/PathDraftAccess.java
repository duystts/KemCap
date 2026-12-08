package com.englishplatform.learning.internal.path.draft;

import com.englishplatform.catalog.EnrollmentApi;
import com.englishplatform.identity.Role;
import com.englishplatform.identity.UserDirectory;
import com.englishplatform.shared.security.CurrentUser;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Quyền trên bản nháp lộ trình (003 R-07, FR-P10): giáo vụ mọi học viên; giáo viên khi đang phụ
 * trách ({@link EnrollmentApi#isAssigned}, tính lại mỗi request nên đổi giáo viên có hiệu lực
 * ngay). Mọi người khác — kể cả học viên chính chủ — nhận 404 để không lộ sự tồn tại của bản nháp
 * (OQ-8). Không dùng {@code StudentAccessGuard} vì guard đó cho học viên đọc và trả 403 khi ghi.
 */
@Component
public class PathDraftAccess {

  private final EnrollmentApi enrollmentApi;
  private final UserDirectory userDirectory;

  PathDraftAccess(EnrollmentApi enrollmentApi, UserDirectory userDirectory) {
    this.enrollmentApi = enrollmentApi;
    this.userDirectory = userDirectory;
  }

  public void require(CurrentUser actor, UUID studentId) {
    boolean allowed =
        actor.hasRole(Role.ADMIN.name())
            || (actor.hasRole(Role.TEACHER.name())
                && enrollmentApi.isAssigned(actor.id(), studentId));
    if (!allowed || !isStudent(studentId)) {
      throw new BusinessException(ErrorCode.NOT_FOUND);
    }
  }

  /** Như {@link #require} và học viên chưa bị ẩn danh hóa (409 {@code ANONYMIZED}). */
  public void requireWrite(CurrentUser actor, UUID studentId) {
    require(actor, studentId);
    userDirectory.requireNotAnonymized(studentId);
  }

  private boolean isStudent(UUID studentId) {
    return userDirectory.find(studentId).filter(u -> u.role() == Role.STUDENT).isPresent();
  }
}
