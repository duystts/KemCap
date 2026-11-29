package com.englishplatform.scheduling.internal.video;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.englishplatform.catalog.TeacherDirectory;
import com.englishplatform.scheduling.VideoRoomProvider.JoinInfo;
import com.englishplatform.scheduling.VideoRoomProvider.JoinKind;
import com.englishplatform.scheduling.VideoRoomProvider.ParticipantRole;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Adapter {@code external-link} (R-23): trả link phòng họp của giáo viên buổi đó. */
class ExternalLinkVideoRoomProviderTest {

  TeacherDirectory teachers = mock(TeacherDirectory.class);
  ExternalLinkVideoRoomProvider provider = new ExternalLinkVideoRoomProvider(teachers);

  UUID session = UUID.randomUUID();
  UUID teacher = UUID.randomUUID();
  UUID student = UUID.randomUUID();
  Instant until = Instant.parse("2026-11-25T13:00:00Z");

  @Test
  void returnsTeacherLinkAsExternalForBothParticipants() {
    when(teachers.meetingUrl(teacher)).thenReturn(Optional.of("https://meet.google.com/abc"));

    JoinInfo forStudent =
        provider.issueJoin(session, teacher, student, "Học viên", ParticipantRole.STUDENT, until);
    JoinInfo forTeacher =
        provider.issueJoin(session, teacher, teacher, "Giáo viên", ParticipantRole.TEACHER, until);

    assertThat(forStudent.kind()).isEqualTo(JoinKind.EXTERNAL);
    assertThat(forStudent.url()).isEqualTo("https://meet.google.com/abc");
    assertThat(forStudent.token()).isNull();
    assertThat(forStudent.serverUrl()).isNull();
    assertThat(forTeacher).isEqualTo(forStudent);
  }

  @Test
  void missingLinkIsMeetingUrlMissing() {
    when(teachers.meetingUrl(teacher)).thenReturn(Optional.empty());

    assertThatThrownBy(
            () ->
                provider.issueJoin(
                    session, teacher, student, "Học viên", ParticipantRole.STUDENT, until))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).code())
        .isEqualTo(ErrorCode.MEETING_URL_MISSING);
  }
}
