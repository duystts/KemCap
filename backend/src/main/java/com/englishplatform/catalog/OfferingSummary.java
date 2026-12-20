package com.englishplatform.catalog;

import java.util.List;
import java.util.UUID;

/** Tóm tắt một gói học đang mở bán công khai để module khác (ví dụ AI) gợi ý cho học viên. */
public record OfferingSummary(
    UUID packageId,
    UUID courseId,
    String courseName,
    String courseDescription,
    String packageName,
    int sessions,
    int sessionMinutes,
    int validityDays,
    long priceVnd,
    List<DiscountTierOption> discountTiers) {

  public record DiscountTierOption(
      int months,
      int sessions,
      int validityDays,
      long listPriceVnd,
      int discountPercent,
      long finalPriceVnd) {}

  public OfferingSummary {
    discountTiers = discountTiers == null ? List.of() : List.copyOf(discountTiers);
  }
}
