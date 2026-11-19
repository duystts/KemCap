package com.englishplatform.identity;

import java.util.UUID;

/**
 * Tài khoản tự đăng ký chuyển sang {@code ACTIVE}; {@code viaGuardianConsent=true} khi giáo vụ vừa
 * ghi đồng ý của người giám hộ (002 FR-S04).
 */
public record SelfSignupActivated(UUID userId, boolean viaGuardianConsent) {}
