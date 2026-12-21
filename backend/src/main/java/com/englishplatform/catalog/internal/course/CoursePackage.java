package com.englishplatform.catalog.internal.course;

import com.englishplatform.shared.persistence.BaseEntity;
import com.englishplatform.shared.web.BusinessException;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.BatchSize;

/**
 * Gói học (bảng {@code package}; tên lớp tránh trùng {@code java.lang.Package}). Sửa giá gói không
 * ảnh hưởng ghi danh đã tạo vì ghi danh sao chép giá lúc tạo.
 */
@Entity
@Table(name = "package")
public class CoursePackage extends BaseEntity {

  @Column(name = "course_id", nullable = false)
  private UUID courseId;

  @Column(nullable = false)
  private String name;

  @Column(name = "session_count", nullable = false)
  private int sessionCount;

  @Column(name = "session_minutes", nullable = false)
  private int sessionMinutes;

  @Column(name = "validity_days", nullable = false)
  private int validityDays;

  @Column(name = "price_vnd", nullable = false)
  private long priceVnd;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private CatalogItemStatus status = CatalogItemStatus.ACTIVE;

  /** 002 FR-S24: hiện cho học viên tiềm năng tự đăng ký; gói mới mặc định không mở bán. */
  @Column(name = "open_for_self_enrollment", nullable = false)
  private boolean openForSelfEnrollment;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(name = "package_discount_tier", joinColumns = @JoinColumn(name = "package_id"))
  @OrderBy("months ASC")
  @BatchSize(size = 50)
  private List<PackageDiscountTier> discountTiers = new ArrayList<>();

  protected CoursePackage() {}

  public CoursePackage(
      UUID courseId,
      String name,
      int sessionCount,
      int sessionMinutes,
      int validityDays,
      long priceVnd) {
    this.courseId = courseId;
    update(name, sessionCount, sessionMinutes, validityDays, priceVnd, CatalogItemStatus.ACTIVE);
  }

  public void update(
      String name,
      int sessionCount,
      int sessionMinutes,
      int validityDays,
      long priceVnd,
      CatalogItemStatus status) {
    this.name = name.trim();
    this.sessionCount = sessionCount;
    this.sessionMinutes = sessionMinutes;
    this.validityDays = validityDays;
    this.priceVnd = priceVnd;
    this.status = status;
  }

  public boolean isActive() {
    return status == CatalogItemStatus.ACTIVE;
  }

  /** Đang bán cho tự đăng ký: gói {@code ACTIVE} và bật cờ mở bán (FR-S24). */
  public boolean isOfferedForSelfEnrollment() {
    return isActive() && openForSelfEnrollment;
  }

  public void setOpenForSelfEnrollment(boolean open) {
    this.openForSelfEnrollment = open;
  }

  public boolean isOpenForSelfEnrollment() {
    return openForSelfEnrollment;
  }

  public UUID getCourseId() {
    return courseId;
  }

  public String getName() {
    return name;
  }

  public int getSessionCount() {
    return sessionCount;
  }

  public int getSessionMinutes() {
    return sessionMinutes;
  }

  public int getValidityDays() {
    return validityDays;
  }

  public long getPriceVnd() {
    return priceVnd;
  }

  public CatalogItemStatus getStatus() {
    return status;
  }

  public List<PackageDiscountTier> getDiscountTiers() {
    return discountTiers.stream()
        .sorted(Comparator.comparingInt(PackageDiscountTier::getMonths))
        .toList();
  }

  public void setDiscountTiers(List<PackageDiscountTier> tiers) {
    this.discountTiers.clear();
    if (tiers != null) {
      tiers.stream()
          .sorted(Comparator.comparingInt(PackageDiscountTier::getMonths))
          .forEach(this.discountTiers::add);
    }
  }

  /** Kết quả tính số buổi, hạn dùng và học phí sau chiết khấu cho {@code months} tháng. */
  public record Pricing(
      int months,
      int sessions,
      int validityDays,
      long listPriceVnd,
      int discountPercent,
      long finalPriceVnd) {}

  public Pricing pricingFor(int months) {
    if (months < 1) {
      throw BusinessException.validation("months", "Số tháng phải lớn hơn hoặc bằng 1");
    }
    if (months == 1) {
      return new Pricing(1, sessionCount, validityDays, priceVnd, 0, priceVnd);
    }
    PackageDiscountTier tier =
        discountTiers.stream()
            .filter(t -> t.getMonths() == months)
            .findFirst()
            .orElseThrow(
                () ->
                    BusinessException.validation(
                        "months", "Gói học không có mức ưu đãi cho " + months + " tháng"));
    int sessions = Math.multiplyExact(sessionCount, months);
    int totalValidityDays = Math.multiplyExact(validityDays, months);
    long listPriceVnd = Math.multiplyExact(priceVnd, (long) months);
    long finalPriceVnd = (listPriceVnd * (100L - tier.getDiscountPercent()) + 50L) / 100L;
    return new Pricing(
        months,
        sessions,
        totalValidityDays,
        listPriceVnd,
        tier.getDiscountPercent(),
        finalPriceVnd);
  }
}
