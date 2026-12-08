package com.englishplatform.learning.internal.test.authoring;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AudioAssetRepository extends JpaRepository<AudioAsset, UUID> {}
