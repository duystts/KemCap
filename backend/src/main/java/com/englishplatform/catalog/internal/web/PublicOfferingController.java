package com.englishplatform.catalog.internal.web;

import com.englishplatform.catalog.internal.course.CourseService;
import com.englishplatform.catalog.internal.enrollment.SelfEnrollmentService;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code /api/v1/public/offerings} — danh sách khóa học đang hoạt động và gói mở bán công khai cho
 * trang giới thiệu (không trả hướng dẫn thanh toán hay dữ liệu người dùng).
 */
@RestController
@RequestMapping("/api/v1/public")
class PublicOfferingController {

  private final CourseService courseService;
  private final SelfEnrollmentService selfEnrollmentService;

  PublicOfferingController(
      CourseService courseService, SelfEnrollmentService selfEnrollmentService) {
    this.courseService = courseService;
    this.selfEnrollmentService = selfEnrollmentService;
  }

  record PublicCourseDto(UUID id, String name, String description) {}

  record PublicOfferingsResponse(
      List<PublicCourseDto> courses, List<OfferingController.OfferingDto> offerings) {}

  @GetMapping("/offerings")
  @Transactional(readOnly = true)
  PublicOfferingsResponse offerings() {
    List<PublicCourseDto> courses =
        courseService.listCourses(false).stream()
            .map(c -> new PublicCourseDto(c.getId(), c.getName(), c.getDescription()))
            .toList();
    List<OfferingController.OfferingDto> offerings =
        selfEnrollmentService.offerings().stream().map(OfferingController::toDto).toList();
    return new PublicOfferingsResponse(courses, offerings);
  }
}
