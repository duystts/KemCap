package com.englishplatform.scheduling;

import java.time.Instant;
import java.util.UUID;

/**
 * Port phòng học video (constitution II). Adapter chọn bằng {@code app.providers.video}: {@code
 * livekit}, {@code fake} (phòng tích hợp, {@link JoinKind#EMBEDDED}) hoặc {@code external-link}
 * (link phòng họp ngoài của giáo viên, {@link JoinKind#EXTERNAL} — R-23).
 */
public interface VideoRoomProvider {

  /**
   * Cấp lối vào phòng cho {@code userId}. Bên gọi đã kiểm người tham gia và khung giờ. {@code
   * teacherId} là giáo viên của buổi (adapter link ngoài dùng link của giáo viên này).
   */
  JoinInfo issueJoin(
      UUID sessionId,
      UUID teacherId,
      UUID userId,
      String displayName,
      ParticipantRole role,
      Instant validUntil);

  enum ParticipantRole {
    TEACHER,
    STUDENT
  }

  /** {@code EMBEDDED}: phòng trên website; {@code EXTERNAL}: mở {@code url} ở thẻ mới. */
  enum JoinKind {
    EMBEDDED,
    EXTERNAL
  }

  /**
   * Lối vào phòng. {@code EMBEDDED} có {@code serverUrl}, {@code token}, {@code roomName}; {@code
   * EXTERNAL} chỉ có {@code url}.
   */
  record JoinInfo(JoinKind kind, String url, String serverUrl, String token, String roomName) {

    public static JoinInfo embedded(String serverUrl, String token, String roomName) {
      return new JoinInfo(JoinKind.EMBEDDED, null, serverUrl, token, roomName);
    }

    public static JoinInfo external(String url) {
      return new JoinInfo(JoinKind.EXTERNAL, url, null, null, null);
    }
  }
}
