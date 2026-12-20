package com.englishplatform.catalog.internal.enrollment;

import com.englishplatform.catalog.CatalogEvents.EnrollmentCreated;
import com.englishplatform.catalog.CatalogEvents.ReassignedEnrollment;
import com.englishplatform.catalog.CatalogEvents.StudentTeacherChanged;
import com.englishplatform.catalog.CatalogEvents.TeacherReassigned;
import com.englishplatform.catalog.EnrollmentSource;
import com.englishplatform.catalog.EnrollmentStatus;
import com.englishplatform.catalog.internal.CatalogAccess;
import com.englishplatform.catalog.internal.course.CoursePackage;
import com.englishplatform.catalog.internal.course.CourseService;
import com.englishplatform.catalog.internal.profile.StudentProfileRepository;
import com.englishplatform.identity.Role;
import com.englishplatform.identity.UserDirectory;
import com.englishplatform.identity.UserStatus;
import com.englishplatform.shared.security.CurrentUser;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Ghi danh (FR-006, FR-024): tạo, đổi giáo viên, gia hạn, hủy, xem theo quyền. */
@Service
public class EnrollmentService {

  private final EnrollmentRepository enrollments;
  private final TeacherAssignmentHistoryRepository history;
  private final StudentProfileRepository studentProfiles;
  private final CourseService courseService;
  private final UserDirectory userDirectory;
  private final CatalogAccess access;
  private final CurrentTeacher currentTeacher;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  EnrollmentService(
      EnrollmentRepository enrollments,
      TeacherAssignmentHistoryRepository history,
      StudentProfileRepository studentProfiles,
      CourseService courseService,
      UserDirectory userDirectory,
      CatalogAccess access,
      CurrentTeacher currentTeacher,
      ApplicationEventPublisher events,
      Clock clock) {
    this.enrollments = enrollments;
    this.history = history;
    this.studentProfiles = studentProfiles;
    this.courseService = courseService;
    this.userDirectory = userDirectory;
    this.access = access;
    this.currentTeacher = currentTeacher;
    this.events = events;
    this.clock = clock;
  }

  /**
   * Tạo ghi danh {@code PENDING_PAYMENT}: sao chép số buổi, thời lượng, hạn dùng, giá từ gói;
   * {@code priceVnd} (giảm giá) chỉ nhập được lúc này. Học viên đã mời nhưng chưa kích hoạt vẫn ghi
   * danh được; giáo viên phải {@code ACTIVE}.
   *
   * <p>Một học viên một giáo viên (FR-S32, R-22): học viên đã có giáo viên thì ghi danh mới nhận
   * giáo viên đó ({@code teacherId} bỏ trống được), truyền giáo viên khác → {@code
   * TEACHER_MISMATCH}. Khóa hồ sơ học viên để hai yêu cầu song song không gán hai giáo viên. Giáo
   * viên cũ đã ngừng không tính là giáo viên hiện tại (review U7 F2): giáo vụ chọn giáo viên mới,
   * các ghi danh chưa hủy còn trống hoặc còn giáo viên đã ngừng nhận giáo viên mới đó.
   */
  @Transactional
  public Enrollment create(UUID studentId, UUID packageId, UUID teacherId, Long priceVnd, UUID by) {
    return create(studentId, packageId, teacherId, priceVnd, 1, by);
  }

  @Transactional
  public Enrollment create(
      UUID studentId, UUID packageId, UUID teacherId, Long priceVnd, Integer months, UUID by) {
    userDirectory
        .find(studentId)
        .filter(u -> u.role() == Role.STUDENT && u.status() != UserStatus.INACTIVE)
        .orElseThrow(
            () ->
                BusinessException.validation("studentId", "Học viên không tồn tại hoặc đã ngừng"));
    lockStudent(studentId);
    UUID current = currentTeacher.of(activeEnrollmentsOf(studentId));
    if (current != null) {
      if (teacherId != null && !teacherId.equals(current)) {
        throw new BusinessException(
                ErrorCode.TEACHER_MISMATCH,
                "Học viên đã có giáo viên phụ trách; hãy đổi giáo viên ở trang học viên")
            .withDetail("currentTeacherId", current);
      }
      teacherId = current;
    } else if (teacherId == null) {
      throw BusinessException.validation("teacherId", "Cần chọn giáo viên phụ trách");
    }
    userDirectory.requireActive(teacherId, Role.TEACHER);
    CoursePackage pkg = courseService.requireActivePackage(packageId);
    int effectiveMonths = months == null ? 1 : months;
    CoursePackage.Pricing pricing = pkg.pricingFor(effectiveMonths);
    long price = priceVnd == null ? pricing.finalPriceVnd() : priceVnd;
    if (price < 0) {
      throw BusinessException.validation("priceVnd", "Giá không được âm");
    }
    Enrollment enrollment =
        enrollments.save(
            new Enrollment(
                studentId,
                packageId,
                teacherId,
                pricing.sessions(),
                pkg.getSessionMinutes(),
                pricing.validityDays(),
                price,
                pricing.months()));
    history.save(new TeacherAssignmentHistory(enrollment.getId(), null, teacherId, by, null));
    events.publishEvent(new EnrollmentCreated(enrollment.getId(), studentId, teacherId, price));
    // ghi danh chưa có giáo viên (tự đăng ký đang chờ) hoặc còn giáo viên đã ngừng: nhận luôn giáo
    // viên này để mọi ghi danh chưa hủy một giáo viên (FR-S32, R-22, review U7 F2)
    List<Enrollment> unassigned =
        activeEnrollmentsOf(studentId).stream()
            .filter(e -> !e.getId().equals(enrollment.getId()))
            .filter(e -> !currentTeacher.isActive(e.getTeacherId()))
            .toList();
    if (!unassigned.isEmpty()) {
      reassign(studentId, unassigned, null, teacherId, null, by);
    }
    return enrollment;
  }

