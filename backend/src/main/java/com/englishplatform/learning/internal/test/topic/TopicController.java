package com.englishplatform.learning.internal.test.topic;

import com.englishplatform.learning.internal.test.topic.TopicService.TopicView;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Danh mục chủ đề câu hỏi (contracts "Bổ sung 2026-11-25", FR-S29): giáo vụ và giáo viên đọc (để
 * chọn trong trình soạn), chỉ giáo vụ thêm/sửa/ngừng dùng. Không có xóa.
 */
@RestController
@RequestMapping("/api/v1/test-topics")
@PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
class TopicController {

  private final TopicService service;

  TopicController(TopicService service) {
    this.service = service;
  }

  record CreateRequest(String name) {}

  record UpdateRequest(String name, Boolean active) {}

  @GetMapping
  List<TopicView> list(@RequestParam(required = false) Boolean active) {
    return service.list(active);
  }

  @PostMapping
  @PreAuthorize("hasRole('ADMIN')")
  ResponseEntity<TopicView> create(@RequestBody CreateRequest r) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(service.create(r == null ? null : r.name()));
  }

  @PatchMapping("/{id}")
  @PreAuthorize("hasRole('ADMIN')")
  TopicView update(@PathVariable UUID id, @RequestBody UpdateRequest r) {
    return service.update(id, r == null ? null : r.name(), r == null ? null : r.active());
  }
}
