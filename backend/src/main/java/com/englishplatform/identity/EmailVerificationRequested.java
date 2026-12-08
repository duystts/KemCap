package com.englishplatform.identity;

import java.util.UUID;

/**
 * Cần gửi email xác thực (002 FR-S02). {@code rawToken} là token thô, chỉ để dựng link; {@code
 * tokenId} là id bản ghi {@code auth_token}, dùng làm khóa chống trùng.
 */
public record EmailVerificationRequested(
    UUID userId, String email, String fullName, UUID tokenId, String rawToken) {}
