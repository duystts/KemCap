package com.englishplatform.shared.storage;

/** Kết quả ghi tệp: key đã lưu, số byte thật và loại nội dung. */
public record StoredFile(String key, long size, String contentType) {}
