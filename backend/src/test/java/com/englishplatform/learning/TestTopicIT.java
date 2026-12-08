package com.englishplatform.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.identity.Role;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/**
 * Danh mục chủ đề và nhãn chẩn đoán của câu hỏi (FR-S29, FR-S12, S-US2.15, S-US2.16): giáo vụ
 * thêm/sửa/ngừng chủ đề, trùng tên → 409; giáo viên chỉ đọc; bản nháp lưu và trả nhãn; bản nháp mới
 * từ bản đã xuất bản giữ nhãn; bài Test đầu vào thiếu nhãn không xuất bản được.
 */
class TestTopicIT extends TestAuthoringSupport {

  TestUser admin;
  TestUser teacher;

  @BeforeEach
  void setUp() throws Exception {
    admin = user(Role.ADMIN);
    teacher = user(Role.TEACHER);
  }

  private static String unique(String prefix) {
    return prefix + " " + UUID.randomUUID().toString().substring(0, 8);
  }

  private UUID createTopic(String name) throws Exception {
    return UUID.fromString(
        read(
            call(post("/api/v1/test-topics"), admin, "{\"name\":\"" + name + "\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value(name))
                .andExpect(jsonPath("$.active").value(true)),
            "$.id"));
  }

  private List<String> topicIds(String query, TestUser as) throws Exception {
    String body =
        call(get("/api/v1/test-topics" + query), as)
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JsonPath.read(body, "$[*].id");
  }

  @Test
  void adminCreatesRenamesAndRetiresTopic() throws Exception {
    String name = unique("Giới từ");
    UUID id = createTopic(name);
    assertThat(topicIds("", admin)).contains(id.toString());
    assertThat(topicIds("", teacher)).contains(id.toString());

    String renamed = unique("Giới từ chỉ nơi chốn");
    call(patch("/api/v1/test-topics/" + id), admin, "{\"name\":\"" + renamed + "\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value(renamed))
        .andExpect(jsonPath("$.active").value(true));

    call(patch("/api/v1/test-topics/" + id), admin, "{\"active\":false}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value(renamed))
        .andExpect(jsonPath("$.active").value(false));

    assertThat(topicIds("?active=true", teacher)).doesNotContain(id.toString());
    assertThat(topicIds("?active=false", admin)).contains(id.toString());
    assertThat(topicIds("", admin)).contains(id.toString());

    call(patch("/api/v1/test-topics/" + id), admin, "{\"active\":true}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(true));
  }

  @Test
  void duplicateNameIgnoringCaseIsRejected() throws Exception {
    String name = unique("Hiện tại hoàn thành");
    UUID first = createTopic(name);
    call(post("/api/v1/test-topics"), admin, "{\"name\":\"  " + name.toUpperCase() + " \"}")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("TOPIC_NAME_TAKEN"));

    UUID second = createTopic(unique("Quá khứ đơn"));
    call(patch("/api/v1/test-topics/" + second), admin, "{\"name\":\"" + name.toLowerCase() + "\"}")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("TOPIC_NAME_TAKEN"));
    // đổi tên chính nó (khác hoa thường) vẫn được
    call(patch("/api/v1/test-topics/" + first), admin, "{\"name\":\"" + name.toUpperCase() + "\"}")
        .andExpect(status().isOk());
  }

  @Test
  void blankOrTooLongNameIsRejected() throws Exception {
    call(post("/api/v1/test-topics"), admin, "{\"name\":\"  \"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    call(post("/api/v1/test-topics"), admin, "{\"name\":\"" + "x".repeat(101) + "\"}")
        .andExpect(status().isBadRequest());
    call(patch("/api/v1/test-topics/" + UUID.randomUUID()), admin, "{\"active\":false}")
        .andExpect(status().isNotFound());
  }

  @Test
  void teacherOnlyReads() throws Exception {
    UUID id = createTopic(unique("Mạo từ"));
    call(post("/api/v1/test-topics"), teacher, "{\"name\":\"" + unique("Khác") + "\"}")
        .andExpect(status().isForbidden());
    call(patch("/api/v1/test-topics/" + id), teacher, "{\"active\":false}")
        .andExpect(status().isForbidden());
    TestUser student = user(Role.STUDENT);
    call(get("/api/v1/test-topics"), student).andExpect(status().isForbidden());
  }

  @Test
  void draftStoresAndReturnsLabels() throws Exception {
    UUID grammar = createTopic(unique("So sánh"));
    UUID travel = createTopic(unique("Từ vựng du lịch"));
    UUID id = createTest(teacher, "TEACHING");
    String draft =
        """
        {"title":"Bài kiểm tra","cefrBands":[20,40,60,75,90],"groups":[
          {"kind":"SINGLE","questions":[{"type":"SINGLE_CHOICE","prompt":"He is ___ than me.",
            "skill":"GRAMMAR_VOCAB","points":1,"level":"B1","knowledge":"GRAMMAR",
            "topicIds":["%s","%s"],
            "options":[{"text":"taller","correct":true},{"text":"tallest","correct":false}]}]},
          {"kind":"SINGLE","questions":[{"type":"ESSAY","prompt":"Viết","skill":"WRITING",
            "points":2,"level":null,"knowledge":null,"topicIds":[]}]}
        ]}
        """
            .formatted(grammar, travel);
    call(put("/api/v1/tests/" + id + "/draft"), teacher, draft)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.issues").isEmpty());

    String body =
        call(get("/api/v1/tests/" + id + "/draft"), teacher)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.groups[0].questions[0].level").value("B1"))
            .andExpect(jsonPath("$.groups[0].questions[0].knowledge").value("GRAMMAR"))
            .andExpect(jsonPath("$.groups[1].questions[0].level").isEmpty())
            .andExpect(jsonPath("$.groups[1].questions[0].knowledge").isEmpty())
            .andExpect(jsonPath("$.groups[1].questions[0].topicIds").isEmpty())
            .andReturn()
            .getResponse()
            .getContentAsString();
    List<String> topics = JsonPath.read(body, "$.groups[0].questions[0].topicIds");
    assertThat(topics).containsExactlyInAnyOrder(grammar.toString(), travel.toString());
  }

  @Test
  void unknownTopicOrLevelIsRejectedOnSave() throws Exception {
    UUID id = createTest(admin, "TEACHING");
    String unknownTopic =
        """
        {"title":"Bài kiểm tra","cefrBands":[20,40,60,75,90],"groups":[{"kind":"SINGLE","questions":[
          {"type":"ESSAY","prompt":"Viết","skill":"WRITING","points":1,"topicIds":["%s"]}]}]}
        """
            .formatted(UUID.randomUUID());
    call(put("/api/v1/tests/" + id + "/draft"), admin, unknownTopic)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    String badKnowledge =
        """
        {"title":"Bài kiểm tra","cefrBands":[20,40,60,75,90],"groups":[{"kind":"SINGLE","questions":[
          {"type":"ESSAY","prompt":"Viết","skill":"WRITING","points":1,"knowledge":"SPELLING"}]}]}
        """;
    int code =
        call(put("/api/v1/tests/" + id + "/draft"), admin, badKnowledge)
            .andReturn()
            .getResponse()
            .getStatus();
    assertThat(HttpStatus.valueOf(code).is4xxClientError()).isTrue();
  }

  @Test
  void placementWithoutLabelsCannotBePublishedButTeachingCan() throws Exception {
    UUID placement = createTest(admin, "PLACEMENT");
    saveDraft(admin, placement, unlabelledDraft(uploadAudio(admin)));
    String body =
        call(post("/api/v1/tests/" + placement + "/publish"), admin)
            .andExpect(status().isUnprocessableContent())
            .andExpect(jsonPath("$.code").value("TEST_INVALID"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    List<String> codes = JsonPath.read(body, "$.issues[*].code");
    assertThat(codes)
        .contains("QUESTION_LEVEL_MISSING", "QUESTION_KNOWLEDGE_MISSING", "QUESTION_TOPIC_MISSING");

    UUID teaching = createTest(admin, "TEACHING");
    saveDraft(admin, teaching, unlabelledDraft(uploadAudio(admin)));
    publish(admin, teaching);
  }

  @Test
  void retiredTopicBlocksPublishButKeepsLabel() throws Exception {
    UUID topic = createTopic(unique("Câu điều kiện"));
    UUID id = createTest(admin, "PLACEMENT");
    UUID audio = uploadAudio(admin);
    saveDraft(admin, id, withLabels(unlabelledDraft(audio), topic));
    call(patch("/api/v1/test-topics/" + topic), admin, "{\"active\":false}")
        .andExpect(status().isOk());

    String body =
        call(
                put("/api/v1/tests/" + id + "/draft"),
                admin,
                withLabels(unlabelledDraft(audio), topic))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    List<String> codes = JsonPath.read(body, "$.issues[*].code");
    assertThat(codes).contains("TOPIC_INACTIVE");
    call(post("/api/v1/tests/" + id + "/publish"), admin)
        .andExpect(status().isUnprocessableContent());
    call(get("/api/v1/tests/" + id + "/draft"), admin)
        .andExpect(jsonPath("$.groups[0].questions[0].topicIds[0]").value(topic.toString()));
  }

  @Test
  void newDraftFromPublishedVersionCopiesLabels() throws Exception {
    UUID topic = createTopic(unique("Quá khứ tiếp diễn"));
    UUID id = createTest(admin, "PLACEMENT");
    saveDraft(admin, id, withLabels(unlabelledDraft(uploadAudio(admin)), topic));
    publish(admin, id);

    // chưa có nháp → GET draft sao chép sâu bản hiện hành, kèm nhãn
    call(get("/api/v1/tests/" + id + "/draft"), admin)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.number").value(2))
        .andExpect(jsonPath("$.groups[0].questions[0].level").value("A2"))
        .andExpect(jsonPath("$.groups[0].questions[0].knowledge").value("GRAMMAR"))
        .andExpect(jsonPath("$.groups[0].questions[0].topicIds[0]").value(topic.toString()))
        .andExpect(jsonPath("$.groups[3].questions[0].topicIds[0]").value(topic.toString()));
    publish(admin, id);

    // nhân bản cũng giữ nhãn
    UUID copy =
        UUID.fromString(
            read(
                call(post("/api/v1/tests/" + id + "/duplicate"), admin)
                    .andExpect(status().isCreated()),
                "$.id"));
    call(get("/api/v1/tests/" + copy + "/draft"), admin)
        .andExpect(jsonPath("$.groups[2].questions[0].level").value("A2"))
        .andExpect(jsonPath("$.groups[2].questions[0].topicIds[0]").value(topic.toString()));
  }
}
