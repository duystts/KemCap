package com.englishplatform.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.learning.internal.test.jobs.AutoSubmitJob;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** T113: thao tác song song trên lượt làm (NFR-REL-03, REL-05, REL-09). */
class AttemptConcurrencyIT extends AttemptTestSupport {

  @Autowired AutoSubmitJob job;

  @Test
  void parallelStartsReturnOneAttempt() throws Exception {
    placement(false, false, 20);
    TestUser student = createProspect();
    List<String[]> results = parallel(5, () -> call(post("/api/v1/placement/attempts"), student));
    assertThat(results).allSatisfy(r -> assertThat(r[0]).isIn("200", "201"));
    assertThat(results.stream().map(r -> (String) JsonPath.read(r[1], "$.id")).distinct())
        .hasSize(1);
    assertThat(
            supportJdbc.queryForObject(
                "select count(*) from test_attempt where student_id = ?", Long.class, student.id()))
        .isEqualTo(1);
  }

  @Test
  void lastSavedAnswerWins() throws Exception {
    placement(false, false, 20);
    TestUser student = createProspect();
    UUID attemptId = start(student);
    String q = questions(attempt(student, attemptId), "SINGLE_CHOICE").getFirst();
    choose(student, attemptId, q, wrongOption(q)).andExpect(status().isNoContent());
    choose(student, attemptId, q, correctOption(q)).andExpect(status().isNoContent());
    call(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                "/api/v1/attempts/" + attemptId),
            student)
        .andExpect(jsonPath("$.answers.length()").value(1))
        .andExpect(
            jsonPath("$.answers[0].selectedOptionIds[0]").value(correctOption(q).toString()));
  }

  @Test
  void manualSubmitRacingTheJobScoresOnce() throws Exception {
    placement(false, false, 20);
    TestUser student = createProspect();
    UUID attemptId = start(student);
    answerAllCorrectly(student, attemptId);
    Instant deadline = Instant.parse(JsonPath.read(attempt(student, attemptId), "$.deadlineAt"));
    clock.set(deadline.plusSeconds(40));

    List<String[]> results =
        parallel(
            3,
            () -> {
              if (Thread.currentThread().getName().endsWith("-1")) {
                job.run();
                return call(
                    org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                        "/api/v1/attempts/" + attemptId),
                    student);
              }
              return submit(student, attemptId);
            });
    assertThat(results).allSatisfy(r -> assertThat(r[0]).isEqualTo("200"));
    assertThat(results.stream().map(r -> (String) JsonPath.read(r[1], "$.submittedAt")).distinct())
        .hasSize(1);
    assertThat(
            supportJdbc.queryForObject(
                "select score from test_attempt where id = ?",
                java.math.BigDecimal.class,
                attemptId))
        .isEqualByComparingTo("4");
  }

  @Test
  void onlyOnePlayWinsWhenOneIsLeftAndReloadKeepsCount() throws Exception {
    placement(false, true, 20);
    TestUser student = createProspect();
    UUID attemptId = start(student);
    String json = attempt(student, attemptId);
    String group = JsonPath.<List<String>>read(json, "$.plays[*].groupId").getFirst();
    String path = "/api/v1/attempts/" + attemptId + "/groups/" + group + "/play";

    call(post(path), student)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.plays").value(1))
        .andExpect(jsonPath("$.maxPlays").value(2));

    List<String[]> results = parallel(3, () -> call(post(path), student));
    assertThat(results.stream().filter(r -> r[0].equals("200"))).hasSize(1);
    assertThat(results.stream().filter(r -> r[0].equals("409")))
        .hasSize(2)
        .allSatisfy(r -> assertThat(r[1]).contains("PLAY_LIMIT_REACHED"));

    // tải lại không đặt lại số lần nghe
    assertThat(JsonPath.<List<Integer>>read(attempt(student, attemptId), "$.plays[*].plays"))
        .containsExactly(2);
    call(post(path), student)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PLAY_LIMIT_REACHED"));
  }
}
