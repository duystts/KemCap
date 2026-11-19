package com.englishplatform.learning.internal.test.authoring;

/**
 * Một lỗi chặn xuất bản (FR-S12): {@code path} dạng {@code groups[1].questions[0].options[2]} để
 * trình soạn nhảy tới đúng chỗ, {@code code} là mã máy đọc, {@code message} tiếng Việt.
 */
public record ValidationIssue(String path, String code, String message) {}
