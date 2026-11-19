package com.englishplatform.learning.internal.test.placement;

import jakarta.persistence.LockModeType;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface PlacementSettingRepository extends JpaRepository<PlacementSetting, UUID> {

  /** Dòng duy nhất do migration tạo sẵn. */
  @Query("select p from PlacementSetting p")
  PlacementSetting findSingleton();

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from PlacementSetting p")
  PlacementSetting findSingletonForUpdate();
}
