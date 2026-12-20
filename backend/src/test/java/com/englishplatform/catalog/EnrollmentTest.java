package com.englishplatform.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.englishplatform.catalog.internal.course.CoursePackage;
import com.englishplatform.catalog.internal.course.PackageDiscountTier;
import com.englishplatform.catalog.internal.enrollment.Enrollment;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Bộ đếm buổi và máy trạng thái ghi danh (data-model.md, FR-024, SC-007). */
class EnrollmentTest {

  static final Instant NOW = Instant.parse("2026-11-01T03:00:00Z");

  @Test
  void pendingPaymentCannotReserve() {
    Enrollment e = enrollment(2);
    assertCode(() -> e.reserve(NOW), ErrorCode.ENROLLMENT_NOT_ACTIVE);
  }

  @Test
  void activateSetsExpiryFromValidityDays() {
    Enrollment e = enrollment(2);
    e.activate(NOW);
    assertThat(e.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);
    assertThat(e.getActivatedAt()).isEqualTo(NOW);
    assertThat(e.getExpiresAt()).isEqualTo(NOW.plus(Duration.ofDays(90)));
    assertCode(() -> e.activate(NOW), ErrorCode.INVALID_STATE_TRANSITION);
  }

  @Test
  void reserveUntilNoSessionsLeft() {
    Enrollment e = active(2);
    e.reserve(NOW);
    e.reserve(NOW);
    assertThat(e.sessionsRemaining()).isZero();
    assertCode(() -> e.reserve(NOW), ErrorCode.NO_SESSIONS_LEFT);
  }

  @Test
  void expiredPackageCannotReserve() {
    Enrollment e = active(2);
    assertCode(() -> e.reserve(NOW.plus(Duration.ofDays(90))), ErrorCode.ENROLLMENT_NOT_ACTIVE);
  }

  @Test
  void consumeMovesReservedToConsumedAndExhausts() {
    Enrollment e = active(2);
    e.reserve(NOW);
    e.reserve(NOW);
    e.consume();
    assertThat(e.getSessionsReserved()).isEqualTo(1);
    assertThat(e.getSessionsConsumed()).isEqualTo(1);
    assertThat(e.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);
    e.consume();
    assertThat(e.getSessionsConsumed()).isEqualTo(2);
    assertThat(e.getStatus()).isEqualTo(EnrollmentStatus.EXHAUSTED);
  }

  @Test
  void consumeOrReleaseWithoutReservationIsInvalid() {
    Enrollment e = active(2);
    assertCode(e::consume, ErrorCode.INVALID_STATE_TRANSITION);
    assertCode(e::release, ErrorCode.INVALID_STATE_TRANSITION);
  }

  @Test
  void releaseGivesSessionBack() {
    Enrollment e = active(1);
    e.reserve(NOW);
    e.release();
    assertThat(e.getSessionsReserved()).isZero();
    assertThat(e.sessionsRemaining()).isEqualTo(1);
  }

  @Test
  void consumeReleasedNeedsAFreeSession() {
    Enrollment e = active(1);
    e.reserve(NOW);
    e.release();
    e.consumeReleased();
    assertThat(e.getSessionsConsumed()).isEqualTo(1);
    assertThat(e.getStatus()).isEqualTo(EnrollmentStatus.EXHAUSTED);
    assertCode(e::consumeReleased, ErrorCode.NO_SESSIONS_LEFT);
  }

  @Test
  void extendReactivatesExpiredEnrollment() {
    Enrollment e = active(2);
    e.expire();
    assertThat(e.getStatus()).isEqualTo(EnrollmentStatus.EXPIRED);
    UUID admin = UUID.randomUUID();
    Instant later = NOW.plus(Duration.ofDays(120));
    e.extend(later, admin, NOW.plus(Duration.ofDays(95)));
    assertThat(e.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);
    assertThat(e.getExpiresAt()).isEqualTo(later);
    assertThat(e.getExtendedBy()).isEqualTo(admin);
  }

  @Test
  void extendMustMoveExpiryIntoTheFuture() {
    Enrollment e = active(2);
    assertCode(
        () -> e.extend(NOW.minusSeconds(1), UUID.randomUUID(), NOW), ErrorCode.VALIDATION_FAILED);
  }

  @Test
  void cancelOnlyFromPendingOrActiveWithoutBookedSessions() {
    Enrollment pending = enrollment(2);
    UUID by = UUID.randomUUID();
    pending.cancel("  Chuyển nơi học ", by, NOW);
    assertThat(pending.getStatus()).isEqualTo(EnrollmentStatus.CANCELLED);
    assertThat(pending.getCancelReason()).isEqualTo("Chuyển nơi học");
    assertThat(pending.getCancelledBy()).isEqualTo(by);
    assertThat(pending.getCancelledAt()).isEqualTo(NOW);
    assertCode(() -> pending.cancel(null, by, NOW), ErrorCode.INVALID_STATE_TRANSITION);

    Enrollment booked = active(2);
    booked.reserve(NOW);
    assertCode(() -> booked.cancel(null, by, NOW), ErrorCode.INVALID_STATE_TRANSITION);
  }

