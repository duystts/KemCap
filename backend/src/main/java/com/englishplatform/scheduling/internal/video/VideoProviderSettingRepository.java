package com.englishplatform.scheduling.internal.video;

import jakarta.persistence.LockModeType;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface VideoProviderSettingRepository extends JpaRepository<VideoProviderSetting, UUID> {

  @Query("SELECT s FROM VideoProviderSetting s WHERE s.singleton = true")
  VideoProviderSetting findSingleton();

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT s FROM VideoProviderSetting s WHERE s.singleton = true")
  VideoProviderSetting findSingletonForUpdate();
}