  /** Admin: theo bộ lọc. Giáo viên: chỉ ghi danh mình phụ trách. Học viên: chỉ của mình. */
  @Transactional(readOnly = true)
  public List<Enrollment> list(
      CurrentUser actor, UUID studentId, UUID teacherId, EnrollmentStatus status) {
    return list(actor, studentId, teacherId, status, null, false);
  }

  /**
   * Như trên, thêm bộ lọc nguồn và "chưa có giáo viên" (002 FR-S22/S23: giáo vụ tìm ghi danh tự
   * đăng ký cần phân công).
   */
  @Transactional(readOnly = true)
  public List<Enrollment> list(
      CurrentUser actor,
      UUID studentId,
      UUID teacherId,
      EnrollmentStatus status,
      EnrollmentSource source,
      boolean teacherMissing) {
    if (CatalogAccess.isTeacher(actor)) {
      teacherId = actor.id();
    } else if (CatalogAccess.isStudent(actor)) {
      studentId = actor.id();
    }
    if (teacherMissing && teacherId != null) {
      return List.of();
    }
    return enrollments.search(studentId, teacherId, status, source, teacherMissing);
  }

  @Transactional(readOnly = true)
  public Enrollment get(CurrentUser actor, UUID id) {
    Enrollment enrollment = find(id);
    access.requireCanRead(actor, enrollment);
    return enrollment;
  }

  /** Kết quả đổi giáo viên theo học viên: các ghi danh chưa hủy sau khi đổi. */
  public record StudentTeacherChange(
      UUID studentId, UUID teacherId, List<Enrollment> enrollments) {}

  /**
   * Đổi giáo viên phụ trách của học viên (FR-006 sửa 2026-11-25, FR-S32): mọi ghi danh chưa hủy
   * trong một giao dịch, mỗi ghi danh một dòng lịch sử và một {@link TeacherReassigned}, rồi một
   * {@link StudentTeacherChanged} cho cả lần đổi — scheduling hủy hệ thống các buổi tương lai với
   * giáo viên cũ, notification gửi một thông báo gộp cho mỗi người nhận (T243). Lần phân công đầu
   * (chưa có giáo viên, hoặc giáo viên cũ đã ngừng — review U7 F2) không cần lý do.
   */
  @Transactional
  public StudentTeacherChange changeTeacherForStudent(
      UUID studentId, UUID newTeacherId, String reason, UUID by) {
    userDirectory.requireNotAnonymized(studentId);
    userDirectory.requireActive(newTeacherId, Role.TEACHER);
    lockStudent(studentId);
    List<Enrollment> active = activeEnrollmentsOf(studentId);
    if (active.isEmpty()) {
      throw new BusinessException(
          ErrorCode.INVALID_STATE_TRANSITION,
          "Học viên chưa có ghi danh nào để phân công giáo viên");
    }
    UUID current = currentTeacher.of(active);
    if (newTeacherId.equals(current)) {
      throw BusinessException.validation("teacherId", "Giáo viên mới trùng giáo viên hiện tại");
    }
    boolean firstAssignment = current == null;
    if (!firstAssignment && (reason == null || reason.isBlank())) {
      throw BusinessException.validation("reason", "Cần ghi lý do đổi giáo viên");
    }
    reassign(studentId, active, current, newTeacherId, reason, by);
    return new StudentTeacherChange(studentId, newTeacherId, active);
  }

