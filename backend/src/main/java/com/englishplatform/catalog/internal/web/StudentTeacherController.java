package com.englishplatform.catalog.internal.web;

import com.englishplatform.catalog.internal.enrollment.EnrollmentService;
import com.englishplatform.catalog.internal.enrollment.EnrollmentService.StudentTeacherChange;
import com.englishplatform.catalog.internal.web.EnrollmentController.EnrollmentDto;
import com.englishplatform.shared.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code PUT /api/v1/students/{id}/teacher} — đổi giáo viên phụ trách theo học viên (FR-S32, FR-006
 * sửa 2026-11-25, R-22). Lý do bắt buộc khi học viên đã có giáo viên (kiểm ở service).
 */
@RestController
class StudentTeacherController {

  private final EnrollmentService service;

  StudentTeacherController(EnrollmentService service) {
    this.service = service;
  }

  record ChangeStudentTeacherRequest(@NotNull UUID teacherId, @Size(max = 2000) String reason) {}

  record StudentTeacherDto(UUID studentId, UUID teacherId, List<EnrollmentDto> enrollments) {
    static StudentTeacherDto of(StudentTeacherChange change, CurrentUser viewer) {
      return new StudentTeacherDto(
          change.studentId(),
          change.teacherId(),
          change.enrollments().stream().map(e -> EnrollmentDto.of(e, viewer)).toList());
    }
  }

  @PutMapping("/api/v1/students/{id}/teacher")
  @PreAuthorize("hasRole('ADMIN')")
  StudentTeacherDto change(
      @PathVariable UUID id, @Valid @RequestBody ChangeStudentTeacherRequest r) {
    CurrentUser user = CurrentUser.require();
    return StudentTeacherDto.of(
        service.changeTeacherForStudent(id, r.teacherId(), r.reason(), user.id()), user);
  }
}
