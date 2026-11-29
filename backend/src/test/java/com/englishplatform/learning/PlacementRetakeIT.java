package com.englishplatform.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * T111: bài công khai, thời hạn làm lại 30 ngày từ lần nộp gần nhất, cho làm lại sớm dùng một lần
 * (FR-S15, M-7, M-10, NFR-REL-09).
 */
class PlacementRetakeIT extends AttemptTestSupport {

  private Instant submittedAt(UUID attemptId) {
    return supportJdbc.queryForObject(
        "select submitted_at from test_attempt where id = ?", Instant.class, attemptId);
  }

  @Test
  void noPublicTestMeansUnavailable() throws Exception {
    Placement p = placement(false, false, 20);
    setPlacement(p.admin(), null);
    TestUser student = createProspect();

    call(get("/api/v1/placement"), student)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.available").value(false))
        .andExpect(jsonPath("$.canStart").value(false));
    call(post("/api/v1/placement/attempts"), student)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("PLACEMENT_UNAVAILABLE"));
  }

  @Test
  void infoDescribesPublicTest() throws Exception {
    placement(true, false, 25);
    TestUser student = createProspect();
    call(get("/api/v1/placement"), student)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.available").value(true))
        // hướng dẫn của bài cho màn giới thiệu (S-US3.1 AC3, review B3b F6)
        .andExpect(jsonPath("$.description").value("Hướng dẫn"))
        .andExpect(jsonPath("$.durationMinutes").value(25))
        .andExpect(jsonPath("$.questionCount").value(4))
        .andExpect(jsonPath("$.canStart").value(true))
        .andExpect(jsonPath("$.nextAllowedAt").isEmpty())
        .andExpect(jsonPath("$.inProgressAttemptId").isEmpty());

    UUID attemptId = start(student);
    call(get("/api/v1/placement"), student)
        .andExpect(jsonPath("$.inProgressAttemptId").value(attemptId.toString()));
  }

  @Test
  void retakeBlockedForThirtyDaysEvenAfterPublicTestChanges() throws Exception {
    Placement p = placement(false, false, 20);
    TestUser student = createProspect();
    UUID first = start(student);
    submit(student, first).andExpect(status().isOk());
    Instant expected = submittedAt(first).plus(Duration.ofDays(30));

    String body =
        body(
            call(post("/api/v1/placement/attempts"), student)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RETAKE_NOT_YET")));
    assertThat(Instant.parse(JsonPath.read(body, "$.nextAllowedAt"))).isEqualTo(expected);
    call(get("/api/v1/placement"), student)
        .andExpect(jsonPath("$.canStart").value(false))
        .andExpect(jsonPath("$.lastAttemptId").value(first.toString()));

    // đổi bài công khai không đặt lại thời hạn
    placement(p.admin(), false, false, 15);
    call(post("/api/v1/placement/attempts"), student)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("RETAKE_NOT_YET"));

    // qua 30 ngày thì làm được
    clock.set(expected.plusSeconds(1));
    call(post("/api/v1/placement/attempts"), student).andExpect(status().isCreated());
  }

  @Test
  void earlyRetakeAllowsExactlyOneAttemptEvenUnderParallelRequests() throws Exception {
    Placement p = placement(false, false, 20);
    TestUser student = createProspect();
    UUID first = start(student);
    submit(student, first).andExpect(status().isOk());

    call(post("/api/v1/students/" + student.id() + "/placement-retake"), p.admin())
        .andExpect(status().isNoContent());
    // cho lần nữa khi chưa dùng: vẫn chỉ một quyền
    call(post("/api/v1/students/" + student.id() + "/placement-retake"), p.admin())
        .andExpect(status().isNoContent());
    call(get("/api/v1/placement"), student).andExpect(jsonPath("$.canStart").value(true));

    List<String[]> results = parallel(2, () -> call(post("/api/v1/placement/attempts"), student));
    assertThat(results).allSatisfy(r -> assertThat(r[0]).isIn("200", "201"));
    assertThat(results.stream().map(r -> (String) JsonPath.read(r[1], "$.id")).distinct())
        .hasSize(1);
    UUID second = UUID.fromString(JsonPath.read(results.getFirst()[1], "$.id"));
    assertThat(second).isNotEqualTo(first);
    assertThat(
            supportJdbc.queryForObject(
                "select count(*) from placement_retake_override"
                    + " where student_id = ? and used_at is null",
                Long.class,
                student.id()))
        .isZero();

    submit(student, second).andExpect(status().isOk());
    call(post("/api/v1/placement/attempts"), student)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("RETAKE_NOT_YET"));
  }

  @Test
  void changingPublicTestWhileInProgressKeepsOldAttempt() throws Exception {
    Placement p = placement(false, false, 20);
    TestUser student = createProspect();
    UUID attemptId = start(student);
    String before = attempt(student, attemptId);

    placement(p.admin(), true, false, 40);
    String again =
        body(call(post("/api/v1/placement/attempts"), student).andExpect(status().isOk()));
    assertThat(JsonPath.<String>read(again, "$.id")).isEqualTo(attemptId.toString());
    assertThat(JsonPath.<String>read(again, "$.paper.title"))
        .isEqualTo(JsonPath.<String>read(before, "$.paper.title"));
    assertThat(questions(again, "ESSAY")).isEmpty();
  }

  @Test
  void retakeGrantIsAdminOnlyAndForStudents() throws Exception {
    Placement p = placement(false, false, 20);
    TestUser student = createProspect();
    call(post("/api/v1/students/" + student.id() + "/placement-retake"), student)
        .andExpect(status().isForbidden());
    call(post("/api/v1/students/" + p.admin().id() + "/placement-retake"), p.admin())
        .andExpect(status().isNotFound());
  }
}
