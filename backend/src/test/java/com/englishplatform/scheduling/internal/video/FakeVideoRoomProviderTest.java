package com.englishplatform.scheduling.internal.video;

import static org.assertj.core.api.Assertions.assertThat;

import com.englishplatform.scheduling.VideoRoomProvider.JoinInfo;
import com.englishplatform.scheduling.VideoRoomProvider.JoinKind;
import com.englishplatform.scheduling.VideoRoomProvider.ParticipantRole;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Adapter {@code fake} giữ kiểu phòng tích hợp (R-23). */
class FakeVideoRoomProviderTest {

  @Test
  void fakeRoomIsEmbedded() {
    UUID session = UUID.randomUUID();
    JoinInfo info =
        new FakeVideoRoomProvider()
            .issueJoin(
                session,
                UUID.randomUUID(),
                UUID.randomUUID(),
                "A",
                ParticipantRole.STUDENT,
                Instant.now());
    assertThat(info.kind()).isEqualTo(JoinKind.EMBEDDED);
    assertThat(info.url()).isNull();
    assertThat(info.roomName()).isEqualTo("session-" + session);
  }
}
