package com.englishplatform.learning.internal.test.web;

import com.englishplatform.learning.internal.test.delivery.AttemptSource;
import com.englishplatform.learning.internal.test.delivery.AttemptStatus;
import com.englishplatform.learning.internal.test.grading.GradingService;
import com.englishplatform.learning.internal.test.grading.GradingView;
import com.englishplatform.shared.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Chấm tự luận và giao chấm (contracts/rest-api.md "learning — chấm", R-16). */
@RestController
class GradingController {

  private final GradingService service;

  GradingController(GradingService service) {
    this.service = service;
  }

  record GraderRequest(UUID teacherId) {}

  record GradeRequest(@NotNull BigDecimal points, @Size(max = 5000) String comment) {}

  @GetMapping("/api/v1/grading/attempts")
  @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
  List<GradingView.Item> queue(
      @RequestParam(required = false) AttemptStatus status,
      @RequestParam(required = false) AttemptSource source) {
    return service.queue(status, source, CurrentUser.require());
  }

  @PutMapping("/api/v1/attempts/{id}/grader")
  @PreAuthorize("hasRole('ADMIN')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void assignGrader(@PathVariable UUID id, @RequestBody GraderRequest r) {
    service.assignGrader(id, r == null ? null : r.teacherId(), CurrentUser.require());
  }

  /** Trả lượt làm sau khi chấm (điểm, trạng thái mới). */
  @PutMapping("/api/v1/attempts/{id}/answers/{questionId}/grade")
  @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
  GradingView grade(
      @PathVariable UUID id, @PathVariable UUID questionId, @Valid @RequestBody GradeRequest r) {
    CurrentUser caller = CurrentUser.require();
    service.grade(id, questionId, r.points(), r.comment(), caller);
    return service.view(id, caller);
  }
}
