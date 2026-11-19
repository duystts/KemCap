package com.englishplatform.learning;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.identity.Role;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Test đầu vào công khai (FR-S15, S-US2.14): chỉ bài đã xuất bản, mục đích có Test đầu vào. */
class PlacementSettingIT extends TestAuthoringSupport {

  TestUser admin;

  @BeforeEach
  void setUp() throws Exception {
    admin = user(Role.ADMIN);
  }

  @AfterEach
  void clear() throws Exception {
    call(put("/api/v1/placement/setting"), admin, "{\"testId\":null}");
  }

  private void setRejected(UUID testId) throws Exception {
    call(put("/api/v1/placement/setting"), admin, "{\"testId\":\"" + testId + "\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  @Test
  void draftUnpublishedTeachingOrMissingAreRejected() throws Exception {
    setRejected(createTest(admin, "PLACEMENT"));
    setRejected(publishedTest(admin, "TEACHING"));
    setRejected(UUID.randomUUID());

    UUID unpublished = publishedTest(admin, "PLACEMENT");
    call(post("/api/v1/tests/" + unpublished + "/unpublish"), admin).andExpect(status().isOk());
    setRejected(unpublished);
  }

  @Test
  void publishedPlacementOrBothIsSavedAndCanBeCleared() throws Exception {
    UUID placement = publishedTest(admin, "PLACEMENT");
    String title = read(call(get("/api/v1/tests/" + placement), admin), "$.title");
    call(put("/api/v1/placement/setting"), admin, "{\"testId\":\"" + placement + "\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.testId").value(placement.toString()));
    call(get("/api/v1/placement/setting"), admin)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.testId").value(placement.toString()))
        .andExpect(jsonPath("$.testTitle").value(title));

    // bài khác thay bài cũ: tối đa một bài công khai
    UUID both = publishedTest(admin, "BOTH");
    call(put("/api/v1/placement/setting"), admin, "{\"testId\":\"" + both + "\"}")
        .andExpect(status().isOk());
    call(get("/api/v1/placement/setting"), admin)
        .andExpect(jsonPath("$.testId").value(both.toString()));

    call(put("/api/v1/placement/setting"), admin, "{\"testId\":null}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.testId").isEmpty());
    call(get("/api/v1/placement/setting"), admin)
        .andExpect(jsonPath("$.testId").isEmpty())
        .andExpect(jsonPath("$.testTitle").isEmpty());
  }

  /** Review U3 F1: bài riêng của giáo viên (dù BOTH, đã xuất bản) không làm test công khai được. */
  @Test
  void privateTeacherTestIsRejected() throws Exception {
    UUID privateBoth = publishedTest(user(Role.TEACHER), "BOTH");
    call(put("/api/v1/placement/setting"), admin, "{\"testId\":\"" + privateBoth + "\"}")
        .andExpect(status().is(422))
        .andExpect(jsonPath("$.code").value("TEST_INVALID"))
        .andExpect(jsonPath("$.issues[0].path").value("scope"))
        .andExpect(jsonPath("$.issues[0].code").value("PLACEMENT_SCOPE_NOT_LIBRARY"));
    call(get("/api/v1/placement/setting"), admin).andExpect(jsonPath("$.testId").isEmpty());
  }

  @Test
  void teacherCannotSetPlacement() throws Exception {
    call(put("/api/v1/placement/setting"), user(Role.TEACHER), "{\"testId\":null}")
        .andExpect(status().isForbidden());
  }
}
