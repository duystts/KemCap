package com.englishplatform.learning.internal.test.delivery;

import com.englishplatform.learning.internal.test.authoring.MediaReadGrant;
import com.englishplatform.shared.security.CurrentUser;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Người có lượt làm trên phiên bản có nhóm dùng tệp âm thanh được tải tệp đó (NFR-SEC-09, T128).
 */
@Component
class AttemptMediaGrant implements MediaReadGrant {

  @PersistenceContext private EntityManager em;

  @Override
  public boolean canRead(UUID assetId, CurrentUser caller) {
    Long count =
        em.createQuery(
                """
                select count(a) from TestAttempt a, TestGroup g
                where g.version.id = a.versionId
                  and g.audioAssetId = :assetId
                  and a.studentId = :caller
                """,
                Long.class)
            .setParameter("assetId", assetId)
            .setParameter("caller", caller.id())
            .getSingleResult();
    return count > 0;
  }
}