  @Test
  void changeTeacherRejectsSameTeacher() {
    Enrollment e = active(2);
    assertCode(() -> e.changeTeacher(e.getTeacherId()), ErrorCode.VALIDATION_FAILED);
    UUID other = UUID.randomUUID();
    e.changeTeacher(other);
    assertThat(e.getTeacherId()).isEqualTo(other);
  }

  /** 002 FR-S22: tự đăng ký sao chép giá gói, nguồn SELF, chờ thanh toán, chưa có giáo viên. */
  @Test
  void selfEnrollCopiesPackageAndHasNoTeacherWhenStudentHasNone() {
    CoursePackage pkg = new CoursePackage(UUID.randomUUID(), "Gói 12", 12, 45, 90, 3_000_000L);
    UUID student = UUID.randomUUID();
    Enrollment e = Enrollment.selfEnroll(student, pkg, null);
    assertThat(e.getStatus()).isEqualTo(EnrollmentStatus.PENDING_PAYMENT);
    assertThat(e.getSource()).isEqualTo(EnrollmentSource.SELF);
    assertThat(e.getTeacherId()).isNull();
    assertThat(e.getStudentId()).isEqualTo(student);
    assertThat(e.getPackageId()).isEqualTo(pkg.getId());
    assertThat(e.getPriceVnd()).isEqualTo(3_000_000L);
    assertThat(e.getSessionsTotal()).isEqualTo(12);
    assertThat(e.getSessionMinutes()).isEqualTo(45);
    assertThat(e.getValidityDays()).isEqualTo(90);
    assertThat(e.toView().source()).isEqualTo(EnrollmentSource.SELF);
    // giá gói đổi sau đó không ảnh hưởng ghi danh
    pkg.update("Gói 12", 12, 45, 90, 9_000_000L, pkg.getStatus());
    assertThat(e.getPriceVnd()).isEqualTo(3_000_000L);
  }

  /** 002 FR-S32 (T237): học viên đã có giáo viên thì ghi danh tự đăng ký nhận giáo viên đó. */
  @Test
  void selfEnrollTakesTheCurrentTeacher() {
    CoursePackage pkg = new CoursePackage(UUID.randomUUID(), "Gói", 8, 60, 60, 1_000_000L);
    UUID teacher = UUID.randomUUID();
    assertThat(Enrollment.selfEnroll(UUID.randomUUID(), pkg, teacher).getTeacherId())
        .isEqualTo(teacher);
  }

  @Test
  void adminEnrollmentHasAdminSource() {
    assertThat(enrollment(2).getSource()).isEqualTo(EnrollmentSource.ADMIN);
  }

  /** RE §9.5: phân công lần đầu khi chưa có giáo viên không NPE, trả {@code from = null}. */
  @Test
  void firstAssignmentReturnsNullPreviousTeacher() {
    Enrollment e = selfPending();
    UUID teacher = UUID.randomUUID();
    assertThat(e.assignTeacher(teacher)).isNull();
    assertThat(e.getTeacherId()).isEqualTo(teacher);
    UUID next = UUID.randomUUID();
    assertThat(e.assignTeacher(next)).isEqualTo(teacher);
    assertCode(() -> e.assignTeacher(next), ErrorCode.VALIDATION_FAILED);
    assertCode(() -> e.assignTeacher(null), ErrorCode.VALIDATION_FAILED);
  }

  /** FR-S23 (M-4): không kích hoạt được khi chưa có giáo viên. */
  @Test
  void activationRequiresTeacher() {
    Enrollment e = selfPending();
    assertCode(() -> e.activate(NOW), ErrorCode.ENROLLMENT_TEACHER_REQUIRED);
    assertThat(e.getStatus()).isEqualTo(EnrollmentStatus.PENDING_PAYMENT);
    e.assignTeacher(UUID.randomUUID());
    e.activate(NOW);
    assertThat(e.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);
  }

  /** FR-S23: chỉ hủy được ghi danh SELF còn chờ thanh toán. */
  @Test
  void cancelBySelfOnlyForPendingSelfEnrollment() {
    UUID student = UUID.randomUUID();
    Enrollment pending = selfPending();
    pending.cancelBySelf(student, NOW);
    assertThat(pending.getStatus()).isEqualTo(EnrollmentStatus.CANCELLED);
    assertThat(pending.getCancelledBy()).isEqualTo(student);
    assertThat(pending.getCancelledAt()).isEqualTo(NOW);
    assertThat(pending.getCancelReason()).isNull();
    assertCode(() -> pending.cancelBySelf(student, NOW), ErrorCode.ENROLLMENT_NOT_CANCELLABLE);

    Enrollment paid = selfPending();
    paid.assignTeacher(UUID.randomUUID());
    paid.activate(NOW);
    assertCode(() -> paid.cancelBySelf(student, NOW), ErrorCode.ENROLLMENT_NOT_CANCELLABLE);

    Enrollment byAdmin = enrollment(2);
    assertCode(() -> byAdmin.cancelBySelf(student, NOW), ErrorCode.ENROLLMENT_NOT_CANCELLABLE);
    assertThat(byAdmin.getStatus()).isEqualTo(EnrollmentStatus.PENDING_PAYMENT);
  }

