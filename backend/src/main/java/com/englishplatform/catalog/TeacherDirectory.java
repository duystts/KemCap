package com.englishplatform.catalog;

import java.util.Optional;
import java.util.UUID;

/**
 * Public API đọc thông tin hồ sơ giáo viên cho module khác (events-and-ports.md, bổ sung
 * 2026-11-25). Scheduling dùng {@link #meetingUrl} cho adapter phòng học {@code external-link}.
 */
public interface TeacherDirectory {

  /** Link phòng họp ngoài ({@code https://}) giáo viên đã nhập; rỗng nếu chưa có. */
  Optional<String> meetingUrl(UUID teacherId);
}
