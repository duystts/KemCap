package com.englishplatform.identity.internal;

import com.englishplatform.identity.Role;
import com.englishplatform.identity.SignupSource;
import com.englishplatform.identity.UserDeactivated;
import com.englishplatform.identity.UserDeactivationGuard;
import com.englishplatform.identity.UserStatus;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Giáo vụ quản lý người dùng (FR-002, FR-004, FR-030): tạo + gửi lời mời, ngừng/kích hoạt lại, gửi
 * lại lời mời. Học viên dưới mốc tuổi được tạo ở {@code AWAITING_GUARDIAN_CONSENT}, chưa gửi mời.
 */
@Service
public class UserAdminService {

  private final UserAccountRepository users;
  private final PolicyConsentRepository policyConsents;
  private final InvitationService invitations;
  private final AuthService authService;
  private final List<UserDeactivationGuard> deactivationGuards;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  UserAdminService(
      UserAccountRepository users,
      PolicyConsentRepository policyConsents,
      InvitationService invitations,
      AuthService authService,
      List<UserDeactivationGuard> deactivationGuards,
      ApplicationEventPublisher events,
      Clock clock) {
    this.users = users;
    this.policyConsents = policyConsents;
    this.invitations = invitations;
    this.authService = authService;
    this.deactivationGuards = deactivationGuards;
    this.events = events;
    this.clock = clock;
  }

  /** Các lần đồng ý chính sách, phục vụ bản tóm tắt dữ liệu cá nhân (FR-031). */
  @Transactional(readOnly = true)
  public List<PolicyConsent> policyConsents(UUID userId) {
    users.findById(userId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
    return policyConsents.findByUserIdOrderByAcceptedAtDesc(userId);
  }

  public record NewUser(
      String email, String fullName, Role role, String phone, LocalDate dateOfBirth) {}

  @Transactional(readOnly = true)
  public List<UserAccount> list(Role role, UserStatus status, SignupSource source, String q) {
    return users.search(role, status, source, UserAccountRepository.likePattern(q));
  }

  @Transactional(readOnly = true)
  public UserAccount get(UUID id) {
    return users.findById(id).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
  }

  @Transactional
  public UserAccount create(NewUser request) {
    if (request.role() == Role.STUDENT && request.dateOfBirth() == null) {
      throw BusinessException.validation("dateOfBirth", "Ngày sinh bắt buộc với học viên");
    }
    if (request.dateOfBirth() != null
        && !request
            .dateOfBirth()
            .isBefore(
                clock.instant().atZone(ZoneId.of(UserAccount.DEFAULT_TIMEZONE)).toLocalDate())) {
      throw BusinessException.validation("dateOfBirth", "Ngày sinh phải trước hôm nay");
    }
    // 002 R-10: trỏ tới hồ sơ hiện có (vd. học viên đã tự đăng ký) thay vì tạo trùng
    users
        .findByEmailIgnoreCase(request.email().trim())
        .ifPresent(
            existing -> {
              throw new BusinessException(ErrorCode.EMAIL_TAKEN)
                  .withDetail("existingUserId", existing.getId());
            });
    UserAccount user =
        new UserAccount(
            request.email(),
            request.fullName(),
            request.role(),
            request.dateOfBirth(),
            UserStatus.INVITED);
    user.updateProfile(null, request.phone(), null);
    if (invitations.needsGuardianConsent(user)) {
      // chưa gửi mời cho tới khi giáo vụ ghi nhận đồng ý của người giám hộ (U7)
      user.setStatus(UserStatus.AWAITING_GUARDIAN_CONSENT);
      return users.save(user);
    }
    users.save(user);
    invitations.issueInvite(user);
    return user;
  }

  /**
   * {@code INACTIVE}: hỏi mọi {@link UserDeactivationGuard}, thu hồi refresh token, phát {@link
   * UserDeactivated}. {@code ACTIVE}: kích hoạt lại (về {@code INVITED} nếu chưa từng đặt mật
   * khẩu).
   */
  @Transactional
  public UserAccount changeStatus(UUID id, UUID actorId, UserStatus target) {
    UserAccount user = get(id);
    if (user.isAnonymized()) {
      throw new BusinessException(ErrorCode.ANONYMIZED);
    }
    switch (target) {
      case INACTIVE -> {
        if (id.equals(actorId)) {
          throw BusinessException.validation("status", "Không thể tự ngừng kích hoạt chính mình");
        }
        if (user.getStatus() == UserStatus.INACTIVE) {
          return user;
        }
        if (user.getStatus() == UserStatus.PENDING_EMAIL_VERIFICATION) {
          // review U2 F1: kích hoạt lại sẽ bỏ qua bước xác thực email; tài khoản chưa xác thực
          // không đăng nhập được nên không cần ngừng
          throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION);
        }
        deactivationGuards.forEach(guard -> guard.check(user.getId(), user.getRole()));
        user.setStatus(UserStatus.INACTIVE);
        authService.revokeAll(user.getId());
        events.publishEvent(new UserDeactivated(user.getId(), user.getRole()));
      }
      case ACTIVE -> {
        if (user.getStatus() != UserStatus.INACTIVE) {
          throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION);
        }
        user.setStatus(reactivatedStatus(user));
      }
      default ->
          throw BusinessException.validation("status", "Chỉ chuyển được sang ACTIVE hoặc INACTIVE");
    }
    return user;
  }

  @Transactional
  public void resendInvite(UUID id) {
    UserAccount user = get(id);
    if (user.getStatus() == UserStatus.AWAITING_GUARDIAN_CONSENT) {
      throw new BusinessException(ErrorCode.GUARDIAN_CONSENT_REQUIRED);
    }
    if (user.getStatus() != UserStatus.INVITED) {
      throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION);
    }
    invitations.issueInvite(user);
  }

  /**
   * Quay về bước còn thiếu, không vòng qua đồng ý người giám hộ (FR-030). Kiểm đồng ý trước mật
   * khẩu: tài khoản tự đăng ký đã có mật khẩu ngay từ lúc đăng ký (review U2 F1).
   */
  private UserStatus reactivatedStatus(UserAccount user) {
    if (invitations.missingGuardianConsent(user)) {
      return UserStatus.AWAITING_GUARDIAN_CONSENT;
    }
    return user.getPasswordHash() != null ? UserStatus.ACTIVE : UserStatus.INVITED;
  }
}
