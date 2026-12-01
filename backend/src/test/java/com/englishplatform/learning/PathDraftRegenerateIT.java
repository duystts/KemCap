package com.englishplatform.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.identity.Role;
import com.englishplatform.learning.internal.path.LearningPath;
import com.englishplatform.learning.internal.path.LearningPathRepository;
import com.englishplatform.learning.internal.path.Milestone;
import com.englishplatform.learning.internal.path.PathSpec;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * T040 (003 U3): bỏ bản nháp không ảnh hưởng lộ trình đang dùng; sinh lại từ lượt test đầu vào chấm
 * xong gần nhất (kể cả lượt đã sinh nháp — review-U2 F4), xác nhận thay, chưa có kết quả → 422, hai
 * lần sinh chen nhau → một 201 một 409 (P-1); danh sách nháp theo vai trò (FR-P17, review-U1 F8).
 */
class PathDraftRegenerateIT extends AssignmentTestSupport {

  @Autowired LearningPathRepository paths;

  // ---- bỏ bản nháp

  @Test
  void discardKeepsActivePathAndChecksVersion() throws Exception {
    Pair p = pair();
    UUID activeId =
        UUID.fromString(
            read(
                call(
                        post("/api/v1/students/" + p.student().id() + "/learning-path"),
                        p.teacher(),
                        "{\"title\":\"Đang dùng\",\"milestones\":[{\"title\":\"Chặng\","
                            + "\"topics\":[{\"title\":\"A\"}]}]}")
                    .andExpect(status().isCreated()),
                "$.id"));
    placement(p.admin(), false, false, 20);
    submitWrong(p.student());
    LearningPath draft = awaitDraft(p.student().id());
    awaitListenersDone(p.student().id());
    String url = "/api/v1/path-drafts/" + draft.getId();

    call(delete(url + "?version=" + (draft.getVersion() + 1)), p.teacher())
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
    call(delete(url), p.teacher()).andExpect(status().isConflict());
    assertThat(paths.findById(draft.getId())).isPresent();

    call(delete(url + "?version=" + draft.getVersion()), p.teacher())
        .andExpect(status().isNoContent());
    assertThat(paths.findById(draft.getId())).isEmpty();
    call(get("/api/v1/students/" + p.student().id() + "/learning-path"), p.student())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(activeId.toString()))
        .andExpect(jsonPath("$.title").value("Đang dùng"))
        .andExpect(jsonPath("$.version").value(0));
    // đã bỏ → 404
    call(delete(url + "?version=" + draft.getVersion()), p.teacher())
        .andExpect(status().isNotFound());
  }

  // ---- sinh lại

  @Test
  void regenerateFromLatestPlacementMatchesAutoDraftAndAsksBeforeReplacing() throws Exception {
    Pair p = pair();
    placement(p.admin(), false, false, 20);
    UUID attemptId = submitWrong(p.student());
    LearningPath auto = awaitDraft(p.student().id());
    awaitListenersDone(p.student().id());
    PathSpec autoTree = tree(auto.getId());
    String regenerate = "/api/v1/students/" + p.student().id() + "/path-draft";

    // đang có nháp, chưa xác nhận → 409 PATH_DRAFT_EXISTS, nháp giữ nguyên
    call(post(regenerate), p.teacher(), "{\"replace\":false}")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PATH_DRAFT_EXISTS"));
    assertThat(draftOf(p.student().id()).map(LearningPath::getId)).contains(auto.getId());

    // xác nhận → thay bằng nháp mới từ chính lượt đó (review-U2 F4), ghi người bấm
    String replaced =
        call(post(regenerate), p.admin(), "{\"replace\":true}")
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.sourceAttemptId").value(attemptId.toString()))
            .andExpect(jsonPath("$.generatedBy").value(p.admin().id().toString()))
            .andExpect(jsonPath("$.version").value(0))
            .andReturn()
            .getResponse()
            .getContentAsString();
    UUID replacedId = UUID.fromString(JsonPath.read(replaced, "$.id"));
    assertThat(replacedId).isNotEqualTo(auto.getId());
    assertThat(paths.findById(auto.getId())).isEmpty();
    assertThat(tree(replacedId)).isEqualTo(autoTree);

    // bỏ rồi sinh lại không cần xác nhận → 201, giống bản tự sinh lần đầu (US3 Independent Test)
    call(delete("/api/v1/path-drafts/" + replacedId + "?version=0"), p.teacher())
        .andExpect(status().isNoContent());
    String fresh =
        call(post(regenerate), p.teacher(), "{\"replace\":false}")
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.generatedBy").value(p.teacher().id().toString()))
            .andReturn()
            .getResponse()
            .getContentAsString();
    UUID freshId = UUID.fromString(JsonPath.read(fresh, "$.id"));
    assertThat(tree(freshId)).isEqualTo(autoTree);
    assertThat(
            supportJdbc.queryForObject(
                "select created_by from learning_path where id = ?", UUID.class, freshId))
        .isEqualTo(p.teacher().id());

    // sinh lại cũng báo giáo viên và giáo vụ như bản tự sinh (FR-P09)
    awaitListenersDone(p.student().id());
    assertThat(
            supportJdbc.queryForObject(
                "select count(*) from notification where user_id = ? and type = 'PATH_DRAFT_READY'",
                Long.class,
                p.teacher().id()))
        .isEqualTo(3L);

    // đã duyệt từ lượt gần nhất vẫn sinh lại được
    call(post("/api/v1/path-drafts/" + freshId + "/approve"), p.teacher(), "{\"version\":0}")
        .andExpect(status().isOk());
    call(post(regenerate), p.teacher(), "{\"replace\":false}")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.sourceAttemptId").value(attemptId.toString()));
  }

  @Test
  void regenerateWithoutCompletedPlacementIs422() throws Exception {
    Pair p = pair();
    String regenerate = "/api/v1/students/" + p.student().id() + "/path-draft";
    call(post(regenerate), p.teacher(), "{\"replace\":false}")
        .andExpect(status().isUnprocessableContent())
        .andExpect(jsonPath("$.code").value("NO_PLACEMENT_RESULT"));

    // chỉ có lượt chờ chấm tự luận (002 không có trạng thái hủy lượt — review-U1 F2)
    placement(p.admin(), true, false, 20);
    UUID attemptId = start(p.student());
    answerAllCorrectly(p.student(), attemptId);
    submit(p.student(), attemptId)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("AWAITING_GRADING"));
    call(post(regenerate), p.admin(), "{\"replace\":true}")
        .andExpect(status().isUnprocessableContent())
        .andExpect(jsonPath("$.code").value("NO_PLACEMENT_RESULT"));
    call(get(regenerate), p.teacher())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.latestPlacement").doesNotExist());
    assertThat(draftOf(p.student().id())).isEmpty();
  }

  @Test
  void concurrentRegenerationsCreateOneDraft() throws Exception {
    Pair p = pair();
    placement(p.admin(), false, false, 20);
    submitWrong(p.student());
    LearningPath auto = awaitDraft(p.student().id());
    awaitListenersDone(p.student().id());
    call(delete("/api/v1/path-drafts/" + auto.getId() + "?version=0"), p.teacher())
        .andExpect(status().isNoContent());
    String regenerate = "/api/v1/students/" + p.student().id() + "/path-draft";

    List<String[]> results =
        parallel(2, () -> call(post(regenerate), p.teacher(), "{\"replace\":false}"));

    assertThat(results.stream().map(r -> r[0]).sorted().toList()).containsExactly("201", "409");
    assertThat(results)
        .filteredOn(r -> r[0].equals("409"))
        .singleElement()
        .satisfies(r -> assertThat(r[1]).contains("PATH_DRAFT_EXISTS"));
    assertThat(
            supportJdbc.queryForObject(
                "select count(*) from learning_path where student_id = ? and status = 'DRAFT'",
                Long.class,
                p.student().id()))
        .isEqualTo(1L);
  }

  // ---- danh sách nháp (FR-P17)

  @Test
  void draftListIsScopedByRole() throws Exception {
    Pair p = pair();
    TestUser otherStudent = user(Role.STUDENT);
    enroll(p.admin(), user(Role.TEACHER), otherStudent);
    placement(p.admin(), false, false, 20);
    submitWrong(p.student());
    LearningPath mine = awaitDraft(p.student().id());
    submitWrong(otherStudent);
    LearningPath others = awaitDraft(otherStudent.id());

    String mineJson =
        call(get("/api/v1/path-drafts"), p.teacher())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].studentId").value(p.student().id().toString()))
            .andExpect(jsonPath("$[0].pathId").value(mine.getId().toString()))
            .andExpect(jsonPath("$[0].generatedAt").exists())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(mineJson).doesNotContain(others.getId().toString());

    String all =
        call(get("/api/v1/path-drafts"), p.admin())
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(JsonPath.<List<String>>read(all, "$[*].pathId"))
        .contains(mine.getId().toString(), others.getId().toString());

    // giáo viên chưa phụ trách ai → danh sách rỗng (review-U1 F8)
    call(get("/api/v1/path-drafts"), user(Role.TEACHER))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(0));
    call(get("/api/v1/path-drafts"), p.student()).andExpect(status().isForbidden());
  }

  // ---- hỗ trợ

  private UUID submitWrong(TestUser student) throws Exception {
    UUID attemptId = start(student);
    String json = attempt(student, attemptId);
    for (String q : questions(json, "SINGLE_CHOICE")) {
      choose(student, attemptId, q, wrongOption(q)).andExpect(status().isNoContent());
    }
    for (String q : questions(json, "MULTI_CHOICE")) {
      choose(student, attemptId, q, wrongOption(q)).andExpect(status().isNoContent());
    }
    submit(student, attemptId)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"));
    return attemptId;
  }

  private LearningPath awaitDraft(UUID studentId) {
    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(() -> assertThat(draftOf(studentId)).isPresent());
    return draftOf(studentId).orElseThrow();
  }

  private Optional<LearningPath> draftOf(UUID studentId) {
    return paths.findByStudentIdAndStatus(studentId, LearningPath.Status.DRAFT);
  }

  private void awaitListenersDone(UUID studentId) {
    await()
        .atMost(Duration.ofSeconds(15))
        .untilAsserted(
            () ->
                assertThat(
                        supportJdbc.queryForObject(
                            "select count(*) from event_publication where serialized_event like ?",
                            Long.class,
                            "%" + studentId + "%"))
                    .isZero());
  }

  /** Cây chặng → mục (bỏ id) để so hai bản nháp. */
  private PathSpec tree(UUID pathId) {
    return new TransactionTemplate(txManager)
        .execute(
            s -> {
              LearningPath path = paths.findById(pathId).orElseThrow();
              List<PathSpec.MilestoneSpec> milestones =
                  path.getMilestones().stream()
                      .map(
                          (Milestone m) ->
                              new PathSpec.MilestoneSpec(
                                  null,
                                  m.getTitle(),
                                  m.getTargetDate(),
                                  m.getStatus(),
                                  m.getTopics().stream()
                                      .map(
                                          t ->
                                              new PathSpec.TopicSpec(
                                                  null, t.getTitle(), t.getObjective()))
                                      .toList()))
                      .toList();
              return new PathSpec(path.getTitle(), milestones);
            });
  }
}
