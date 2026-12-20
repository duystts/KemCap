package com.englishplatform.catalog.internal.enrollment;

import com.englishplatform.catalog.OfferingCatalogApi;
import com.englishplatform.catalog.OfferingSummary;
import com.englishplatform.catalog.internal.course.Course;
import com.englishplatform.catalog.internal.course.CoursePackage;
import com.englishplatform.catalog.internal.course.CourseService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class OfferingCatalogApiImpl implements OfferingCatalogApi {

  private final CourseService courseService;

  OfferingCatalogApiImpl(CourseService courseService) {
    this.courseService = courseService;
  }

  @Override
  @Transactional(readOnly = true)
  public List<OfferingSummary> listOfferings() {
    List<CoursePackage> offered = courseService.offeredPackages();
    if (offered.isEmpty()) {
      return List.of();
    }
    Map<UUID, Course> courses =
        courseService.coursesById(offered.stream().map(CoursePackage::getCourseId).toList());
    return offered.stream()
        .map(
            pkg -> {
              Course course = courses.get(pkg.getCourseId());
              List<OfferingSummary.DiscountTierOption> tiers =
                  pkg.getDiscountTiers().stream()
                      .map(
                          t -> {
                            CoursePackage.Pricing p = pkg.pricingFor(t.getMonths());
                            return new OfferingSummary.DiscountTierOption(
                                p.months(),
                                p.sessions(),
                                p.validityDays(),
                                p.listPriceVnd(),
                                p.discountPercent(),
                                p.finalPriceVnd());
                          })
                      .toList();
              return new OfferingSummary(
                  pkg.getId(),
                  pkg.getCourseId(),
                  course == null ? "" : course.getName(),
                  course == null ? null : course.getDescription(),
                  pkg.getName(),
                  pkg.getSessionCount(),
                  pkg.getSessionMinutes(),
                  pkg.getValidityDays(),
                  pkg.getPriceVnd(),
                  tiers);
            })
        .toList();
  }
}
