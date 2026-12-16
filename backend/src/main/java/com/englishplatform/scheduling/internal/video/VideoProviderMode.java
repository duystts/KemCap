package com.englishplatform.scheduling.internal.video;

import java.util.Locale;

/** Chế độ phòng học video được hỗ trợ. */
public enum VideoProviderMode {
  LIVEKIT,
  EXTERNAL_LINK,
  FAKE;

  public static VideoProviderMode fromConfig(String raw) {
    if (raw == null || raw.isBlank()) {
      return LIVEKIT;
    }
    return switch (raw.trim().toLowerCase(Locale.ROOT)) {
      case "livekit" -> LIVEKIT;
      case "external-link", "external_link" -> EXTERNAL_LINK;
      case "fake" -> FAKE;
      default -> throw new IllegalStateException("app.providers.video không hợp lệ: " + raw);
    };
  }
}