  /**
   * Gán {@code newTeacherId} cho {@code targets} (bỏ qua ghi danh đã đúng giáo viên): mỗi ghi danh
   * một dòng lịch sử ({@code from} null khi phân công lần đầu) và một {@link TeacherReassigned},
   * rồi một {@link StudentTeacherChanged} cho cả lần đổi.
   */
  private void reassign(
      UUID studentId,
      List<Enrollment> targets,
      UUID current,
      UUID newTeacherId,
      String reason,
      UUID by) {
    String storedReason = reason == null || reason.isBlank() ? null : reason.trim();
    UUID changeId = UUID.randomUUID();
    List<ReassignedEnrollment> changed = new ArrayList<>();
    for (Enrollment enrollment : targets) {
      if (Objects.equals(enrollment.getTeacherId(), newTeacherId)) {
        continue;
      }
      UUID from = enrollment.assignTeacher(newTeacherId);
      TeacherAssignmentHistory entry =
          history.save(
              new TeacherAssignmentHistory(
                  enrollment.getId(), from, newTeacherId, by, storedReason));
      events.publishEvent(
          new TeacherReassigned(
              enrollment.getId(), studentId, from, newTeacherId, entry.getId(), changeId));
      changed.add(
          new ReassignedEnrollment(
              enrollment.getId(),
              courseService.packageLabel(enrollment.getPackageId()),
              entry.getId()));
    }
    if (!changed.isEmpty()) {
      events.publishEvent(
          new StudentTeacherChanged(
              changeId, studentId, current, newTeacherId, List.copyOf(changed)));
    }
  }

  /**
   * Đường cũ {@code PUT /enrollments/{id}/teacher}: chuyển sang đổi theo học viên của ghi danh đó
   * (R-22). Ghi danh đã hủy không đổi được. Phân công lần đầu (ghi danh tự đăng ký chưa có giáo
   * viên, 002 FR-S23) không cần lý do; đổi giáo viên thì cần (kiểm ở {@link
   * #changeTeacherForStudent}).
   */
  @Transactional
  public Enrollment changeTeacher(UUID id, UUID newTeacherId, String reason, UUID by) {
    Enrollment enrollment = find(id);
    if (enrollment.getStatus() == EnrollmentStatus.CANCELLED) {
      throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION);
    }
    changeTeacherForStudent(enrollment.getStudentId(), newTeacherId, reason, by);
    return enrollment;
  }

  /** Gia hạn chỉ khi giáo viên phụ trách còn ACTIVE — nếu không, đổi giáo viên trước. */
  @Transactional
  public Enrollment extend(UUID id, Instant newExpiresAt, UUID by) {
    Enrollment enrollment = find(id);
    userDirectory.requireNotAnonymized(enrollment.getStudentId());
    if (enrollment.getTeacherId() == null) {
      throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION);
    }
    if (userDirectory
        .find(enrollment.getTeacherId())
        .filter(u -> u.status() == UserStatus.ACTIVE)
        .isEmpty()) {
      throw BusinessException.validation(
          "teacherId", "Giáo viên phụ trách đã ngừng, hãy đổi giáo viên trước khi gia hạn");
    }
    enrollment.extend(newExpiresAt, by, clock.instant());
    return enrollment;
  }

  /** Khóa dòng ghi danh: hủy và ghi thanh toán đầu tiên không chen nhau (review U7 F1). */
  @Transactional
  public Enrollment cancel(UUID id, String reason, UUID by) {
    Enrollment enrollment =
        enrollments.lockById(id).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
    // học viên đã ẩn danh: vẫn hủy được, nhưng không lưu văn bản tự do mới (FR-031)
    String storedReason = userDirectory.isAnonymized(enrollment.getStudentId()) ? null : reason;
    enrollment.cancel(storedReason, by, clock.instant());
    return enrollment;
  }

  /**
   * Giáo viên phụ trách hiện tại của học viên (FR-S32, 0..1): giáo viên {@code ACTIVE} trên các ghi
   * danh chưa hủy; null nếu chưa có (BUG-STU-005).
   */
  @Transactional(readOnly = true)
  public UUID currentTeacherOf(UUID studentId) {
    return currentTeacher.of(activeEnrollmentsOf(studentId));
  }

  @Transactional(readOnly = true)
  public List<TeacherAssignmentHistory> history(UUID id) {
    return history.findByEnrollmentIdOrderByCreatedAt(id);
  }

  private void lockStudent(UUID studentId) {
    studentProfiles.insertIfMissing(studentId);
    studentProfiles
        .lockById(studentId)
        .orElseThrow(() -> new IllegalStateException("Không khóa được hồ sơ học viên"));
  }

  private List<Enrollment> activeEnrollmentsOf(UUID studentId) {
    return enrollments.findByStudentIdAndStatusNotOrderByCreatedAt(
        studentId, EnrollmentStatus.CANCELLED);
  }

  private Enrollment find(UUID id) {
    return enrollments.findById(id).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
  }
}
