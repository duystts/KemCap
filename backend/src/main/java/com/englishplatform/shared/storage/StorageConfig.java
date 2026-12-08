package com.englishplatform.shared.storage;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Bật {@link StorageProperties} cho adapter lưu tệp. */
@Configuration
@EnableConfigurationProperties(StorageProperties.class)
class StorageConfig {}
