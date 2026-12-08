package com.englishplatform.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Soạn bài qua API (quickstart bước 7, FR-S07..S14, M-8, M-15, NFR-PRIV-06, NFR-REL-06): tạo, lưu
 * cả bản nháp, kiểm lỗi, xuất bản tạo phiên bản, sửa trên bản nháp mới, gỡ xuất bản, nhân bản, xóa,
 * phạm vi thư viện.
 */
class TestAuthoringIT extends TestAuthoringSupport {

  @Autowired JdbcTemplate jdbc;

  TestUser admin;
  TestUser teacher;
  TestUser otherTeacher;

  @BeforeEach
  void setUp() throws Exception {
    admin = user(Role.ADMIN);
    teacher = user(Role.TEACHER);
    otherTeacher = user(Role.TEACHER);
  }

  @Test
  void adminCreatesLibraryDraftWithVersionOne() throws Exception {
    call(post("/api/v1/tests"), admin, "{\"title\":\"Đầu vào\",\"purpose\":\"PLACEMENT\"}")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("DRAFT"))
        .andExpect(jsonPath("$.scope").value("LIBRARY"))
        .andExpect(jsonPath("$.ownerId").value(admin.id().toString()))
        .andExpect(jsonPath("$.hasDraft").value(true))
        .andExpect(jsonPath("$.versions[0].number").value(1))
        .andExpect(jsonPath("$.versions[0].publishedAt").isEmpty());
  }

  @Test
  void teacherCreatesPrivateAndCannotChoosePlacement() throws Exception {
    call(post("/api/v1/tests"), teacher, "{\"title\":\"Bài riêng\",\"purpose\":\"TEACHING\"}")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.scope").value("PRIVATE"));
    call(post("/api/v1/tests"), teacher, "{\"title\":\"X\",\"purpose\":\"PLACEMENT\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    call(post("/api/v1/tests"), admin, "{\"title\":\" \",\"purpose\":\"TEACHING\"}")
        .andExpect(status().isBadRequest());
  }

  /** T246 (FR-S07, FR-S08): đổi tên bài qua {@code title} của PUT draft; bắt buộc, tối đa 200. */
  @Test
  void saveDraftRenamesTheTestAndRequiresATitle() throws Exception {
    UUID id = createTest(admin, "TEACHING");
    String renamed =
        validDraft(uploadAudio(admin))
            .replaceFirst("\"title\":\"Bài kiểm tra\"", "\"title\":\"  Tên mới  \"");
    call(put("/api/v1/tests/" + id + "/draft"), admin, renamed).andExpect(status().isOk());
    call(get("/api/v1/tests/" + id), admin)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.title").value("Tên mới"));

    for (String bad : new String[] {"\"title\":\" \"", "\"title\":\"" + "a".repeat(201) + "\""}) {
      call(
              put("/api/v1/tests/" + id + "/draft"),
              admin,
              renamed.replaceFirst("\"title\":\"  Tên mới  \"", bad))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
          .andExpect(jsonPath("$.errors[0].field").value("title"));
    }
    call(put("/api/v1/tests/" + id + "/draft"), admin, "{\"groups\":[]}")
        .andExpect(status().isBadRequest());
    call(get("/api/v1/tests/" + id), admin).andExpect(jsonPath("$.title").value("Tên mới"));
  }

  @Test
  void saveDraftKeepsArrayOrderAndReturnsIssues() throws Exception {
    UUID id = createTest(admin, "BOTH");
    UUID audio = uploadAudio(admin);

    call(put("/api/v1/tests/" + id + "/draft"), admin, validDraft(audio))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.savedAt").isNotEmpty())
        .andExpect(jsonPath("$.issues").isEmpty());

    call(get("/api/v1/tests/" + id + "/draft"), admin)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.durationMinutes").value(30))
        .andExpect(jsonPath("$.groups.length()").value(5))
        .andExpect(jsonPath("$.groups[0].questions[0].prompt").value("She ___ a teacher."))
        .andExpect(jsonPath("$.groups[0].questions[0].options[1].text").value("are"))
        .andExpect(jsonPath("$.groups[0].questions[0].options[0].correct").value(true))
        .andExpect(jsonPath("$.groups[1].questions[0].type").value("MULTI_CHOICE"))
        .andExpect(jsonPath("$.groups[2].questions[0].rubric").value("Ngữ pháp, từ vựng"))
        .andExpect(jsonPath("$.groups[3].audioAssetId").value(audio.toString()))
        .andExpect(jsonPath("$.groups[3].maxPlays").value(2))
        .andExpect(jsonPath("$.groups[4].passage").value("Tom lives in Hanoi."));

    // nháp còn dở vẫn lưu được, kèm danh sách lỗi
    String incomplete =
        """
        {"title":"Bài kiểm tra","durationMinutes":null,"cefrBands":[20,40,60,75,90],"groups":[
          {"kind":"SINGLE","questions":[{"type":"SINGLE_CHOICE","prompt":"","options":[
            {"text":"a","correct":false},{"text":"b","correct":false}]}]}]}
        """;
    String body =
        call(put("/api/v1/tests/" + id + "/draft"), admin, incomplete)
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    List<String> codes = JsonPath.read(body, "$.issues[*].code");
    assertThat(codes)
        .contains(
            "PLACEMENT_DURATION_MISSING",
            "QUESTION_PROMPT_MISSING",
            "QUESTION_SKILL_MISSING",
            "QUESTION_POINTS_INVALID",
            "CHOICE_NO_CORRECT");
    // nhóm cũ đã bị thay hoàn toàn
    call(get("/api/v1/tests/" + id + "/draft"), admin)
        .andExpect(jsonPath("$.groups.length()").value(1));
  }

  @Test
  void tooManyOptionsIsRejectedOnSave() throws Exception {
    UUID id = createTest(admin, "TEACHING");
    String seven = options(7);
    call(put("/api/v1/tests/" + id + "/draft"), admin, draftWithQuestion("SINGLE_CHOICE", seven))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    call(
            put("/api/v1/tests/" + id + "/draft"),
            admin,
            draftWithQuestion("MULTI_CHOICE", options(9)))
        .andExpect(status().isBadRequest());
    call(
            put("/api/v1/tests/" + id + "/draft"),
            admin,
            draftWithQuestion("MULTI_CHOICE", options(8)))
        .andExpect(status().isOk());
  }

  @Test
  void cannotReferenceSomeoneElsesAudio() throws Exception {
    UUID foreignAudio = uploadAudio(otherTeacher);
    UUID id = createTest(teacher, "TEACHING");
    call(put("/api/v1/tests/" + id + "/draft"), teacher, validDraft(foreignAudio))
        .andExpect(status().isBadRequest());
  }

  @Test
  void publishInvalidReturns422WithIssues() throws Exception {
    UUID id = createTest(admin, "PLACEMENT");
    call(post("/api/v1/tests/" + id + "/publish"), admin)
        .andExpect(status().is(422))
        .andExpect(jsonPath("$.code").value("TEST_INVALID"))
        .andExpect(jsonPath("$.issues[0].code").value("TEST_EMPTY"))
        .andExpect(jsonPath("$.issues[0].path").value("groups"))
        .andExpect(jsonPath("$.issues[0].message").isNotEmpty());
  }

  @Test
  void publishCreatesVersionsAndOldVersionStaysFrozen() throws Exception {
    UUID id = createTest(admin, "PLACEMENT");
    saveDraft(admin, id, validDraft(uploadAudio(admin)));

    call(post("/api/v1/tests/" + id + "/publish"), admin)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PUBLISHED"))
        .andExpect(jsonPath("$.currentVersionNumber").value(1))
        .andExpect(jsonPath("$.hasDraft").value(false))
        .andExpect(jsonPath("$.versions[0].publishedAt").isNotEmpty());
    UUID v1 = UUID.fromString(read(call(get("/api/v1/tests/" + id), admin), "$.versions[0].id"));

    // không có thay đổi → không xuất bản lại
    call(post("/api/v1/tests/" + id + "/publish"), admin).andExpect(status().isConflict());

    // mở trình soạn sau xuất bản: nháp mới chép từ bản hiện hành, id khác
    String draft =
        call(get("/api/v1/tests/" + id + "/draft"), admin)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.number").value(2))
            .andExpect(jsonPath("$.groups.length()").value(5))
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(JsonPath.<String>read(draft, "$.versionId")).isNotEqualTo(v1.toString());

    String edited =
        validDraft(uploadAudio(admin)).replace("She ___ a teacher.", "He ___ a doctor.");
    saveDraft(admin, id, edited);
    call(post("/api/v1/tests/" + id + "/publish"), admin)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.currentVersionNumber").value(2))
        .andExpect(jsonPath("$.versions.length()").value(2));

    // phiên bản 1 không đổi
    assertThat(
            jdbc.queryForObject(
                """
                select q.prompt from test_question q join test_group g on g.id = q.group_id
                where g.version_id = ? and g.position = 0
                """,
                String.class,
                v1))
        .isEqualTo("She ___ a teacher.");
    assertThat(
            jdbc.queryForObject(
                "select count(*) from test_group where version_id = ?", Integer.class, v1))
        .isEqualTo(5);
  }

  @Test
  void unpublishPublicPlacementIsBlocked() throws Exception {
    UUID id = publishedTest(admin, "PLACEMENT");
    call(put("/api/v1/placement/setting"), admin, "{\"testId\":\"" + id + "\"}")
        .andExpect(status().isOk());
    try {
      call(post("/api/v1/tests/" + id + "/unpublish"), admin)
          .andExpect(status().isConflict())
          .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));
    } finally {
      call(put("/api/v1/placement/setting"), admin, "{\"testId\":null}").andExpect(status().isOk());
    }
    call(post("/api/v1/tests/" + id + "/unpublish"), admin)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UNPUBLISHED"));
    // gỡ rồi xuất bản lại → phiên bản mới
    call(post("/api/v1/tests/" + id + "/publish"), admin)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PUBLISHED"))
        .andExpect(jsonPath("$.currentVersionNumber").value(2));
  }

  @Test
  void duplicateFollowsCallerScope() throws Exception {
    UUID library = publishedTest(admin, "TEACHING");
    String copy =
        call(post("/api/v1/tests/" + library + "/duplicate"), teacher)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.scope").value("PRIVATE"))
            .andExpect(jsonPath("$.ownerId").value(teacher.id().toString()))
            .andExpect(jsonPath("$.status").value("DRAFT"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    UUID copyId = UUID.fromString(JsonPath.read(copy, "$.id"));
    call(get("/api/v1/tests/" + copyId + "/draft"), teacher)
        .andExpect(jsonPath("$.groups.length()").value(5))
        .andExpect(jsonPath("$.groups[0].questions[0].options[0].correct").value(true));

    UUID privateTest = createTest(teacher, "TEACHING");
    call(post("/api/v1/tests/" + privateTest + "/duplicate"), admin)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.scope").value("LIBRARY"));

    // giáo viên khác không thấy bài riêng
    call(post("/api/v1/tests/" + privateTest + "/duplicate"), otherTeacher)
        .andExpect(status().isNotFound());
  }

  /**
   * T252 (contracts POST /tests, M-15): giáo viên không có bài Test đầu vào riêng (không tạo được,
   * không dùng được) nên bản sao của giáo viên từ bài PLACEMENT thành bài Cả hai; giáo vụ giữ
   * nguyên.
   */
  @Test
  void teacherCopyOfPlacementTestBecomesBothButAdminCopyKeepsPurpose() throws Exception {
    UUID placement = publishedTest(admin, "PLACEMENT");
    call(post("/api/v1/tests/" + placement + "/duplicate"), teacher)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.purpose").value("BOTH"))
        .andExpect(jsonPath("$.scope").value("PRIVATE"));
    call(post("/api/v1/tests/" + placement + "/duplicate"), admin)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.purpose").value("PLACEMENT"));

    UUID both = publishedTest(admin, "BOTH");
    call(post("/api/v1/tests/" + both + "/duplicate"), teacher)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.purpose").value("BOTH"));
  }

  @Test
  void deleteOnlyNeverPublished() throws Exception {
    UUID draft = createTest(teacher, "TEACHING");
    saveDraft(teacher, draft, validDraft(uploadAudio(teacher)));
    call(delete("/api/v1/tests/" + draft), otherTeacher).andExpect(status().isNotFound());
    call(delete("/api/v1/tests/" + draft), teacher).andExpect(status().isNoContent());
    call(get("/api/v1/tests/" + draft), teacher).andExpect(status().isNotFound());
    assertThat(
            jdbc.queryForObject(
                "select count(*) from test_version where test_id = ?", Integer.class, draft))
        .isZero();

    UUID published = publishedTest(admin, "TEACHING");
    call(delete("/api/v1/tests/" + published), admin)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));
  }

  @Test
  void libraryIsScopedToCaller() throws Exception {
    UUID mine = createTest(teacher, "TEACHING");
    UUID othersPrivate = createTest(otherTeacher, "TEACHING");
    UUID libraryDraft = createTest(admin, "TEACHING");
    UUID libraryPublished = publishedTest(admin, "TEACHING");

    List<String> teacherSees = ids(teacher, "");
    assertThat(teacherSees).contains(mine.toString(), libraryPublished.toString());
    assertThat(teacherSees).doesNotContain(othersPrivate.toString(), libraryDraft.toString());

    List<String> adminSees = ids(admin, "");
    assertThat(adminSees)
        .contains(
            mine.toString(),
            othersPrivate.toString(),
            libraryDraft.toString(),
            libraryPublished.toString());

    assertThat(ids(admin, "?scope=PRIVATE")).doesNotContain(libraryDraft.toString());
    assertThat(ids(admin, "?status=PUBLISHED&purpose=TEACHING"))
        .contains(libraryPublished.toString())
        .doesNotContain(libraryDraft.toString());

    // giáo viên xem được bài thư viện đã xuất bản nhưng không sửa
    call(get("/api/v1/tests/" + libraryPublished), teacher).andExpect(status().isOk());
    call(get("/api/v1/tests/" + libraryPublished + "/draft"), teacher)
        .andExpect(status().isNotFound());
    call(get("/api/v1/tests/" + othersPrivate), teacher).andExpect(status().isNotFound());
  }

  @Test
  void searchByTitle() throws Exception {
    String token = UUID.randomUUID().toString().substring(0, 8);
    UUID id =
        UUID.fromString(
            read(
                call(
                        post("/api/v1/tests"),
                        admin,
                        "{\"title\":\"Ngữ pháp " + token + "\",\"purpose\":\"TEACHING\"}")
                    .andExpect(status().isCreated()),
                "$.id"));
    assertThat(ids(admin, "?q=" + token.toUpperCase())).containsExactly(id.toString());
    assertThat(ids(admin, "?q=%25" + token)).isEmpty();
  }

  private List<String> ids(TestUser as, String query) throws Exception {
    String body =
        call(get("/api/v1/tests" + query), as)
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JsonPath.read(body, "$[*].id");
  }

  private static String options(int n) {
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < n; i++) {
      sb.append(i == 0 ? "" : ",")
          .append("{\"text\":\"o")
          .append(i)
          .append("\",\"correct\":")
          .append(i == 0)
          .append('}');
    }
    return sb.toString();
  }

  private static String draftWithQuestion(String type, String options) {
    return """
        {"title":"Bài kiểm tra","groups":[{"kind":"SINGLE","questions":[{"type":"%s","prompt":"Q","skill":"READING",
          "points":1,"options":[%s]}]}]}
        """
        .formatted(type, options);
  }
}
