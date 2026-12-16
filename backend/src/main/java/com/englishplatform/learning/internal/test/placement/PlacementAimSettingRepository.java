package com.englishplatform.learning.internal.test.placement;

import com.englishplatform.learning.internal.proficiency.LearningGoal;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlacementAimSettingRepository
    extends JpaRepository<PlacementAimSetting, LearningGoal.Type> {

  List<PlacementAimSetting> findAllByOrderByGoalTypeAsc();

  boolean existsByTestId(UUID testId);
}
