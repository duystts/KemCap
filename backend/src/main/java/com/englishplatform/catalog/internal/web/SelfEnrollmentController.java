package com.englishplatform.catalog.internal.web;

import com.englishplatform.catalog.internal.enrollment.SelfEnrollmentService;
import com.englishplatform.catalog.internal.web.EnrollmentController.EnrollmentDto;
import com.englishplatform.shared.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code /api/v1/me/enrollments} — học viên (kể cả học viên tiềm năng) tự đăng ký gói mở bán và tự
 * hủy ghi danh tự đăng ký chưa thanh toán (002 FR-S22, FR-S23).
 */
@RestController
@RequestMapping("/api/v1/me/enrollments")
@PreAuthorize("hasRole('STUDENT')")
class SelfEnrollmentController {

  private final SelfEnrollmentService service;

  SelfEnrollmentController(SelfEnrollmentService service) {
    this.service = service;
  }

  record SelfEnrollRequest(@NotNull UUID packageId, Integer months) {}

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  EnrollmentDto create(@Valid @RequestBody SelfEnrollRequest r) {
    CurrentUser user = CurrentUser.require();
    return EnrollmentDto.of(service.create(user.id(), r.packageId(), r.months()), user);
  }

  @PostMapping("/{id}/cancel")
  EnrollmentDto cancel(@PathVariable UUID id) {
    CurrentUser user = CurrentUser.require();
    return EnrollmentDto.of(service.cancel(user.id(), id), user);
  }
}
