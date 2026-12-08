package com.englishplatform.identity.internal;

import com.englishplatform.identity.Role;
import com.englishplatform.identity.SignupSource;
import com.englishplatform.identity.UserDirectory;
import com.englishplatform.identity.UserStatus;
import com.englishplatform.identity.UserView;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class UserDirectoryImpl implements UserDirectory {

  private final UserAccountRepository users;
  private final InvitationService invitations;

  UserDirectoryImpl(UserAccountRepository users, InvitationService invitations) {
    this.users = users;
    this.invitations = invitations;
  }

  @Override
  public Optional<UserView> find(UUID userId) {
    return users.findById(userId).map(UserAccount::toView);
  }

  @Override
  public UserView requireActive(UUID userId, Role role) {
    return users
        .findById(userId)
        .filter(u -> u.getRole() == role && u.isActive())
        .map(UserAccount::toView)
        .orElseThrow(
            () ->
                BusinessException.validation(
                    role == Role.TEACHER ? "teacherId" : "userId",
                    "Người dùng không tồn tại, sai vai trò hoặc chưa kích hoạt"));
  }

  @Override
  public boolean isAnonymized(UUID userId) {
    return users.findById(userId).filter(UserAccount::isAnonymized).isPresent();
  }

  @Override
  public boolean isAwaitingGuardianConsent(UUID userId) {
    return users
        .findById(userId)
        .filter(
            u ->
                u.getStatus() == UserStatus.AWAITING_GUARDIAN_CONSENT
                    || invitations.missingGuardianConsent(u))
        .isPresent();
  }

  @Override
  public void requireNotAnonymized(UUID userId) {
    if (isAnonymized(userId)) {
      throw new BusinessException(ErrorCode.ANONYMIZED);
    }
  }

  @Override
  public List<UserView> findAdmins() {
    return users.findByRoleAndStatus(Role.ADMIN, UserStatus.ACTIVE).stream()
        .map(UserAccount::toView)
        .toList();
  }

  @Override
  public Optional<UserView> findByEmail(String email) {
    return users.findByEmailIgnoreCase(email == null ? "" : email.trim()).map(UserAccount::toView);
  }

  @Override
  public List<UserView> findAll(Collection<UUID> userIds) {
    return users.findAllById(userIds).stream().map(UserAccount::toView).toList();
  }

  @Override
  public List<UserView> search(Role role, UserStatus status, SignupSource source, String q) {
    return users.search(role, status, source, UserAccountRepository.likePattern(q)).stream()
        .map(UserAccount::toView)
        .toList();
  }
}
