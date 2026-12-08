package com.englishplatform.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.identity.Role;
import com.englishplatform.support.ApiTestSupport;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Yêu cầu tư vấn (002 FR-S21, S-US4.1, S-US4.2, spec M-12): một yêu cầu đang mở mỗi người, giáo vụ
 * xử lý kèm người và thời điểm, không chuyển ngược, giáo vụ được báo trong ≤ 5 s.
 */
class ConsultationIT extends ApiTestSupport {

  private static final String BODY =
      "{\"phone\":\"0901 234 567\",\"preferredTime\":\"Tối thứ 3\",\"note\":\"Muốn học IELTS\"}";

  /** Mốc thời gian đầu mỗi dòng ghi chú xử lý: {@code [dd/MM/yyyy HH:mm] }. */
  private static final String STAMP = "\\[\\d{2}/\\d{2}/\\d{4} \\d{2}:\\d{2}\\] ";

  @Autowired JdbcTemplate jdbc;

  private org.springframework.test.web.servlet.ResultActions create(TestUser s, String body)
      throws Exception {
    return call(post("/api/v1/consultation-requests"), s, body);
  }

  private UUID created(TestUser s) throws Exception {
    return UUID.fromString(read(create(s, BODY).andExpect(status().isCreated()), "$.id"));
  }

  private org.springframework.test.web.servlet.ResultActions update(
      TestUser admin, UUID id, String body) throws Exception {
    return call(patch("/api/v1/consultation-requests/" + id), admin, body);
  }

  @Test
  void prospectSendsRequestAndSeesOnlyOwn() throws Exception {
    TestUser prospect = createProspect();
    TestUser other = createProspect();
    create(prospect, BODY)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("NEW"))
        .andExpect(jsonPath("$.phone").value("0901 234 567"))
        .andExpect(jsonPath("$.preferredTime").value("Tối thứ 3"));
    created(other);

