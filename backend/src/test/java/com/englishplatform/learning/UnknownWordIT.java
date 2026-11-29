package com.englishplatform.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.identity.Role;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** T232 (FR-S30, R-21, NFR-SEC-14): đánh dấu từ không hiểu khi đang làm và sau khi nộp. */
class UnknownWordIT extends AttemptTestSupport {

  private ResultActions mark(TestUser as, UUID attemptId, String questionId, String... words)
      throws Exception {
    String list =
        java.util.Arrays.stream(words).map(w -> "\"" + w + "\"").collect(Collectors.joining(","));
    return call(
        put("/api/v1/attempts/" + attemptId + "/questions/" + questionId + "/unknown-words"),
        as,
        "{\"words\":[" + list + "]}");
  }

  private long count(UUID attemptId) {
    return supportJdbc.queryForObject(
        "select count(*) from attempt_unknown_word where attempt_id = ?", Long.class, attemptId);
  }

  @Test
  void markingIsIdempotentWorksAfterSubmitAndRecomputesVocabLevel() throws Exception {
    placement(false, false, 20);
    TestUser student = createProspect();
    UUID attemptId = start(student);
    String json = attempt(student, attemptId);
    String grammar = questions(json, "SINGLE_CHOICE").getFirst();
    String reading = questions(json, "SINGLE_CHOICE").getLast();

    String first =
        body(
            mark(student, attemptId, grammar, "Teacher.", "teacher")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.words.length()").value(1))
                .andExpect(jsonPath("$.words[0].word").value("teacher"))
                .andExpect(jsonPath("$.words[0].cefr").value("A1")));
    String levelBefore = JsonPath.read(first, "$.vocabLevel");
    java.sql.Timestamp created =
        supportJdbc.queryForObject(
            "select created_at from attempt_unknown_word where attempt_id = ?",
            java.sql.Timestamp.class,
            attemptId);

    // gửi lại cùng danh sách: không đổi gì
    mark(student, attemptId, grammar, "teacher").andExpect(status().isOk());
    assertThat(count(attemptId)).isEqualTo(1);
    assertThat(
            supportJdbc.queryForObject(
                "select created_at from attempt_unknown_word where attempt_id = ?",
                java.sql.Timestamp.class,
                attemptId))
        .isEqualTo(created);

    // trang làm bài thấy lại từ đã đánh dấu
    assertThat(
            JsonPath.<List<String>>read(
                attempt(student, attemptId), "$.unknownWords['" + grammar + "']"))
        .containsExactly("teacher");

    submit(student, attemptId).andExpect(status().isOk());

    String after =
        body(
            mark(student, attemptId, reading, "tom", "lives", "hanoi", "with", "his", "family")
                .andExpect(status().isOk()));
    mark(student, attemptId, grammar, "she", "a", "teacher").andExpect(status().isOk());
    String levelAfter =
        supportJdbc.queryForObject(
            "select vocab_level from test_attempt where id = ?", String.class, attemptId);
    assertThat(levelAfter).isNotEqualTo(levelBefore);
    assertThat(JsonPath.<List<Object>>read(after, "$.words")).hasSize(6);
    assertThat(
            supportJdbc.queryForObject(
                "select count(*) from attempt_unknown_word where attempt_id = ?"
                    + " and marked_after_submit",
                Long.class,
                attemptId))
        .isEqualTo(8);

    String result = attempt(student, attemptId);
    assertThat(JsonPath.<String>read(result, "$.diagnosis.vocabLevel")).isEqualTo(levelAfter);
    assertThat(JsonPath.<List<String>>read(result, "$.diagnosis.unknownWords[*].word"))
        .contains("teacher", "hanoi", "she");

    // gửi danh sách rỗng: bỏ hết từ của câu đó
    mark(student, attemptId, reading)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.words.length()").value(0));
    assertThat(count(attemptId)).isEqualTo(3);
  }

  @Test
  void onlyOwnerMayMarkAndLimitsAreEnforced() throws Exception {
    Placement p = placement(false, false, 20);
    TestUser student = createProspect();
    UUID attemptId = start(student);
    String q = allQuestions(attempt(student, attemptId)).getFirst();

    mark(createProspect(), attemptId, q, "teacher").andExpect(status().isNotFound());
    mark(p.admin(), attemptId, q, "teacher").andExpect(status().isForbidden());
    mark(user(Role.TEACHER), attemptId, q, "teacher").andExpect(status().isForbidden());
    mark(student, attemptId, UUID.randomUUID().toString(), "teacher")
        .andExpect(status().isNotFound());

    String[] tooMany =
        IntStream.range(0, 51)
            .mapToObj(i -> "word" + (char) ('a' + i % 26) + i)
            .toArray(String[]::new);
    mark(student, attemptId, q, tooMany)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    mark(student, attemptId, q, "a".repeat(65)).andExpect(status().isBadRequest());
    mark(student, attemptId, q, "ab12cd").andExpect(status().isBadRequest());
    assertThat(count(attemptId)).isZero();
  }
}
