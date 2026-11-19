package com.englishplatform.identity;

/** Trạng thái tài khoản — data-model.md module identity. */
public enum UserStatus {
  AWAITING_GUARDIAN_CONSENT,
  INVITED,
  ACTIVE,
  INACTIVE,
  /** 002: tự đăng ký, chưa bấm link xác thực email. */
  PENDING_EMAIL_VERIFICATION
}
