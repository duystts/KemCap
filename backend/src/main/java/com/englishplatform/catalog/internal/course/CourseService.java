package com.englishplatform.catalog.internal.course;

import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Khóa học và gói học (FR-005). Gói {@code INACTIVE} không dùng cho ghi danh mới; sửa giá gói không
 * đổi học phí của ghi danh đã có (ghi danh sao chép giá lúc tạo).
 */
@Service
public class CourseService {

  /** Thời lượng buổi cho phép (phút). */
  public static final Set<Integer> SESSION_MINUTES = Set.of(25, 45, 60, 90);

  private final CourseRepository courses;
  private final CoursePackageRepository packages;

  CourseService(CourseRepository courses, CoursePackageRepository packages) {
    this.courses = courses;
    this.packages = packages;
  }

  public record PackageSpec(
      String name, int sessionCount, int sessionMinutes, int validityDays, long priceVnd) {}

  @Transactional(readOnly = true)
  public List<Course> listCourses(boolean includeInactive) {
    return includeInactive
        ? courses.findAllByOrderByName()
        : courses.findByStatusOrderByName(CatalogItemStatus.ACTIVE);
  }

  @Transactional
  public Course createCourse(String name, String description) {
    requireUniqueName(name, null);
    return courses.save(new Course(name, description));
  }

  @Transactional
  public Course updateCourse(UUID id, String name, String description, CatalogItemStatus status) {
    Course course = course(id);
    requireUniqueName(name, id);
    course.update(name, description, status);
    return course;
  }

  @Transactional(readOnly = true)
  public List<CoursePackage> listPackages(UUID courseId, boolean includeInactive) {
    return packages.search(courseId, includeInactive ? null : CatalogItemStatus.ACTIVE);
  }

  @Transactional
  public CoursePackage createPackage(UUID courseId, PackageSpec spec) {
    return createPackage(courseId, spec, false);
  }

  /**
   * Tạo gói, mở bán ngay nếu {@code openForSelfEnrollment} — cùng một giao dịch nên không có gói
   * "đã tạo nhưng chưa bật mở bán" khi bước sau lỗi (review U7 F8). Mặc định đóng (FR-S24).
   */
  @Transactional
  public CoursePackage createPackage(
      UUID courseId, PackageSpec spec, boolean openForSelfEnrollment) {
    if (!course(courseId).getStatus().equals(CatalogItemStatus.ACTIVE)) {
      throw BusinessException.validation("courseId", "Khóa học đã ngừng");
    }
    validate(spec);
    CoursePackage pkg =
        new CoursePackage(
            courseId,
            spec.name(),
            spec.sessionCount(),
            spec.sessionMinutes(),
            spec.validityDays(),
            spec.priceVnd());
    pkg.setOpenForSelfEnrollment(openForSelfEnrollment);
    return packages.save(pkg);
  }

  @Transactional
  public CoursePackage updatePackage(UUID id, PackageSpec spec, CatalogItemStatus status) {
    return updatePackage(id, spec, status, null);
  }

  /** {@code openForSelfEnrollment} null = giữ nguyên cờ mở bán (FR-S24). */
  @Transactional
  public CoursePackage updatePackage(
      UUID id, PackageSpec spec, CatalogItemStatus status, Boolean openForSelfEnrollment) {
    CoursePackage pkg = pkg(id);
    validate(spec);
    pkg.update(
        spec.name(),
        spec.sessionCount(),
        spec.sessionMinutes(),
        spec.validityDays(),
        spec.priceVnd(),
        status);
    if (openForSelfEnrollment != null) {
      pkg.setOpenForSelfEnrollment(openForSelfEnrollment);
    }
    return pkg;
  }

  /** Gói đang mở bán cho học viên tự đăng ký (FR-S24, R-08). */
  @Transactional(readOnly = true)
  public List<CoursePackage> offeredPackages() {
    return packages.findOffered();
  }

  /** Tên khóa học theo id (ghép vào danh sách gói mở bán). */
  @Transactional(readOnly = true)
  public Map<UUID, String> courseNames(Collection<UUID> courseIds) {
    Map<UUID, String> names = new HashMap<>();
    courses.findAllById(courseIds).forEach(c -> names.put(c.getId(), c.getName()));
    return names;
  }

  /**
   * Gói cho học viên tự đăng ký: phải tồn tại, {@code ACTIVE}, mở bán và khóa học còn hoạt động;
   * ngược lại 422 {@code PACKAGE_NOT_OPEN} (kể cả gọi thẳng API — S-US4.3).
   */
  @Transactional(readOnly = true)
  public CoursePackage requireOfferedPackage(UUID id) {
    return packages
        .findById(id)
        .filter(CoursePackage::isOfferedForSelfEnrollment)
        .filter(p -> course(p.getCourseId()).getStatus() == CatalogItemStatus.ACTIVE)
        .orElseThrow(() -> new BusinessException(ErrorCode.PACKAGE_NOT_OPEN));
  }

  /** Gói đang bán, dùng khi tạo ghi danh mới. */
  @Transactional(readOnly = true)
  public CoursePackage requireActivePackage(UUID id) {
    CoursePackage pkg =
        packages
            .findById(id)
            .orElseThrow(() -> BusinessException.validation("packageId", "Gói học không tồn tại"));
    if (!pkg.isActive()) {
      throw BusinessException.validation(
          "packageId", "Gói học đã ngừng, không dùng cho ghi danh mới");
    }
    return pkg;
  }

  @Transactional(readOnly = true)
  public CoursePackage pkg(UUID id) {
    return packages.findById(id).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
  }

  /** Tên hiển thị của gói trong thông báo: "Khóa – Gói". */
  @Transactional(readOnly = true)
  public String packageLabel(UUID packageId) {
    CoursePackage pkg = pkg(packageId);
    return course(pkg.getCourseId()).getName() + " – " + pkg.getName();
  }

  private Course course(UUID id) {
    return courses.findById(id).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
  }

  private void requireUniqueName(String name, UUID exceptId) {
    boolean taken =
        courses.findByNameIgnoreCase(name.trim()).stream()
            .anyMatch(c -> !c.getId().equals(exceptId));
    if (taken) {
      throw BusinessException.validation("name", "Tên khóa học đã tồn tại");
    }
  }

  private static void validate(PackageSpec spec) {
    if (spec.sessionCount() <= 0) {
      throw BusinessException.validation("sessionCount", "Số buổi phải lớn hơn 0");
    }
    if (!SESSION_MINUTES.contains(spec.sessionMinutes())) {
      throw BusinessException.validation(
          "sessionMinutes", "Thời lượng chỉ 25, 45, 60 hoặc 90 phút");
    }
    if (spec.validityDays() <= 0) {
      throw BusinessException.validation("validityDays", "Hạn dùng phải lớn hơn 0 ngày");
    }
    if (spec.priceVnd() < 0) {
      throw BusinessException.validation("priceVnd", "Giá không được âm");
    }
  }
}
