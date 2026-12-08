package com.englishplatform.learning.internal.test.authoring;

import com.englishplatform.shared.security.CurrentUser;
import java.util.UUID;

/**
 * Điểm mở rộng của {@link MediaAccessPolicy}: U5 thêm "người có lượt làm trên phiên bản dùng
 * asset", U8 thêm "người được giao bài". Mỗi bean trả {@code true} khi cho phép.
 */
public interface MediaReadGrant {

  boolean canRead(UUID assetId, CurrentUser caller);
}
