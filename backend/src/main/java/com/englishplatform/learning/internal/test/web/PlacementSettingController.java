package com.englishplatform.learning.internal.test.web;

import com.englishplatform.learning.internal.proficiency.LearningGoal;
import com.englishplatform.learning.internal.test.placement.PlacementSettingService;
import com.englishplatform.shared.security.CurrentUser;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Cài đặt test đầu vào công khai, chỉ giáo vụ (FR-S15, S-US2.14). */
@RestController
@RequestMapping("/api/v1/placement/setting")
@PreAuthorize("hasRole('ADMIN')")
class PlacementSettingController {

  private final PlacementSettingService service;

  PlacementSettingController(PlacementSettingService service) {
    this.service = service;
  }

  record SettingRequest(UUID testId) {}

  @GetMapping
  PlacementSettingService.View get() {
    return service.get();
  }

  @PutMapping
  PlacementSettingService.View set(@RequestBody SettingRequest r) {
    return service.set(r == null ? null : r.testId(), CurrentUser.require().id());
  }

  @PutMapping("/aims/{goalType}")
  PlacementSettingService.View setForAim(
      @PathVariable LearningGoal.Type goalType, @RequestBody(required = false) SettingRequest r) {
    return service.setForAim(goalType, r == null ? null : r.testId(), CurrentUser.require().id());
  }
}
