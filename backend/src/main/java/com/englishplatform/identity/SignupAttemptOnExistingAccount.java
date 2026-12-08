package com.englishplatform.identity;

import java.util.UUID;

/** Có người đăng ký bằng email của một tài khoản đã có (002 spec M-5): báo chủ tài khoản. */
public record SignupAttemptOnExistingAccount(UUID userId) {}
