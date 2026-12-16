package com.englishplatform.learning.internal.test.web;

import com.englishplatform.learning.internal.proficiency.LearningGoal;
import com.englishplatform.learning.internal.test.delivery.AttemptView;
import com.englishplatform.learning.internal.test.delivery.SelfAssessedLevel;
import com.englishplatform.learning.internal.test.placement.PlacementService;
import com.englishplatform.shared.security.CurrentUser;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Test đầu vào công khai cho học viên (kể cả tiềm năng) và cho làm lại sớm (FR-S15). */
@RestController
class PlacementController {

  private final PlacementService service;

  PlacementController(PlacementService service) {
    this.service = service;
  }

  @GetMapping("/api/v1/placement")
  @PreAuthorize("hasRole('STUDENT')")
  PlacementService.Info info(
      @RequestParam(required = false) LearningGoal.Type goalType,
      @RequestParam(required = false) SelfAssessedLevel selfLevel) {
    return service.info(CurrentUser.require(), goalType, selfLevel);
  }

  /** 201 khi tạo lượt mới, 200 khi trả lại lượt đang mở. */
  @PostMapping("/api/v1/placement/attempts")
  @PreAuthorize("hasRole('STUDENT')")
  ResponseEntity<AttemptView> start(
      @RequestBody(required = false) PlacementService.StartRequest request) {
    PlacementService.Started started = service.start(CurrentUser.require(), request);
    return ResponseEntity.status(started.created() ? HttpStatus.CREATED : HttpStatus.OK)
        .body(started.attempt());
  }

  @PostMapping("/api/v1/students/{id}/placement-retake")
  @PreAuthorize("hasRole('ADMIN')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void grantRetake(@PathVariable UUID id) {
    service.grantRetake(id, CurrentUser.require());
  }
}
