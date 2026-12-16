package com.englishplatform.catalog.internal.enrollment;

import com.englishplatform.catalog.CatalogEvents.EnrollmentCreated;
import com.englishplatform.catalog.CatalogEvents.SelfEnrollmentCancelled;
import com.englishplatform.catalog.CatalogEvents.SelfEnrollmentCreated;
import com.englishplatform.catalog.EnrollmentSource;
import com.englishplatform.catalog.EnrollmentStatus;
import com.englishplatform.catalog.internal.course.CoursePackage;
import com.englishplatform.catalog.internal.course.CourseService;
import com.englishplatform.catalog.internal.profile.StudentProfileRepository;
import com.englishplatform.identity.UserDirectory;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Học viên tự đăng ký gói đang mở bán và tự hủy khi chưa thanh toán (002 FR-S22–S24).
 *
 * <p>Ghi danh mới nhận giáo viên hiện tại của học viên nếu có (FR-S32, T237), ngược lại để trống
 * cho giáo vụ phân công theo học viên ({@code PUT /students/{id}/teacher}). Công nợ tạo cùng
 * transaction qua {@link EnrollmentCreated} như ghi danh do giáo vụ tạo (R-07).
 */
@Service
public class SelfEnrollmentService {

  /** Một gói mở bán kèm tên khóa học (contracts/rest-api.md {@code GET /offerings}). */
  public record Offering(CoursePackage pkg, String courseName) {}

  private final EnrollmentRepository enrollments;
  private final TeacherAssignmentHistoryRepository history;
  private final StudentProfileRepository studentProfiles;
  private final CourseService courseService;
  private final UserDirectory userDirectory;
  private final CurrentTeacher currentTeacher;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  SelfEnrollmentService(
      EnrollmentRepository enrollments,
      TeacherAssignmentHistoryRepository history,
      StudentProfileRepository studentProfiles,
      CourseService courseService,
      UserDirectory userDirectory,
      CurrentTeacher currentTeacher,
      ApplicationEventPublisher events,
      Clock clock) {
    this.enrollments = enrollments;
    this.history = history;
    this.studentProfiles = studentProfiles;
    this.courseService = courseService;
    this.userDirectory = userDirectory;
    this.currentTeacher = currentTeacher;
    this.events = events;
    this.clock = clock;
  }

  /** Gói {@code ACTIVE} đang mở bán của khóa học còn hoạt động (FR-S24). */
  @Transactional(readOnly = true)
  public List<Offering> offerings() {
    List<CoursePackage> offered = courseService.offeredPackages();
    Map<UUID, String> courseNames =
        courseService.courseNames(offered.stream().map(CoursePackage::getCourseId).toList());
    return offered.stream().map(p -> new Offering(p, courseNames.get(p.getCourseId()))).toList();
  }

  /**
   * Tạo ghi danh {@code PENDING_PAYMENT}, nguồn {@code SELF}. Gói không mở bán → 422 {@code
   * PACKAGE_NOT_OPEN}; đã có ghi danh tự đăng ký đang chờ → 409 {@code
   * SELF_ENROLLMENT_PENDING_EXISTS}. Khóa hồ sơ học viên như {@code EnrollmentService} để giáo viên
   * hiện tại đọc được không đổi giữa chừng; unique một phần {@code enrollment_self_pending_uq} là
   * hàng rào cuối cho hai request song song.
   */
  @Transactional
  public Enrollment create(UUID studentId, UUID packageId) {
    return create(studentId, packageId, 1);
  }

  @Transactional
  public Enrollment create(UUID studentId, UUID packageId, Integer months) {
    int effectiveMonths = months == null ? 1 : months;
    userDirectory.requireNotAnonymized(studentId);
    CoursePackage pkg = courseService.requireOfferedPackage(packageId);
    studentProfiles.insertIfMissing(studentId);
    studentProfiles
        .lockById(studentId)
        .orElseThrow(() -> new IllegalStateException("Không khóa được hồ sơ học viên"));
    if (pendingOf(studentId).isPresent()) {
      throw new BusinessException(ErrorCode.SELF_ENROLLMENT_PENDING_EXISTS);
    }
    // giáo viên cũ đã ngừng → để trống cho giáo vụ phân công (review U7 F2)
    UUID teacherId =
        currentTeacher.of(
            enrollments.findByStudentIdAndStatusNotOrderByCreatedAt(
                studentId, EnrollmentStatus.CANCELLED));
    Enrollment enrollment;
    try {
      enrollment =
          enrollments.saveAndFlush(
              Enrollment.selfEnroll(studentId, pkg, teacherId, effectiveMonths));
    } catch (DataIntegrityViolationException e) {
      throw new BusinessException(ErrorCode.SELF_ENROLLMENT_PENDING_EXISTS);
    }
    if (teacherId != null) {
      history.save(
          new TeacherAssignmentHistory(enrollment.getId(), null, teacherId, studentId, null));
    }
    String label = courseService.packageLabel(pkg.getId());
    events.publishEvent(
        new EnrollmentCreated(enrollment.getId(), studentId, teacherId, enrollment.getPriceVnd()));
    events.publishEvent(
        new SelfEnrollmentCreated(enrollment.getId(), studentId, pkg.getId(), label, teacherId));
    return enrollment;
  }

  /**
   * Học viên tự hủy (FR-S23). Ghi danh không phải của mình → 404; không phải tự đăng ký hoặc không
   * còn chờ thanh toán → 409 {@code ENROLLMENT_NOT_CANCELLABLE}. Khóa dòng ghi danh để không chen
   * với giáo vụ ghi thanh toán đầu tiên (review U7 F1).
   */
  @Transactional
  public Enrollment cancel(UUID studentId, UUID enrollmentId) {
    Enrollment enrollment =
        enrollments
            .lockById(enrollmentId)
            .filter(e -> e.getStudentId().equals(studentId))
            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
    enrollment.cancelBySelf(studentId, clock.instant());
    events.publishEvent(
        new SelfEnrollmentCancelled(
            enrollment.getId(), studentId, courseService.packageLabel(enrollment.getPackageId())));
    return enrollment;
  }

  /** Ghi danh tự đăng ký đang chờ thanh toán của học viên (FR-S22: tối đa một). */
  @Transactional(readOnly = true)
  public Optional<Enrollment> pendingOf(UUID studentId) {
    return enrollments.findFirstByStudentIdAndSourceAndStatus(
        studentId, EnrollmentSource.SELF, EnrollmentStatus.PENDING_PAYMENT);
  }
}
