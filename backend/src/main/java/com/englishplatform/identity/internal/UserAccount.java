package com.englishplatform.identity.internal;

import com.englishplatform.identity.Role;
import com.englishplatform.identity.SignupSource;
import com.englishplatform.identity.UserStatus;
import com.englishplatform.identity.UserView;
import com.englishplatform.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneId;

@Entity
@Table(name = "user_account")
public class UserAccount extends BaseEntity {

  public static final String DEFAULT_TIMEZONE = "Asia/Ho_Chi_Minh";

  @Column(nullable = false)
  private String email;

  @Column(name = "password_hash")
  private String passwordHash;

  @Column(name = "full_name", nullable = false)
  private String fullName;

  private String phone;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private Role role;

  @Column(nullable = false)
  private String timezone = DEFAULT_TIMEZONE;

  @Column(name = "date_of_birth")
  private LocalDate dateOfBirth;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private UserStatus status;

  @Column(name = "last_login_at")
  private Instant lastLoginAt;

  @Column(name = "anonymized_at")
  private Instant anonymizedAt;

  /** 002: tài khoản do giáo vụ tạo hay tự đăng ký (FR-S06). */
  @Enumerated(EnumType.STRING)
  @Column(name = "signup_source", nullable = false)
  private SignupSource signupSource = SignupSource.ADMIN;

  /**
   * 002: lúc tự đăng ký (lần gần nhất khi đăng ký lại lúc chưa xác thực). Mốc tính tuổi dưới 16 cho
   * tài khoản tự đăng ký (FR-S04, T251); {@code null} với tài khoản do giáo vụ tạo.
   */
  @Column(name = "registered_at")
  private Instant registeredAt;

  /** Request đọc hồ sơ trước lúc ẩn danh hóa không được ghi đè định danh trở lại (FR-031). */
  @Version private long version;

  protected UserAccount() {}

  public UserAccount(
      String email, String fullName, Role role, LocalDate dateOfBirth, UserStatus status) {
    this.email = email.trim().toLowerCase();
    this.fullName = fullName.trim();
    this.role = role;
    this.dateOfBirth = role == Role.STUDENT ? dateOfBirth : null;
    this.status = status;
  }

  /**
   * Học viên tự đăng ký (002 FR-S01): có mật khẩu ngay, chờ bấm link xác thực email. Đồng ý chính
   * sách ghi riêng ở {@code policy_consent} trong cùng giao dịch.
   */
  public static UserAccount selfRegistered(
      String email,
      String fullName,
      LocalDate dateOfBirth,
      String phone,
      String timezone,
      String passwordHash,
      Instant registeredAt) {
    UserAccount user =
        new UserAccount(
            email, fullName, Role.STUDENT, dateOfBirth, UserStatus.PENDING_EMAIL_VERIFICATION);
    user.signupSource = SignupSource.SELF;
    user.passwordHash = passwordHash;
    user.registeredAt = registeredAt;
    user.updateProfile(null, phone == null ? "" : phone, timezone);
    return user;
  }

  /** Đăng ký lại khi chưa xác thực: dữ liệu mới thay dữ liệu cũ (002 spec M-5). */
  public void overwritePendingRegistration(
      String fullName,
      LocalDate dateOfBirth,
      String phone,
      String passwordHash,
      Instant registeredAt) {
    requireStatus(UserStatus.PENDING_EMAIL_VERIFICATION);
    this.registeredAt = registeredAt;
    this.fullName = fullName.trim();
    this.dateOfBirth = dateOfBirth;
    this.phone = phone == null || phone.isBlank() ? null : phone.trim();
    this.passwordHash = passwordHash;
  }

  /** Bấm link xác thực: đủ tuổi thì {@code ACTIVE}, chưa đủ thì chờ đồng ý người giám hộ. */
  public void verifyEmail(boolean needsGuardianConsent) {
    requireStatus(UserStatus.PENDING_EMAIL_VERIFICATION);
    this.status = needsGuardianConsent ? UserStatus.AWAITING_GUARDIAN_CONSENT : UserStatus.ACTIVE;
  }

  /** Giáo vụ ghi đồng ý cho tài khoản tự đăng ký: dùng mật khẩu đã đặt, không cần lời mời. */
  public void activateAfterGuardianConsent() {
    if (signupSource != SignupSource.SELF) {
      throw new IllegalStateException("Chỉ áp dụng cho tài khoản tự đăng ký");
    }
    requireStatus(UserStatus.AWAITING_GUARDIAN_CONSENT);
    this.status = UserStatus.ACTIVE;
  }

  private void requireStatus(UserStatus expected) {
    if (status != expected) {
      throw new IllegalStateException("Trạng thái " + status + ", cần " + expected);
    }
  }

  public UserView toView() {
    return new UserView(
        getId(), email, fullName, role, status, timezone, isAnonymized(), signupSource);
  }

  public Instant getRegisteredAt() {
    return registeredAt;
  }

  /** Tuổi tròn tại ngày {@code now} theo múi giờ Việt Nam; rỗng nếu không có ngày sinh. */
  public Integer ageAt(Instant now) {
    if (dateOfBirth == null) {
      return null;
    }
    LocalDate today = now.atZone(ZoneId.of(DEFAULT_TIMEZONE)).toLocalDate();
    return Period.between(dateOfBirth, today).getYears();
  }

  public boolean isAnonymized() {
    return anonymizedAt != null;
  }

  public boolean isActive() {
    return status == UserStatus.ACTIVE;
  }

  public void activate(String passwordHash) {
    this.passwordHash = passwordHash;
    this.status = UserStatus.ACTIVE;
  }

  public void changePassword(String passwordHash) {
    this.passwordHash = passwordHash;
  }

  public void updateProfile(String fullName, String phone, String timezone) {
    if (fullName != null && !fullName.isBlank()) {
      this.fullName = fullName.trim();
    }
    if (phone != null) {
      this.phone = phone.isBlank() ? null : phone.trim();
    }
    if (timezone != null) {
      this.timezone = timezone;
    }
  }

  /** FR-031: ghi đè định danh, ngừng kích hoạt vĩnh viễn (data-model.md). Không khôi phục được. */
  public void anonymize(Instant now) {
    this.email = "anonymized+" + getId() + "@invalid";
    this.fullName = "Học viên đã ẩn danh";
    this.phone = null;
    this.dateOfBirth = null;
    this.passwordHash = null;
    this.status = UserStatus.INACTIVE;
    this.anonymizedAt = now;
  }

  public void setStatus(UserStatus status) {
    this.status = status;
  }

  public String getEmail() {
    return email;
  }

  public String getPasswordHash() {
    return passwordHash;
  }

  public String getFullName() {
    return fullName;
  }

  public String getPhone() {
    return phone;
  }

  public Role getRole() {
    return role;
  }

  public String getTimezone() {
    return timezone;
  }

  public LocalDate getDateOfBirth() {
    return dateOfBirth;
  }

  public UserStatus getStatus() {
    return status;
  }

  public Instant getLastLoginAt() {
    return lastLoginAt;
  }

  public Instant getAnonymizedAt() {
    return anonymizedAt;
  }

  public SignupSource getSignupSource() {
    return signupSource;
  }
}
