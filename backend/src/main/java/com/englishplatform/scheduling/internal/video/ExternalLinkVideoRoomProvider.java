package com.englishplatform.scheduling.internal.video;

import com.englishplatform.catalog.TeacherDirectory;
import com.englishplatform.scheduling.VideoRoomProvider;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.time.Instant;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Adapter link phòng họp ngoài (R-23, FR-012 của 001): trả link Google Meet/Zoom… giáo viên của
 * buổi đã nhập trong hồ sơ. {@code JoinService} đã kiểm người tham gia và khung giờ trước khi gọi,
 * nên link chỉ đến tay hai người của buổi trong khung giờ mở phòng (NFR-SEC-15).
 */
@Component
@ConditionalOnProperty(name = "app.providers.video", havingValue = "external-link")
class ExternalLinkVideoRoomProvider implements VideoRoomProvider {

  private final TeacherDirectory teachers;

  ExternalLinkVideoRoomProvider(TeacherDirectory teachers) {
    this.teachers = teachers;
  }

  @Override
  public JoinInfo issueJoin(
      UUID sessionId,
      UUID teacherId,
      UUID userId,
      String displayName,
      ParticipantRole role,
      Instant validUntil) {
    return teachers
        .meetingUrl(teacherId)
        .map(JoinInfo::external)
        .orElseThrow(() -> new BusinessException(ErrorCode.MEETING_URL_MISSING));
  }
}
