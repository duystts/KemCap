package com.englishplatform.scheduling;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Cài đặt chế độ phòng học video trên UI cho Admin: chuyển đổi runtime giữa mặc định env và link
 * phòng họp ngoài mà không cần khởi động lại server.
 */
class VideoSettingIT extends SchedulingTestSupport {

  private static final String PATH = "/api/v1/scheduling/video-setting";
  private static final String LINK = "https://meet.google.com/kem-cap-demo";

  @Test
  void adminCanToggleVideoProviderAtRuntimeAndNonAdminIsForbidden() throws Exception {
    Setup s = setup(4);
    Instant startsAt = at(2, 10, 0);
    UUID session = bookOk(s.student(), s.enrollmentId(), startsAt);
    call(
            put("/api/v1/teachers/" + s.teacher().id() + "/meeting-url"),
            s.teacher(),
            "{\"meetingUrl\":\"" + LINK + "\"}")
        .andExpect(status().isOk());

    // Giáo viên / học viên không được xem hoặc sửa cài đặt
    call(get(PATH), s.teacher()).andExpect(status().isForbidden());
    call(get(PATH), s.student()).andExpect(status().isForbidden());
    call(put(PATH), s.teacher(), "{\"provider\":\"EXTERNAL_LINK\"}")
        .andExpect(status().isForbidden());

    // Mặc định trong test profile là FAKE (chưa ghi đè trong DB)
    call(get(PATH), s.admin())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.provider").value("FAKE"))
        .andExpect(jsonPath("$.configuredInDb").value(false))
        .andExpect(jsonPath("$.envDefault").value("FAKE"))
        .andExpect(jsonPath("$.livekitConfigured").value(false));

    // Khi LiveKit chưa cấu hình env → từ chối chuyển sang LIVEKIT
    call(put(PATH), s.admin(), "{\"provider\":\"LIVEKIT\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

    // Chuyển sang EXTERNAL_LINK → vào phòng trả về EXTERNAL link ngay lập tức
    call(put(PATH), s.admin(), "{\"provider\":\"EXTERNAL_LINK\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.provider").value("EXTERNAL_LINK"))
        .andExpect(jsonPath("$.configuredInDb").value(true));

    clock.set(startsAt);
    call(post("/api/v1/sessions/" + session + "/join"), s.student())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.kind").value("EXTERNAL"))
        .andExpect(jsonPath("$.url").value(LINK));

    // Đưa về mặc định env (null) → quay lại FAKE (EMBEDDED)
    call(put(PATH), s.admin(), "{\"provider\":null}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.provider").value("FAKE"))
        .andExpect(jsonPath("$.configuredInDb").value(false));

    call(post("/api/v1/sessions/" + session + "/join"), s.student())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.kind").value("EMBEDDED"));
  }
}
