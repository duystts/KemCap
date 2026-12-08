package com.englishplatform.identity;

import java.util.UUID;

/** Tài khoản tự đăng ký dưới mốc tuổi vừa xác thực email, chờ giáo vụ ghi đồng ý (002 FR-S04). */
public record GuardianConsentPending(UUID userId) {}
