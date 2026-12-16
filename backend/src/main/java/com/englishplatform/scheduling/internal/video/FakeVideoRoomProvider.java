package com.englishplatform.scheduling.internal.video;

import com.englishplatform.scheduling.VideoRoomProvider;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Adapter giả cho test và chạy local không cần LiveKit. */
@Component
class FakeVideoRoomProvider implements VideoRoomProvider {

  @Override
  public JoinInfo issueJoin(
      UUID sessionId,
      UUID teacherId,
      UUID userId,
      String displayName,
      ParticipantRole role,
      Instant validUntil) {
    return JoinInfo.embedded(
        "ws://fake-video.local", "fake-token-" + userId, "session-" + sessionId);
  }
}
