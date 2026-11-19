package com.englishplatform.learning.internal.test.authoring;

import com.englishplatform.identity.Role;
import com.englishplatform.shared.security.CurrentUser;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Ai được tải tệp âm thanh (NFR-SEC-09): người tải lên, giáo vụ, người soạn một bài có phiên bản
 * dùng asset; cộng các {@link MediaReadGrant} do unit sau đăng ký (lượt làm U5, lần giao U8).
 */
@Component
public class MediaAccessPolicy {

  private final AudioAssetRepository assets;
  private final TestVersionRepository versions;
  private final ObjectProvider<MediaReadGrant> grants;

  MediaAccessPolicy(
      AudioAssetRepository assets,
      TestVersionRepository versions,
      ObjectProvider<MediaReadGrant> grants) {
    this.assets = assets;
    this.versions = versions;
    this.grants = grants;
  }

  public boolean canRead(UUID assetId, CurrentUser caller) {
    AudioAsset asset = assets.findById(assetId).orElse(null);
    if (asset == null) {
      return false;
    }
    return caller.hasRole(Role.ADMIN.name())
        || asset.getOwnerId().equals(caller.id())
        || versions.isUsedByTestOf(assetId, caller.id())
        || grants.orderedStream().anyMatch(g -> g.canRead(assetId, caller));
  }
}
