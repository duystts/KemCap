package com.englishplatform.catalog.internal.web;

import com.englishplatform.catalog.internal.course.CourseService;
import com.englishplatform.catalog.internal.enrollment.Enrollment;
import com.englishplatform.catalog.internal.enrollment.EnrollmentRepository;
import com.englishplatform.catalog.internal.enrollment.SelfEnrollmentService;
import com.englishplatform.shared.security.CurrentUser;
import java.util.List;
import java.util.Optional;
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
  private final SelfEnrollmentService selfEnrollments;
  private final CourseService courseService;

  StudentStatusController(
      EnrollmentRepository enrollments,
      SelfEnrollmentService selfEnrollments,
      CourseService courseService) {
    this.enrollments = enrollments;
    this.selfEnrollments = selfEnrollments;
    this.courseService = courseService;
  }

  /**
   * {@code pendingSelfEnrollmentId}: ghi danh tự đăng ký đang chờ thanh toán (FR-S22), hoặc null.
   * {@code pendingPackageName}: tên gói của ghi danh đó (vẫn có khi gói đã thôi mở bán, review U7
   * F11), hoặc null.
   */
  record StudentStatus(boolean prospect, UUID pendingSelfEnrollmentId, String pendingPackageName) {}

  /**
   * Cờ cho danh sách học viên của giáo vụ (002 T244, FR-S06): chỉ gồm học viên từng có ghi danh
   * được kích hoạt ({@code prospect = false}); học viên không có trong danh sách là học viên tiềm
   * năng. {@code learning}: đang có ghi danh {@code ACTIVE}.
   */
  record StudentEnrollmentFlags(UUID studentId, boolean prospect, boolean learning) {}

  @GetMapping("/api/v1/students/enrollment-flags")
  @PreAuthorize("hasRole('ADMIN')")
  @Transactional(readOnly = true)
  List<StudentEnrollmentFlags> enrollmentFlags() {
    return enrollments.findActivatedStudentFlags().stream()
        .map(f -> new StudentEnrollmentFlags(f.getStudentId(), false, f.getLearning() == 1))
        .toList();
  }

  @GetMapping("/api/v1/me/student-status")
  @PreAuthorize("hasRole('STUDENT')")
  @Transactional(readOnly = true)
  StudentStatus status() {
    UUID studentId = CurrentUser.require().id();
    Optional<Enrollment> pending = selfEnrollments.pendingOf(studentId);
    return new StudentStatus(
        !enrollments.existsByStudentIdAndActivatedAtIsNotNull(studentId),
        pending.map(Enrollment::getId).orElse(null),
        pending.map(e -> courseService.pkg(e.getPackageId()).getName()).orElse(null));
  }
}
