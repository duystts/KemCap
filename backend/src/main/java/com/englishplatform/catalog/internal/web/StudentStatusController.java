package com.englishplatform.catalog.internal.web;

import com.englishplatform.catalog.internal.enrollment.EnrollmentRepository;
import com.englishplatform.shared.security.CurrentUser;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code GET /api/v1/me/student-status} (002 FR-S05, R-01): học viên tiềm năng là học viên chưa có
 * ghi danh nào từng được kích hoạt. Catalog tính vì identity không được gọi catalog (tránh vòng).
 */
@RestController
class StudentStatusController {

  private final EnrollmentRepository enrollments;

  StudentStatusController(EnrollmentRepository enrollments) {
    this.enrollments = enrollments;
  }

  /** {@code pendingSelfEnrollmentId}: ghi danh tự đăng ký đang chờ thanh toán; U7 điền. */
  record StudentStatus(boolean prospect, UUID pendingSelfEnrollmentId) {}

  @GetMapping("/api/v1/me/student-status")
  @PreAuthorize("hasRole('STUDENT')")
  @Transactional(readOnly = true)
  StudentStatus status() {
    UUID studentId = CurrentUser.require().id();
    return new StudentStatus(
        !enrollments.existsByStudentIdAndActivatedAtIsNotNull(studentId), null);
  }
}
