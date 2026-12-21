package com.englishplatform.catalog.internal.course;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.Objects;

/** Bậc chiết khấu khi học viên đăng ký nhiều tháng trên một gói học. */
@Embeddable
public class PackageDiscountTier {

  @Column(name = "months", nullable = false)
  private int months;

  @Column(name = "discount_percent", nullable = false)
  private int discountPercent;

  protected PackageDiscountTier() {}

  public PackageDiscountTier(int months, int discountPercent) {
    this.months = months;
    this.discountPercent = discountPercent;
  }

  public int getMonths() {
    return months;
  }

  public int getDiscountPercent() {
    return discountPercent;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (!(o instanceof PackageDiscountTier that)) return false;
    return months == that.months && discountPercent == that.discountPercent;
  }

  @Override
  public int hashCode() {
    return Objects.hash(months, discountPercent);
  }
}
