package com.englishplatform.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.englishplatform.catalog.internal.course.CatalogItemStatus;
import com.englishplatform.catalog.internal.course.Course;
import com.englishplatform.catalog.internal.course.CoursePackage;
import com.englishplatform.catalog.internal.course.CoursePackageRepository;
import com.englishplatform.catalog.internal.course.CourseRepository;
import com.englishplatform.catalog.internal.course.CourseService;
import com.englishplatform.catalog.internal.course.CourseService.DiscountTierSpec;
import com.englishplatform.catalog.internal.course.CourseService.PackageSpec;
import com.englishplatform.catalog.internal.course.PackageDiscountTier;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Unit test cho validate & cập nhật bậc chiết khấu nhiều tháng trong {@link CourseService}. */
class CourseServiceTest {

  private CourseRepository courses;
  private CoursePackageRepository packages;
  private CourseService service;
  private UUID courseId;

  @BeforeEach
  void setUp() throws Exception {
    courses = mock(CourseRepository.class);
    packages = mock(CoursePackageRepository.class);
    Constructor<CourseService> ctor =
        CourseService.class.getDeclaredConstructor(
            CourseRepository.class, CoursePackageRepository.class);
    ctor.setAccessible(true);
    service = ctor.newInstance(courses, packages);

    courseId = UUID.randomUUID();
    Course activeCourse = new Course("IELTS", "Desc");
    when(courses.findById(courseId)).thenReturn(Optional.of(activeCourse));
    when(packages.save(any(CoursePackage.class))).thenAnswer(inv -> inv.getArgument(0));
  }

  @Test
  void createAndUpdatePackageWithDiscountTiers() {
    PackageSpec createSpec =
        new PackageSpec(
            "Gói 10 buổi",
            10,
            60,
            30,
            4_000_000L,
            List.of(new DiscountTierSpec(6, 15), new DiscountTierSpec(3, 10)));
    CoursePackage created = service.createPackage(courseId, createSpec, true);

    assertThat(created.getDiscountTiers())
        .containsExactly(new PackageDiscountTier(3, 10), new PackageDiscountTier(6, 15));

    UUID pkgId = UUID.randomUUID();
    when(packages.findById(pkgId)).thenReturn(Optional.of(created));

    // discountTiers = null giữ nguyên bậc cũ
    service.updatePackage(
        pkgId,
        new PackageSpec("Gói 10 buổi", 10, 60, 30, 4_000_000L, null),
        CatalogItemStatus.ACTIVE,
        null);
    assertThat(created.getDiscountTiers()).hasSize(2);

    // discountTiers = [] xóa hết bậc giảm giá
    service.updatePackage(
        pkgId,
        new PackageSpec("Gói 10 buổi", 10, 60, 30, 4_000_000L, List.of()),
        CatalogItemStatus.ACTIVE,
        null);
    assertThat(created.getDiscountTiers()).isEmpty();
  }

  @Test
  void rejectsInvalidDiscountTiers() {
    assertValidation(List.of(new DiscountTierSpec(1, 10)));
    assertValidation(List.of(new DiscountTierSpec(25, 10)));
    assertValidation(List.of(new DiscountTierSpec(3, 0)));
    assertValidation(List.of(new DiscountTierSpec(3, 91)));
    assertValidation(List.of(new DiscountTierSpec(3, 10), new DiscountTierSpec(3, 15)));

    List<DiscountTierSpec> eleven = new ArrayList<>();
    for (int m = 2; m <= 12; m++) {
      eleven.add(new DiscountTierSpec(m, 10));
    }
    assertValidation(eleven);
  }

  private void assertValidation(List<DiscountTierSpec> tiers) {
    PackageSpec spec = new PackageSpec("Gói", 10, 60, 30, 1_000_000L, tiers);
    assertThatThrownBy(() -> service.createPackage(courseId, spec, false))
        .isInstanceOf(BusinessException.class)
        .extracting(ex -> ((BusinessException) ex).code())
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
  }
}
