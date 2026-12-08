package com.englishplatform.learning.internal.test.web;

import com.englishplatform.learning.internal.test.assignment.TestAssignmentService;
import com.englishplatform.learning.internal.test.assignment.TestAssignmentService.AssignmentView;
import com.englishplatform.learning.internal.test.delivery.AttemptView;
import com.englishplatform.shared.security.CurrentUser;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Giao bài kiểm tra trong dạy học (contracts/rest-api.md "learning — chấm và giao bài", FR-S25).
 * Giao, xem, hủy: giáo vụ và giáo viên (học viên 403); bắt đầu lượt và danh sách của mình: học
 * viên.
 */
@RestController
class TestAssignmentController {

  private final TestAssignmentService service;

  TestAssignmentController(TestAssignmentService service) {
    this.service = service;
  }

  /** {@code revealAnswers} bỏ trống = không cho xem đáp án. */
  record AssignRequest(UUID testId, UUID studentId, Instant dueAt, Boolean revealAnswers) {}

  @PostMapping("/api/v1/test-assignments")
  @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
  @ResponseStatus(HttpStatus.CREATED)
  AssignmentView assign(@RequestBody AssignRequest r) {
    return service.assign(
        r == null ? null : r.testId(),
        r == null ? null : r.studentId(),
        r == null ? null : r.dueAt(),
        r != null && Boolean.TRUE.equals(r.revealAnswers()),
        CurrentUser.require());
  }

  @GetMapping("/api/v1/test-assignments")
  @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
  List<AssignmentView> list(@RequestParam UUID studentId) {
    return service.list(studentId, CurrentUser.require());
  }

  @DeleteMapping("/api/v1/test-assignments/{id}")
  @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void cancel(@PathVariable UUID id) {
    service.cancel(id, CurrentUser.require());
  }

  /** 201 khi tạo lượt mới, 200 khi trả lại lượt đang mở. */
  @PostMapping("/api/v1/test-assignments/{id}/attempts")
  @PreAuthorize("hasRole('STUDENT')")
  ResponseEntity<AttemptView> start(@PathVariable UUID id) {
    TestAssignmentService.Started started = service.start(id, CurrentUser.require());
    return ResponseEntity.status(started.created() ? HttpStatus.CREATED : HttpStatus.OK)
        .body(started.attempt());
  }

  @GetMapping("/api/v1/me/test-assignments")
  @PreAuthorize("hasRole('STUDENT')")
  List<AssignmentView> mine() {
    return service.mine(CurrentUser.require());
  }
}