    call(get("/api/v1/me/consultation-requests"), prospect)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].note").value("Muốn học IELTS"))
        .andExpect(jsonPath("$[0].handlerNote").doesNotExist());
  }

  @Test
  void phoneIsRequiredOtherFieldsOptional() throws Exception {
    TestUser prospect = createProspect();
    create(prospect, "{\"preferredTime\":\"Sáng\"}").andExpect(status().isBadRequest());
    create(prospect, "{\"phone\":\"  \"}").andExpect(status().isBadRequest());
    create(prospect, "{\"phone\":\"abc\"}").andExpect(status().isBadRequest());
    create(prospect, "{\"phone\":\"0901234567\"}")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.preferredTime").doesNotExist());
  }

  @Test
  void enrolledStudentCanAlsoRequest() throws Exception {
    created(user(Role.STUDENT));
  }

  @Test
  void openRequestBlocksAnotherUntilClosed() throws Exception {
    TestUser prospect = createProspect();
    TestUser admin = user(Role.ADMIN);
    UUID id = created(prospect);
    create(prospect, BODY)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CONSULTATION_OPEN_EXISTS"));

    // "Đã liên hệ" vẫn là đang mở (M-12)
    update(admin, id, "{\"status\":\"CONTACTED\",\"handlerNote\":\"Đã gọi, hẹn gọi lại\"}")
        .andExpect(status().isOk());
    create(prospect, BODY).andExpect(status().isConflict());

    update(admin, id, "{\"status\":\"CLOSED\"}").andExpect(status().isOk());
    created(prospect);
  }

  @Test
  void concurrentRequestsCreateOnlyOne() throws Exception {
    for (int round = 0; round < 3; round++) {
      TestUser prospect = createProspect();
      CountDownLatch start = new CountDownLatch(1);
      ExecutorService pool = Executors.newFixedThreadPool(2);
      List<Future<Integer>> results = new ArrayList<>();
      try {
        for (int i = 0; i < 2; i++) {
          results.add(
              pool.submit(
                  () -> {
                    start.await();
                    return create(prospect, BODY).andReturn().getResponse().getStatus();
                  }));
        }
        start.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> f : results) {
          statuses.add(f.get(60, TimeUnit.SECONDS));
        }
        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
      } finally {
        pool.shutdownNow();
      }
      assertThat(
              jdbc.queryForObject(
                  "select count(*) from consultation_request where student_id = ?",
                  Long.class,
                  prospect.id()))
          .isOne();
    }
  }

  @Test
  void adminListsFiltersAndHandlesRequests() throws Exception {
    TestUser prospect = createProspect();
    TestUser admin = user(Role.ADMIN);
    UUID id = created(prospect);

    String list =
        call(get("/api/v1/consultation-requests?status=NEW"), admin)
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String row = "$[?(@.id == '" + id + "')]";
    assertThat(JsonPath.<List<String>>read(list, row + ".studentEmail"))
        .containsExactly(prospect.email());
    assertThat(JsonPath.<List<String>>read(list, row + ".studentName")).hasSize(1);
    assertThat(JsonPath.<List<String>>read(list, row + ".phone")).containsExactly("0901 234 567");
    assertThat(JsonPath.<List<String>>read(list, row + ".studentId"))
        .containsExactly(prospect.id().toString());
    assertThat(JsonPath.<List<String>>read(list, "$[*].status")).containsOnly("NEW");

    update(admin, id, "{\"status\":\"CONTACTED\",\"handlerNote\":\"Đã gọi\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CONTACTED"))
        .andExpect(jsonPath("$.handledBy").value(admin.id().toString()))
        .andExpect(jsonPath("$.handledAt").exists())
        .andExpect(jsonPath("$.handlerNote").value(matchesPattern(STAMP + "Đã gọi")));
    String contacted =
        call(get("/api/v1/consultation-requests?status=CONTACTED"), admin)
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(JsonPath.<List<String>>read(contacted, "$[*].id")).contains(id.toString());
    String fresh =
        call(get("/api/v1/consultation-requests?status=NEW"), admin)
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(JsonPath.<List<String>>read(fresh, "$[*].id")).doesNotContain(id.toString());

    // ghi chú mới được nối thêm, không ghi đè (review U7 F7)
    update(admin, id, "{\"status\":\"CLOSED\",\"handlerNote\":\"Đã đăng ký\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CLOSED"))
        .andExpect(
            jsonPath("$.handlerNote")
                .value(matchesPattern(STAMP + "Đã gọi\n" + STAMP + "Đã đăng ký")));
    // chuyển ngược → 409
    update(admin, id, "{\"status\":\"CONTACTED\"}")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));
    update(admin, id, "{\"status\":\"NEW\"}")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));
    update(admin, UUID.randomUUID(), "{\"status\":\"CLOSED\"}").andExpect(status().isNotFound());
  }

  /** Review U7 F3: hồ sơ học viên phía giáo vụ lọc yêu cầu theo học viên. */
  @Test
  void adminFiltersByStudent() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser prospect = createProspect();
    UUID mine = created(prospect);
    UUID others = created(createProspect());
    String list =
        call(get("/api/v1/consultation-requests?studentId=" + prospect.id()), admin)
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(JsonPath.<List<String>>read(list, "$[*].id"))
        .containsExactly(mine.toString())
        .doesNotContain(others.toString());
    call(get("/api/v1/consultation-requests?studentId=" + prospect.id() + "&status=CLOSED"), admin)
        .andExpect(jsonPath("$.length()").value(0));
  }

  /**
   * Review U7 F5: hai giáo vụ cùng thao tác ("Đóng" và "Đã liên hệ"). Khóa dòng nên người sau thấy
   * trạng thái mới: không bao giờ mở lại yêu cầu đã đóng, cuối cùng luôn {@code CLOSED}.
   */
  @Test
  void concurrentUpdatesNeverReopenAClosedRequest() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser second = user(Role.ADMIN);
    for (int round = 0; round < 4; round++) {
      UUID id = created(createProspect());
      CountDownLatch start = new CountDownLatch(1);
      ExecutorService pool = Executors.newFixedThreadPool(2);
      List<Future<Integer>> results = new ArrayList<>();
      try {
        results.add(
            pool.submit(
                () -> {
                  start.await();
                  return update(admin, id, "{\"status\":\"CLOSED\"}")
                      .andReturn()
                      .getResponse()
                      .getStatus();
                }));
        results.add(
            pool.submit(
                () -> {
                  start.await();
                  return update(second, id, "{\"status\":\"CONTACTED\"}")
                      .andReturn()
                      .getResponse()
                      .getStatus();
                }));
        start.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> f : results) {
          statuses.add(f.get(60, TimeUnit.SECONDS));
        }
        assertThat(statuses.getFirst()).isEqualTo(200);
        assertThat(statuses.get(1)).isIn(200, 409);
      } finally {
        pool.shutdownNow();
      }
      assertThat(
              jdbc.queryForObject(
                  "select status from consultation_request where id = ?", String.class, id))
          .isEqualTo("CLOSED");
    }
  }

  /**
   * Review U7 F5: thao tác trên bản đọc cũ ("Đã liên hệ" sau khi yêu cầu đã đóng và học viên đã gửi
   * yêu cầu mới) nhận 409, không phải 500, và không mở lại yêu cầu cũ.
   */
  @Test
  void staleUpdateAfterNewRequestIsConflictNotServerError() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser prospect = createProspect();
    UUID old = created(prospect);
    update(admin, old, "{\"status\":\"CLOSED\"}").andExpect(status().isOk());
    UUID fresh = created(prospect);

    update(admin, old, "{\"status\":\"CONTACTED\"}")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));
    assertThat(
            jdbc.queryForObject(
                "select status from consultation_request where id = ?", String.class, old))
        .isEqualTo("CLOSED");
    assertThat(
            jdbc.queryForObject(
                "select status from consultation_request where id = ?", String.class, fresh))
        .isEqualTo("NEW");
  }

  @Test
  void newDirectlyClosedIsAllowed() throws Exception {
    TestUser admin = user(Role.ADMIN);
    UUID id = created(createProspect());
    update(admin, id, "{\"status\":\"CLOSED\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.handlerNote").doesNotExist());
  }

  @Test
  void everyAdminIsNotifiedWithinFiveSeconds() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser second = user(Role.ADMIN);
    TestUser prospect = createProspect();
    created(prospect);
    for (TestUser a : List.of(admin, second)) {
      await()
          .atMost(Duration.ofSeconds(5))
          .until(
              () ->
                  jdbc.queryForObject(
                          "select count(*) from notification where user_id = ? and type = ?",
                          Long.class,
                          a.id(),
                          "CONSULTATION_REQUESTED")
                      == 1);
    }
  }
}