  @Test
  void cancelledEnrollmentCannotBeAssigned() {
    Enrollment e = selfPending();
    e.cancelBySelf(UUID.randomUUID(), NOW);
    assertCode(() -> e.assignTeacher(UUID.randomUUID()), ErrorCode.INVALID_STATE_TRANSITION);
  }

  /** R7 verify U3: trả lại buổi trên gói đã quá hạn không đưa gói về ACTIVE. */
  @Test
  void unconsumeOnExpiredPackageStaysExpired() {
    Enrollment e = active(1);
    e.reserve(NOW);
    e.consume();
    assertThat(e.getStatus()).isEqualTo(EnrollmentStatus.EXHAUSTED);
    e.unconsume(NOW.plus(Duration.ofDays(91)));
    assertThat(e.getStatus()).isEqualTo(EnrollmentStatus.EXPIRED);

    Enrollment fresh = active(1);
    fresh.reserve(NOW);
    fresh.consume();
    fresh.unconsume(NOW.plus(Duration.ofDays(1)));
    assertThat(fresh.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);
    assertThat(fresh.sessionsRemaining()).isEqualTo(1);
  }

  @Test
  void pricingForMultiMonthAppliesTierDiscountAndSnapshotIsImmutable() {
    CoursePackage pkg = new CoursePackage(UUID.randomUUID(), "Gói 10", 10, 60, 30, 1_000_000L);
    pkg.setDiscountTiers(List.of(new PackageDiscountTier(6, 15), new PackageDiscountTier(3, 10)));

    CoursePackage.Pricing oneMonth = pkg.pricingFor(1);
    assertThat(oneMonth.months()).isEqualTo(1);
    assertThat(oneMonth.sessions()).isEqualTo(10);
    assertThat(oneMonth.validityDays()).isEqualTo(30);
    assertThat(oneMonth.listPriceVnd()).isEqualTo(1_000_000L);
    assertThat(oneMonth.discountPercent()).isZero();
    assertThat(oneMonth.finalPriceVnd()).isEqualTo(1_000_000L);

    CoursePackage.Pricing threeMonths = pkg.pricingFor(3);
    assertThat(threeMonths.months()).isEqualTo(3);
    assertThat(threeMonths.sessions()).isEqualTo(30);
    assertThat(threeMonths.validityDays()).isEqualTo(90);
    assertThat(threeMonths.listPriceVnd()).isEqualTo(3_000_000L);
    assertThat(threeMonths.discountPercent()).isEqualTo(10);
    assertThat(threeMonths.finalPriceVnd()).isEqualTo(2_700_000L);

    assertCode(() -> pkg.pricingFor(0), ErrorCode.VALIDATION_FAILED);
    assertCode(() -> pkg.pricingFor(4), ErrorCode.VALIDATION_FAILED);

    Enrollment e = Enrollment.selfEnroll(UUID.randomUUID(), pkg, null, 3);
    assertThat(e.getDurationMonths()).isEqualTo(3);
    assertThat(e.getSessionsTotal()).isEqualTo(30);
    assertThat(e.getValidityDays()).isEqualTo(90);
    assertThat(e.getPriceVnd()).isEqualTo(2_700_000L);

    // đổi bậc giảm giá sau khi tạo ghi danh không ảnh hưởng ghi danh đã có
    pkg.setDiscountTiers(List.of(new PackageDiscountTier(3, 50)));
    assertThat(e.getPriceVnd()).isEqualTo(2_700_000L);
  }

  private static Enrollment enrollment(int sessions) {
    return new Enrollment(
        UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), sessions, 45, 90, 1_200_000L);
  }

  private static Enrollment selfPending() {
    return Enrollment.selfEnroll(
        UUID.randomUUID(),
        new CoursePackage(UUID.randomUUID(), "Gói", 6, 45, 90, 1_000_000L),
        null);
  }

  private static Enrollment active(int sessions) {
    Enrollment e = enrollment(sessions);
    e.activate(NOW);
    return e;
  }

  private static void assertCode(Runnable action, ErrorCode code) {
    assertThatThrownBy(action::run)
        .isInstanceOf(BusinessException.class)
        .extracting(ex -> ((BusinessException) ex).code())
        .isEqualTo(code);
  }
}
