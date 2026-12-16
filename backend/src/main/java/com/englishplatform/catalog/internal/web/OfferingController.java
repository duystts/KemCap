package com.englishplatform.catalog.internal.web;

import com.englishplatform.catalog.internal.course.CoursePackage;
import com.englishplatform.catalog.internal.enrollment.SelfEnrollmentService;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code /api/v1/offerings} — gói mở bán cho học viên tự đăng ký (002 FR-S24, R-08) và hướng dẫn
 * thanh toán thủ công lấy từ cấu hình triển khai (FR-S22, spec M-16).
 */
@RestController
@RequestMapping("/api/v1/offerings")
@PreAuthorize("hasRole('STUDENT')")
class OfferingController {

  private final SelfEnrollmentService service;
  private final String paymentInstructions;

  OfferingController(
      SelfEnrollmentService service,
      @Value("${app.enrollment.payment-instructions:}") String paymentInstructions) {
    this.service = service;
    this.paymentInstructions = paymentInstructions;
  }

  record OfferingDiscountTierDto(
      int months,
      int discountPercent,
      int sessions,
      int validityDays,
      long listPriceVnd,
      long finalPriceVnd) {
    static OfferingDiscountTierDto of(CoursePackage.Pricing pricing) {
      return new OfferingDiscountTierDto(
          pricing.months(),
          pricing.discountPercent(),
          pricing.sessions(),
          pricing.validityDays(),
          pricing.listPriceVnd(),
          pricing.finalPriceVnd());
    }
  }

  record OfferingDto(
      UUID packageId,
      UUID courseId,
      String courseName,
      String packageName,
      int sessions,
      int sessionMinutes,
      int validityDays,
      long priceVnd,
      List<OfferingDiscountTierDto> discountTiers) {}

  record PaymentInstructionsDto(String text) {}

  @GetMapping
  List<OfferingDto> list() {
    return service.offerings().stream()
        .map(
            o ->
                new OfferingDto(
                    o.pkg().getId(),
                    o.pkg().getCourseId(),
                    o.courseName(),
                    o.pkg().getName(),
                    o.pkg().getSessionCount(),
                    o.pkg().getSessionMinutes(),
                    o.pkg().getValidityDays(),
                    o.pkg().getPriceVnd(),
                    o.pkg().getDiscountTiers().stream()
                        .map(t -> OfferingDiscountTierDto.of(o.pkg().pricingFor(t.getMonths())))
                        .toList()))
        .toList();
  }

  @GetMapping("/payment-instructions")
  PaymentInstructionsDto paymentInstructions() {
    return new PaymentInstructionsDto(paymentInstructions);
  }
}
