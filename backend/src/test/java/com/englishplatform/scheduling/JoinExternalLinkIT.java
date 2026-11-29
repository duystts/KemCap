package com.englishplatform.scheduling;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.identity.Role;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Link phòng họp ngoài (FR-012 của 001, R-23, NFR-SEC-15): với {@code
 * app.providers.video=external-link}, chỉ hai người của buổi nhận link và chỉ trong khung giờ mở
 * phòng; link chỉ nhận {@code https://}.
 */
@TestPropertySource(properties = "app.providers.video=external-link")
class JoinExternalLinkIT extends SchedulingTestSupport {

  static final String LINK = "https://meet.google.com/abc-defg-hij";

  @Test
  void participantsGetExternalLinkOnlyInsideRoomWindow() throws Exception {
    Setup s = setup(12);
    Instant startsAt = at(2, 10, 0);
    UUID session = bookOk(s.student(), s.enrollmentId(), startsAt);
    setLink(s.teacher(), s.teacher().id(), LINK).andExpect(status().isOk());

    clock.set(startsAt.minus(Duration.ofMinutes(10)));
    join(s.student(), session)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.kind").value("EXTERNAL"))
        .andExpect(jsonPath("$.url").value(LINK));
    join(s.teacher(), session)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.kind").value("EXTERNAL"))
        .andExpect(jsonPath("$.url").value(LINK));

    // người ngoài buổi không thấy link (404, không lộ buổi tồn tại); giáo vụ không vào phòng
    join(user(Role.TEACHER), session).andExpect(status().isNotFound());
    join(user(Role.STUDENT), session).andExpect(status().isNotFound());
    join(s.admin(), session).andExpect(status().isForbidden());

    // ngoài khung giờ → ROOM_NOT_OPEN, không trả link
    clock.set(startsAt.minus(Duration.ofMinutes(11)));
    join(s.student(), session)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ROOM_NOT_OPEN"))
        .andExpect(jsonPath("$.url").doesNotExist());
    clock.set(startsAt.plus(Duration.ofMinutes(45 + 15)));
    join(s.teacher(), session)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ROOM_NOT_OPEN"));
  }

  @Test
  void missingLinkIsConflictAndAdminCanClearIt() throws Exception {
    Setup s = setup(12);
    Instant startsAt = at(2, 11, 0);
    UUID session = bookOk(s.student(), s.enrollmentId(), startsAt);
    clock.set(startsAt);

    join(s.student(), session)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("MEETING_URL_MISSING"));

    setLink(s.admin(), s.teacher().id(), LINK)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.meetingUrl").value(LINK));
    join(s.student(), session).andExpect(status().isOk());

    call(put(meetingUrlPath(s.teacher().id())), s.admin(), "{\"meetingUrl\":null}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.meetingUrl").doesNotExist());
    join(s.teacher(), session)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("MEETING_URL_MISSING"));
  }

  @Test
  void meetingUrlMustBeHttpsAndOnlyAdminOrTheTeacherCanSetIt() throws Exception {
    Setup s = setup(1);
    UUID teacher = s.teacher().id();

    for (String bad :
        new String[] {
          "http://meet.google.com/abc",
          "javascript:alert(1)",
          "HTTPS//meet.google.com",
          "https://",
          "https://meet.google.com/a b",
          "https://meet.google.com/" + "a".repeat(480)
        }) {
      setLink(s.teacher(), teacher, bad)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    setLink(user(Role.TEACHER), teacher, LINK).andExpect(status().isNotFound());
    setLink(s.student(), teacher, LINK).andExpect(status().isForbidden());
    setLink(s.teacher(), teacher, LINK).andExpect(status().isOk());

    // hồ sơ giáo viên trả meetingUrl cho giáo vụ và chính giáo viên đó
    call(get("/api/v1/teachers/" + teacher + "/profile"), s.teacher())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.meetingUrl").value(LINK));
    call(get("/api/v1/teachers/" + teacher + "/profile"), s.admin())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.meetingUrl").value(LINK));
    call(get("/api/v1/teachers/" + teacher + "/profile"), user(Role.TEACHER))
        .andExpect(status().isNotFound());

    // sửa hồ sơ (bio…) không xóa link
    call(put("/api/v1/teachers/" + teacher + "/profile"), s.teacher(), "{\"bio\":\"Xin chào\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.meetingUrl").value(LINK));
  }

  private static String meetingUrlPath(UUID teacherId) {
    return "/api/v1/teachers/" + teacherId + "/meeting-url";
  }

  private ResultActions setLink(TestUser as, UUID teacherId, String url) throws Exception {
    return call(put(meetingUrlPath(teacherId)), as, "{\"meetingUrl\":\"" + url + "\"}");
  }

  private ResultActions join(TestUser as, UUID session) throws Exception {
    return call(post("/api/v1/sessions/" + session + "/join"), as);
  }
}
