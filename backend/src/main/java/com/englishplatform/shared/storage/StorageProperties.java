package com.englishplatform.shared.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code app.storage.local-dir}: thư mục gốc của adapter {@code local}, mặc định {@code
 * ./data/files}.
 */
@ConfigurationProperties("app.storage")
public record StorageProperties(String localDir) {

  public StorageProperties {
    if (localDir == null || localDir.isBlank()) {
      localDir = "./data/files";
    }
  }
}
