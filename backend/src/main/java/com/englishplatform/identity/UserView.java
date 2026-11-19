package com.englishplatform.identity;

import java.util.UUID;

/** Thông tin người dùng mà module khác được đọc qua {@link UserDirectory}. */
public record UserView(
    UUID id,
    String email,
    String fullName,
    Role role,
    UserStatus status,
    String timezone,
    boolean anonymized,
    SignupSource signupSource) {

  public UserView(
      UUID id,
      String email,
      String fullName,
      Role role,
      UserStatus status,
      String timezone,
      boolean anonymized) {
    this(id, email, fullName, role, status, timezone, anonymized, SignupSource.ADMIN);
  }

  public UserView(
      UUID id, String email, String fullName, Role role, UserStatus status, String timezone) {
    this(id, email, fullName, role, status, timezone, false);
  }
}
