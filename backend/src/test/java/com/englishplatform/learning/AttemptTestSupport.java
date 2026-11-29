package com.englishplatform.learning;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.identity.Role;
import com.englishplatform.support.PlacementDrafts;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import org.springframework.test.web.servlet.ResultActions;

/** Dựng bài test đầu vào công khai và lượt làm qua API thật cho IT của U5. */
abstract class AttemptTestSupport extends TestAuthoringSupport {

  /** Bài đầu vào đã xuất bản và đặt làm bài công khai. */
  record Placement(TestUser admin, UUID testId) {}

  Placement placement(boolean essay, boolean listening, int durationMinutes) throws Exception {
    TestUser admin = user(Role.ADMIN);
    return placement(admin, essay, listening, durationMinutes);
  }

  Placement placement(TestUser admin, boolean essay, boolean listening, int durationMinutes)
      throws Exception {
    UUID testId = createTest(admin, "PLACEMENT");
    UUID audio = listening ? uploadAudio(admin) : null;
    saveDraft(
        admin,
        testId,
        PlacementDrafts.draft(
            PlacementDrafts.ensureTopic(supportJdbc), audio, essay, durationMinutes));
    publish(admin, testId);
    setPlacement(admin, testId);
    return new Placement(admin, testId);
  }

  void setPlacement(TestUser admin, UUID testId) throws Exception {
    call(
            put("/api/v1/placement/setting"),
            admin,
            "{\"testId\":" + (testId == null ? "null" : "\"" + testId + "\"") + "}")
        .andExpect(status().isOk());
  }

  UUID start(TestUser student) throws Exception {
    String body =
        call(post("/api/v1/placement/attempts"), student)
            .andExpect(status().is2xxSuccessful())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return UUID.fromString(JsonPath.read(body, "$.id"));
  }

  String attempt(TestUser as, UUID attemptId) throws Exception {
    return body(call(get("/api/v1/attempts/" + attemptId), as).andExpect(status().isOk()));
  }

  static String body(ResultActions r) throws Exception {
    return r.andReturn().getResponse().getContentAsString();
  }

  /** Id câu theo loại trong đề của lượt (thứ tự đề). */
  static List<String> questions(String attemptJson, String type) {
    return JsonPath.read(
        attemptJson, "$.paper.groups[*].questions[?(@.type == '" + type + "')].id");
  }

  static List<String> allQuestions(String attemptJson) {
    return JsonPath.read(attemptJson, "$.paper.groups[*].questions[*].id");
  }

  UUID correctOption(String questionId) {
    return supportJdbc
        .queryForList(
            "select id from test_option where question_id = ? and correct order by position",
            UUID.class,
            UUID.fromString(questionId))
        .getFirst();
  }

  List<UUID> correctOptions(String questionId) {
    return supportJdbc.queryForList(
        "select id from test_option where question_id = ? and correct order by position",
        UUID.class,
        UUID.fromString(questionId));
  }

  UUID wrongOption(String questionId) {
    return supportJdbc
        .queryForList(
            "select id from test_option where question_id = ? and not correct order by position",
            UUID.class,
            UUID.fromString(questionId))
        .getFirst();
  }

  ResultActions answer(TestUser student, UUID attemptId, String questionId, String json)
      throws Exception {
    return call(put("/api/v1/attempts/" + attemptId + "/answers/" + questionId), student, json);
  }

  ResultActions choose(TestUser student, UUID attemptId, String questionId, UUID... options)
      throws Exception {
    StringBuilder ids = new StringBuilder();
    for (UUID o : options) {
      ids.append(ids.isEmpty() ? "" : ",").append('"').append(o).append('"');
    }
    return answer(student, attemptId, questionId, "{\"selectedOptionIds\":[" + ids + "]}");
  }

  /** Trả lời đúng mọi câu trắc nghiệm và viết một câu tự luận (nếu có). */
  void answerAllCorrectly(TestUser student, UUID attemptId) throws Exception {
    String json = attempt(student, attemptId);
    for (String q : questions(json, "SINGLE_CHOICE")) {
      choose(student, attemptId, q, correctOption(q)).andExpect(status().isNoContent());
    }
    for (String q : questions(json, "MULTI_CHOICE")) {
      choose(student, attemptId, q, correctOptions(q).toArray(UUID[]::new))
          .andExpect(status().isNoContent());
    }
    for (String q : questions(json, "ESSAY")) {
      answer(student, attemptId, q, "{\"textAnswer\":\"My family has four people.\"}")
          .andExpect(status().isNoContent());
    }
  }

  ResultActions submit(TestUser student, UUID attemptId) throws Exception {
    return call(post("/api/v1/attempts/" + attemptId + "/submit"), student);
  }

  /** Gọi {@code n} request song song (cùng lúc nhả chốt), trả mã HTTP và thân phản hồi. */
  List<String[]> parallel(int n, java.util.concurrent.Callable<ResultActions> request)
      throws Exception {
    java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
    java.util.concurrent.ExecutorService pool =
        java.util.concurrent.Executors.newFixedThreadPool(n);
    try {
      List<java.util.concurrent.Future<String[]>> futures = new java.util.ArrayList<>();
      for (int i = 0; i < n; i++) {
        futures.add(
            pool.submit(
                () -> {
                  go.await();
                  var response = request.call().andReturn().getResponse();
                  return new String[] {
                    String.valueOf(response.getStatus()), response.getContentAsString()
                  };
                }));
      }
      go.countDown();
      List<String[]> results = new java.util.ArrayList<>();
      for (var f : futures) {
        results.add(f.get(60, java.util.concurrent.TimeUnit.SECONDS));
      }
      return results;
    } finally {
      pool.shutdownNow();
    }
  }
}
