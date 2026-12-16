package com.englishplatform.scheduling.internal.video;

import com.englishplatform.scheduling.VideoRoomProvider;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * Adapter điều phối phòng học video theo cài đặt runtime ({@link VideoSettingService}): cho phép
 * Admin chuyển đổi giữa LiveKit và link phòng họp ngoài ngay trên giao diện mà không cần khởi động
 * lại server.
 */
@Primary
@Component
class DelegatingVideoRoomProvider implements VideoRoomProvider {

  private final VideoSettingService settings;
  private final LiveKitVideoRoomProvider liveKit;
  private final ExternalLinkVideoRoomProvider externalLink;
  private final FakeVideoRoomProvider fake;

  DelegatingVideoRoomProvider(
      VideoSettingService settings,
      LiveKitVideoRoomProvider liveKit,
      ExternalLinkVideoRoomProvider externalLink,
      FakeVideoRoomProvider fake) {
    this.settings = settings;
    this.liveKit = liveKit;
    this.externalLink = externalLink;
    this.fake = fake;
  }

  @Override
  public JoinInfo issueJoin(
      UUID sessionId,
      UUID teacherId,
      UUID userId,
      String displayName,
      ParticipantRole role,
      Instant validUntil) {
    VideoRoomProvider target =
        switch (settings.effectiveProvider()) {
          case LIVEKIT -> liveKit;
          case EXTERNAL_LINK -> externalLink;
          case FAKE -> fake;
        };
    return target.issueJoin(sessionId, teacherId, userId, displayName, role, validUntil);
  }
}
