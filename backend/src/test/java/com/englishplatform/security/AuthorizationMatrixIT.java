package com.englishplatform.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.catalog.EnrollmentApi;
import com.englishplatform.catalog.internal.course.CoursePackage;
import com.englishplatform.catalog.internal.course.CourseService;
import com.englishplatform.catalog.internal.enrollment.EnrollmentService;
import com.englishplatform.identity.Role;
import com.englishplatform.learning.internal.path.DiagnosisSnapshot;
import com.englishplatform.learning.internal.path.LearningPath;
import com.englishplatform.learning.internal.path.LearningPathRepository;
import com.englishplatform.learning.internal.path.Milestone;
import com.englishplatform.learning.internal.path.PathSpec;
import com.englishplatform.learning.internal.test.authoring.Skill;
import com.englishplatform.scheduling.internal.availability.AvailabilityRule;
import com.englishplatform.scheduling.internal.availability.AvailabilityRuleRepository;
import com.englishplatform.support.ApiTestSupport;
import com.jayway.jsonpath.JsonPath;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Ma trận quyền T140 (NFR-SEC-01, NFR-SEC-02, FR-003): mọi endpoint nghiệp vụ × mỗi vai trò. Không
 * đăng nhập → 401; sai vai trò → 403; đúng vai trò nhưng không phải dữ liệu của mình → 404. Thân
 * request hợp lệ để kết quả do phân quyền quyết định, không phải do kiểm tra dữ liệu.
 *
 * <p>Endpoint mới chưa khai báo ở đây làm {@link #everyEndpointIsInTheMatrix} đỏ. Lệnh ghi được
 * phép không chạy ở đây (đổi dữ liệu dùng chung của ma trận): IT của từng module và {@link
 * OwnershipHardeningIT} phủ phần này.
 */
class AuthorizationMatrixIT extends ApiTestSupport {

  private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

  /**
   * {@code PROSPECT}: STUDENT {@code ACTIVE} chưa có ghi danh nào (002 R-01). {@code GRADER}:
   * TEACHER không phụ trách học viên S, được giao chấm ở U5. Với dòng 001 hai actor này mang kỳ
   * vọng của {@code OTHER_STUDENT}/{@code OTHER_TEACHER} ({@link #mirrorNewActors}).
   */
  private enum Actor {
    ADMIN,
    TEACHER,
    STUDENT,
    OTHER_TEACHER,
    OTHER_STUDENT,
    PROSPECT,
    GRADER
  }

  private static final Actor A = Actor.ADMIN;
  private static final Actor T = Actor.TEACHER;
  private static final Actor S = Actor.STUDENT;
  private static final Actor OT = Actor.OTHER_TEACHER;
  private static final Actor OS = Actor.OTHER_STUDENT;
  private static final Actor P = Actor.PROSPECT;
  private static final Actor G = Actor.GRADER;

  /** {@code allowed} phải trả 2xx (chỉ chạy với GET); {@code denied}: actor → mã mong đợi. */
  private record Row(
      HttpMethod method,
      String template,
      String path,
      String body,
      Set<Actor> allowed,
      Map<Actor, Integer> denied) {

    Row ok(Actor... actors) {
      allowed.addAll(List.of(actors));
      return this;
    }

    Row forbidden(Actor... actors) {
      for (Actor a : actors) {
        denied.put(a, 403);
      }
      return this;
    }

    Row notFound(Actor... actors) {
      for (Actor a : actors) {
        denied.put(a, 404);
      }
      return this;
    }

    String key() {
      return method + " " + template;
    }
  }

  private final List<Row> rows = new ArrayList<>();

  private Row row(HttpMethod method, String template, String body, Object... ids) {
    String path = template;
    for (Object id : ids) {
      path = path.replaceFirst("\\{[^}]+}", id.toString());
    }
    Row row =
        new Row(
            method, template, path, body, EnumSet.noneOf(Actor.class), new EnumMap<>(Actor.class));
    rows.add(row);
    return row;
  }

  private Row get(String template, Object... ids) {
    return row(HttpMethod.GET, template, null, ids);
  }

  private Row post(String template, String body, Object... ids) {
    return row(HttpMethod.POST, template, body, ids);
  }

  private Row putJson(String template, String body, Object... ids) {
    return row(HttpMethod.PUT, template, body, ids);
  }

  @Autowired CourseService courseService;
  @Autowired EnrollmentService enrollmentService;
  @Autowired EnrollmentApi enrollmentApi;
  @Autowired AvailabilityRuleRepository rules;
  @Autowired JdbcTemplate jdbc;
  @Autowired LearningPathRepository learningPaths;
  @Autowired PlatformTransactionManager txManager;

  @Autowired
  @Qualifier("requestMappingHandlerMapping")
  RequestMappingHandlerMapping mappings;

  private final Map<Actor, TestUser> people = new EnumMap<>(Actor.class);

  private Instant at(int days, int hour) {
    return LocalDate.ofInstant(clock.instant(), VN)
        .plusDays(days)
        .atTime(hour, 0)
        .atZone(VN)
        .toInstant();
  }

  /** Dữ liệu dựng sẵn cho các dòng ma trận; unit 002 thêm trường khi cần. */
  private record Fixture(
      UUID t,
      UUID s,
      UUID courseId,
      CoursePackage pkg,
      UUID enrollment,
      String path,
      UUID pathId,
      UUID goal,
      UUID dayOff,
      UUID done,
      UUID assignment,
      UUID future,
      UUID request,
      UUID notification,
      String today) {}

  /**
   * Dựng dữ liệu của cặp TEACHER–STUDENT và khai báo ma trận: {@link #rowsBase} (001) rồi mỗi vùng
   * 002 một phương thức; mỗi unit chỉ sửa phương thức của mình.
   */
  private void buildMatrix() throws Exception {
    Fixture f = buildFixture();
    rowsBase(f);
    mirrorNewActors(List.copyOf(rows));
    rowsIdentity002(f);
    rowsAuthoring002(f);
    rowsTopics002(f);
    rowsAttempt002(f);
    rowsCatalog002(f);
    rowsAssignment002(f);
    rowsSingleTeacher002(f);
    rowsAudit002(f);
    rowsPathDraft003(f);
    rowsAi(f);
  }

  /** Dòng 001: actor mới kỳ vọng như actor "người ngoài" cùng vai trò. */
  private static void mirrorNewActors(List<Row> baseRows) {
    for (Row row : baseRows) {
      copyExpectation(row, OS, P);
      copyExpectation(row, OT, G);
    }
  }

  private static void copyExpectation(Row row, Actor from, Actor to) {
    if (row.allowed().contains(from)) {
      row.allowed().add(to);
    }
    Integer code = row.denied().get(from);
    if (code != null) {
      row.denied().put(to, code);
    }
  }

  /** U2: đăng ký, xác thực, {@code /me/student-status}, lọc nguồn người dùng. */
  private void rowsIdentity002(Fixture f) {
    get("/api/v1/me/student-status").ok(S, OS, P).forbidden(A, T, OT, G);
    // T244: cờ tiềm năng / đang học cho bộ lọc danh sách học viên của giáo vụ
    get("/api/v1/students/enrollment-flags").ok(A).forbidden(T, S, OT, OS, P, G);
    // cùng mapping với dòng 001 GET /users, gọi kèm bộ lọc nguồn mới
    Row bySource =
        new Row(
            HttpMethod.GET,
            "/api/v1/users",
            "/api/v1/users?source=SELF&status=PENDING_EMAIL_VERIFICATION",
            null,
            EnumSet.noneOf(Actor.class),
            new EnumMap<>(Actor.class));
    rows.add(bySource);
    bySource.ok(A).forbidden(T, S, OT, OS, P, G);
    // PUT /students/{id}/guardian-consent: giữ dòng 001 (nhánh SELF phủ ở GuardianConsentIT)
  }

  /**
   * U3: soạn bài, phiên bản, âm thanh, cài đặt test đầu vào. Bài riêng và tệp âm thanh của T: giáo
   * vụ và T được; giáo viên khác (OT, G) 404; học viên (S, OS, PROSPECT) 403 ở endpoint soạn bài,
   * 404 ở phát âm thanh (mọi người đã đăng nhập gọi được, không có quyền thì 404 — NFR-SEC-09).
   */
  private void rowsAuthoring002(Fixture f) throws Exception {
    TestUser teacher = people.get(T);
    UUID test =
        UUID.fromString(
            read(
                call(
                        httpPost("/api/v1/tests"),
                        teacher,
                        "{\"title\":\"Bài riêng\",\"purpose\":\"TEACHING\"}")
                    .andExpect(status().isCreated()),
                "$.id"));
    byte[] mp3 =
        java.util.Arrays.copyOf("ID3".getBytes(java.nio.charset.StandardCharsets.UTF_8), 64);
    UUID asset =
        UUID.fromString(
            read(
                mvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                            .multipart("/api/v1/test-media")
                            .file(
                                new org.springframework.mock.web.MockMultipartFile(
                                    "file", "a.mp3", "audio/mpeg", mp3))
                            .header("Authorization", "Bearer " + login(teacher.email())))
                    .andExpect(status().isCreated()),
                "$.assetId"));
    String draft = "{\"title\":\"Bài kiểm tra\",\"cefrBands\":[20,40,60,75,90],\"groups\":[]}";

    get("/api/v1/tests").ok(A, T, OT, G).forbidden(S, OS, P);
    post("/api/v1/tests", "{\"title\":\"B\",\"purpose\":\"TEACHING\"}")
        .ok(A, T, OT, G)
        .forbidden(S, OS, P);
    get("/api/v1/tests/{id}", test).ok(A, T).notFound(OT, G).forbidden(S, OS, P);
    get("/api/v1/tests/{id}/draft", test).ok(A, T).notFound(OT, G).forbidden(S, OS, P);
    putJson("/api/v1/tests/{id}/draft", draft, test).ok(A, T).notFound(OT, G).forbidden(S, OS, P);
    post("/api/v1/tests/{id}/publish", null, test).ok(A, T).notFound(OT, G).forbidden(S, OS, P);
    post("/api/v1/tests/{id}/unpublish", null, test).ok(A, T).notFound(OT, G).forbidden(S, OS, P);
    post("/api/v1/tests/{id}/duplicate", null, test).ok(A, T).notFound(OT, G).forbidden(S, OS, P);
    row(HttpMethod.DELETE, "/api/v1/tests/{id}", null, test)
        .ok(A, T)
        .notFound(OT, G)
        .forbidden(S, OS, P);
    post("/api/v1/tests/{id}/preview", null, test).ok(A, T).notFound(OT, G).forbidden(S, OS, P);
    post("/api/v1/tests/{id}/preview/score", "{\"answers\":[]}", test)
        .ok(A, T)
        .notFound(OT, G)
        .forbidden(S, OS, P);
    post("/api/v1/test-media", null).ok(A, T, OT, G).forbidden(S, OS, P);
    get("/api/v1/test-media/{assetId}", asset).ok(A, T).notFound(OT, G, S, OS, P);
    get("/api/v1/placement/setting").ok(A).forbidden(T, S, OT, OS, P, G);
    putJson("/api/v1/placement/setting", "{\"testId\":null}").ok(A).forbidden(T, S, OT, OS, P, G);
    putJson("/api/v1/placement/setting/aims/{goalType}", "{\"testId\":null}", "IELTS")
        .ok(A)
        .forbidden(T, S, OT, OS, P, G);
    get("/api/v1/scheduling/video-setting").ok(A).forbidden(T, S, OT, OS, P, G);
    putJson("/api/v1/scheduling/video-setting", "{\"provider\":null}")
        .ok(A)
        .forbidden(T, S, OT, OS, P, G);
  }

  /**
   * U9: danh mục chủ đề câu hỏi (FR-S29). Giáo vụ và mọi giáo viên đọc (chọn trong trình soạn); chỉ
   * giáo vụ thêm/sửa; học viên 403.
   */
  private void rowsTopics002(Fixture f) {
    UUID topic = UUID.randomUUID();
    jdbc.update(
        "insert into test_topic (id, name, active, created_at, updated_at)"
            + " values (?, ?, true, now(), now())",
        topic,
        "Chủ đề ma trận " + topic);
    get("/api/v1/test-topics").ok(A, T, OT, G).forbidden(S, OS, P);
    post("/api/v1/test-topics", "{\"name\":\"X\"}").ok(A).forbidden(T, S, OT, OS, P, G);
    row(HttpMethod.PATCH, "/api/v1/test-topics/{id}", "{\"active\":true}", topic)
        .ok(A)
        .forbidden(T, S, OT, OS, P, G);
  }

  /**
   * U5: test đầu vào, lượt làm, chấm (NFR-SEC-01/02, R-16). S có lượt đang mở trên bài công khai
   * của giáo vụ; G được giao chấm lượt đó; T là giáo viên phụ trách S (xem được, không chấm). Thao
   * tác làm bài chỉ chủ lượt: vai trò khác 403, học viên khác 404.
   */
  private void rowsAttempt002(Fixture f) throws Exception {
    TestUser admin = people.get(A);
    TestUser student = people.get(S);
    UUID test =
        UUID.fromString(
            read(
                call(
                        httpPost("/api/v1/tests"),
                        admin,
                        "{\"title\":\"Đầu vào ma trận\",\"purpose\":\"PLACEMENT\"}")
                    .andExpect(status().isCreated()),
                "$.id"));
    byte[] mp3 =
        java.util.Arrays.copyOf("ID3".getBytes(java.nio.charset.StandardCharsets.UTF_8), 64);
    UUID asset =
        UUID.fromString(
            read(
                mvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                            .multipart("/api/v1/test-media")
                            .file(
                                new org.springframework.mock.web.MockMultipartFile(
                                    "file", "p.mp3", "audio/mpeg", mp3))
                            .header("Authorization", "Bearer " + login(admin.email())))
                    .andExpect(status().isCreated()),
                "$.assetId"));
    call(
            httpPut("/api/v1/tests/" + test + "/draft"),
            admin,
            com.englishplatform.support.PlacementDrafts.draft(
                com.englishplatform.support.PlacementDrafts.ensureTopic(jdbc), asset, true, 30))
        .andExpect(status().isOk());
    call(httpPost("/api/v1/tests/" + test + "/publish"), admin).andExpect(status().isOk());
    call(httpPut("/api/v1/placement/setting"), admin, "{\"testId\":\"" + test + "\"}")
        .andExpect(status().isOk());
    String opened =
        call(httpPost("/api/v1/placement/attempts"), student)
            .andExpect(status().is2xxSuccessful())
            .andReturn()
            .getResponse()
            .getContentAsString();
    UUID attempt = UUID.fromString(JsonPath.read(opened, "$.id"));
    UUID question =
        UUID.fromString(
            JsonPath.<List<String>>read(opened, "$.paper.groups[*].questions[*].id").getFirst());
    UUID group =
        UUID.fromString(JsonPath.<List<String>>read(opened, "$.plays[*].groupId").getFirst());
    call(
            httpPut("/api/v1/attempts/" + attempt + "/grader"),
            admin,
            "{\"teacherId\":\"" + people.get(G).id() + "\"}")
        .andExpect(status().isNoContent());

    get("/api/v1/placement").ok(S, OS, P).forbidden(A, T, OT, G);
    post("/api/v1/placement/attempts", null).ok(S, OS, P).forbidden(A, T, OT, G);
    get("/api/v1/attempts/{id}", attempt).ok(S, A, G, T).notFound(OT, OS, P);
    putJson(
            "/api/v1/attempts/{id}/answers/{questionId}",
            "{\"textAnswer\":\"x\"}",
            attempt,
            question)
        .ok(S)
        .notFound(OS, P)
        .forbidden(A, T, OT, G);
    post("/api/v1/attempts/{id}/submit", null, attempt)
        .ok(S)
        .notFound(OS, P)
        .forbidden(A, T, OT, G);
    post("/api/v1/attempts/{id}/groups/{groupId}/play", null, attempt, group)
        .ok(S)
        .notFound(OS, P)
        .forbidden(A, T, OT, G);
    post("/api/v1/attempts/{id}/audio-issue", null, attempt)
        .ok(S)
        .notFound(OS, P)
        .forbidden(A, T, OT, G);
    putJson(
            "/api/v1/attempts/{id}/questions/{questionId}/unknown-words",
            "{\"words\":[\"teacher\"]}",
            attempt,
            question)
        .ok(S)
        .notFound(OS, P)
        .forbidden(A, T, OT, G);
    get("/api/v1/me/attempts").ok(S, OS, P).forbidden(A, T, OT, G);
    get("/api/v1/grading/attempts").ok(A, T, OT, G).forbidden(S, OS, P);
    putJson(
            "/api/v1/attempts/{id}/grader",
            "{\"teacherId\":\"" + people.get(G).id() + "\"}",
            attempt)
        .ok(A)
        .forbidden(T, S, OT, OS, P, G);
    putJson("/api/v1/attempts/{id}/answers/{questionId}/grade", "{\"points\":1}", attempt, question)
        .ok(A, G)
        .notFound(T, OT)
        .forbidden(S, OS, P);
    post("/api/v1/students/{id}/placement-retake", null, f.s()).ok(A).forbidden(T, S, OT, OS, P, G);
    // tệp âm thanh của bài đầu vào: người có lượt làm tải được (NFR-SEC-09)
    get("/api/v1/test-media/{assetId}", asset).ok(A, S).notFound(T, OT, OS, P, G);
  }

  /**
   * U7: tư vấn, tự ghi danh, gói mở bán (FR-S21–S24). Endpoint của học viên: S, OS, PROSPECT được;
   * A, T, OT, G 403; hủy ghi danh của người khác 404. Endpoint giáo vụ: chỉ A. {@code PUT
   * /packages/{id}} và {@code PUT /enrollments/{id}/teacher} giữ dòng 001.
   */
  private void rowsCatalog002(Fixture f) throws Exception {
    TestUser prospect = people.get(P);
    UUID consultation =
        id(
            call(httpPost("/api/v1/consultation-requests"), prospect, "{\"phone\":\"0901234567\"}")
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString());

    get("/api/v1/offerings").ok(S, OS, P).forbidden(A, T, OT, G);
    get("/api/v1/offerings/payment-instructions").ok(S, OS, P).forbidden(A, T, OT, G);
    post("/api/v1/me/enrollments", "{\"packageId\":\"" + f.pkg().getId() + "\"}")
        .ok(S, OS, P)
        .forbidden(A, T, OT, G);
    // ghi danh của S (do giáo vụ tạo): học viên khác 404; chính S nhận 409 (phủ ở SelfEnrollmentIT)
    post("/api/v1/me/enrollments/{id}/cancel", null, f.enrollment())
        .ok(S)
        .notFound(OS, P)
        .forbidden(A, T, OT, G);
    post("/api/v1/consultation-requests", "{\"phone\":\"0901234567\"}")
        .ok(S, OS, P)
        .forbidden(A, T, OT, G);
    get("/api/v1/me/consultation-requests").ok(S, OS, P).forbidden(A, T, OT, G);
    get("/api/v1/consultation-requests").ok(A).forbidden(T, S, OT, OS, P, G);
    // review U7 F3: lọc theo học viên (hồ sơ học viên phía giáo vụ) — vẫn chỉ A
    Row byStudent =
        new Row(
            HttpMethod.GET,
            "/api/v1/consultation-requests",
            "/api/v1/consultation-requests?studentId=" + prospect.id(),
            null,
            EnumSet.noneOf(Actor.class),
            new EnumMap<>(Actor.class));
    rows.add(byStudent);
    byStudent.ok(A).forbidden(T, S, OT, OS, P, G);
    row(
            HttpMethod.PATCH,
            "/api/v1/consultation-requests/{id}",
            "{\"status\":\"CONTACTED\"}",
            consultation)
        .ok(A)
        .forbidden(T, S, OT, OS, P, G);
    // cùng mapping với dòng 001 GET /enrollments, gọi kèm bộ lọc mới
    Row selfMissing =
        new Row(
            HttpMethod.GET,
            "/api/v1/enrollments",
            "/api/v1/enrollments?source=SELF&teacherMissing=true",
            null,
            EnumSet.noneOf(Actor.class),
            new EnumMap<>(Actor.class));
    rows.add(selfMissing);
    selfMissing.ok(A, T, S, OT, OS, P, G);
  }

  /**
   * U8: giao bài kiểm tra trong dạy học (FR-S25). T phụ trách S và giao cho S một bài Dạy học có
   * nhóm nghe (S chưa bắt đầu). Giao, xem, hủy: A và T; giáo viên khác (OT, G) 404; học viên 403.
   * Bắt đầu lượt: chỉ S; học viên khác 404; nhân sự 403. Tệp âm thanh: người được giao tải được.
   */
  private void rowsAssignment002(Fixture f) throws Exception {
    TestUser teacher = people.get(T);
    UUID test =
        UUID.fromString(
            read(
                call(
                        httpPost("/api/v1/tests"),
                        teacher,
                        "{\"title\":\"Bài giao ma trận\",\"purpose\":\"TEACHING\"}")
                    .andExpect(status().isCreated()),
                "$.id"));
    byte[] mp3 =
        java.util.Arrays.copyOf("ID3".getBytes(java.nio.charset.StandardCharsets.UTF_8), 64);
    UUID asset =
        UUID.fromString(
            read(
                mvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                            .multipart("/api/v1/test-media")
                            .file(
                                new org.springframework.mock.web.MockMultipartFile(
                                    "file", "g.mp3", "audio/mpeg", mp3))
                            .header("Authorization", "Bearer " + login(teacher.email())))
                    .andExpect(status().isCreated()),
                "$.assetId"));
    call(
            httpPut("/api/v1/tests/" + test + "/draft"),
            teacher,
            com.englishplatform.support.PlacementDrafts.draft(
                com.englishplatform.support.PlacementDrafts.ensureTopic(jdbc), asset, false, 30))
        .andExpect(status().isOk());
    call(httpPost("/api/v1/tests/" + test + "/publish"), teacher).andExpect(status().isOk());
    String assignBody = "{\"testId\":\"" + test + "\",\"studentId\":\"" + f.s() + "\"}";
    UUID assignment =
        id(
            call(httpPost("/api/v1/test-assignments"), teacher, assignBody)
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString());

    post("/api/v1/test-assignments", assignBody).ok(A, T).notFound(OT, G).forbidden(S, OS, P);
    // cùng mapping GET /test-assignments, gọi kèm ?studentId= bắt buộc
    Row byStudent =
        new Row(
            HttpMethod.GET,
            "/api/v1/test-assignments",
            "/api/v1/test-assignments?studentId=" + f.s(),
            null,
            EnumSet.noneOf(Actor.class),
            new EnumMap<>(Actor.class));
    rows.add(byStudent);
    byStudent.ok(A, T).notFound(OT, G).forbidden(S, OS, P);
    row(HttpMethod.DELETE, "/api/v1/test-assignments/{id}", null, assignment)
        .ok(A, T)
        .notFound(OT, G)
        .forbidden(S, OS, P);
    post("/api/v1/test-assignments/{id}/attempts", null, assignment)
        .ok(S)
        .notFound(OS, P)
        .forbidden(A, T, OT, G);
    get("/api/v1/me/test-assignments").ok(S, OS, P).forbidden(A, T, OT, G);
    // review U8 F5: lần giao chưa có lượt làm không cấp quyền tải âm thanh (chỉ AttemptMediaGrant)
    get("/api/v1/test-media/{assetId}", asset).ok(A, T).notFound(S, OT, OS, P, G);
  }

  /** U10: một học viên một giáo viên — đổi giáo viên theo học viên (FR-S32, R-22). */
  private void rowsSingleTeacher002(Fixture f) {
    putJson(
            "/api/v1/students/{id}/teacher",
            "{\"teacherId\":\"" + people.get(OT).id() + "\",\"reason\":\"x\"}",
            f.s())
        .ok(A)
        .forbidden(T, S, OT, OS, P, G);
    // BUG-STU-005: học viên xem giáo viên phụ trách của mình; chưa có giáo viên → 404
    get("/api/v1/me/teacher").ok(S).notFound(OS, P).forbidden(A, T, OT, G);
  }

  /**
   * T044 (003 U3, SC-P04, NFR-SEC-01): bản nháp lộ trình — chỉ giáo vụ và giáo viên đang phụ trách;
   * mọi người khác (kể cả học viên chính chủ) nhận 404, không lộ sự tồn tại. Danh sách nháp dành
   * cho giáo vụ/giáo viên (giáo viên chỉ thấy học viên mình). Lộ trình đã lưu trữ đọc như lộ trình
   * đang dùng (học viên chính chủ xem được).
   */
  private void rowsPathDraft003(Fixture f) {
    DiagnosisSnapshot snapshot =
        new DiagnosisSnapshot(
            UUID.randomUUID(),
            clock.instant(),
            "A2",
            List.of(),
            List.of(Skill.SPEAKING),
            List.of(),
            List.of(),
            null,
            List.of());
    UUID draft =
        learningPaths
            .saveAndFlush(
                LearningPath.draftFromPlacement(
                    f.s(),
                    null,
                    new PathSpec(
                        "Nháp",
                        List.of(
                            new PathSpec.MilestoneSpec(
                                null,
                                "Chặng",
                                null,
                                Milestone.Status.PLANNED,
                                List.of(new PathSpec.TopicSpec(null, "Mục", null))))),
                    snapshot))
            .getId();
    post("/api/v1/students/{studentId}/path-draft", "{\"replace\":false}", f.s())
        .ok(A, T)
        .notFound(OT, S, OS, P, G);
    putJson(
            "/api/v1/path-drafts/{pathId}",
            "{\"version\":0,\"spec\":{\"title\":\"X\",\"milestones\":[]}}",
            draft)
        .ok(A, T)
        .notFound(OT, S, OS, P, G);
    post("/api/v1/path-drafts/{pathId}/approve", "{\"version\":0}", draft)
        .ok(A, T)
        .notFound(OT, S, OS, P, G);
    // DELETE kèm ?version= (khóa ma trận theo mẫu đường dẫn, không gồm query)
    Row discard = row(HttpMethod.DELETE, "/api/v1/path-drafts/{pathId}", null, draft);
    rows.remove(discard);
    rows.add(
        new Row(
                discard.method(),
                discard.template(),
                discard.path() + "?version=0",
                null,
                discard.allowed(),
                discard.denied())
            .ok(A, T)
            .notFound(OT, S, OS, P, G));
    get("/api/v1/path-drafts").ok(A, T, OT, G).forbidden(S, OS, P);
    get("/api/v1/students/{studentId}/learning-paths/archived", f.s())
        .ok(A, T, S)
        .notFound(OT, OS, P, G);
  }

  /**
   * Trợ lý AI local (Ollama/RAG): status/chat/vocab cho mọi người đã đăng nhập; learning-plan theo
   * quyền học viên/giáo viên phụ trách; tri thức RAG chỉ giáo vụ.
   */
  private void rowsAi(Fixture f) {
    UUID docId = UUID.fromString("a1000000-0000-0000-0000-000000000001");
    String docBody =
        "{\"title\":\"Tài liệu ma trận\",\"category\":\"GENERAL\",\"content\":\"Nội dung kiểm thử\"}";

    get("/api/v1/ai/status").ok(A, T, S, OT, OS, P, G);
    post("/api/v1/ai/chat", "{\"question\":\"Cách đặt lịch học?\"}").ok(A, T, S, OT, OS, P, G);
    post("/api/v1/ai/vocab/explain", "{\"word\":\"teacher\"}").ok(A, T, S, OT, OS, P, G);
    post("/api/v1/ai/learning-plan", "{\"studentId\":\"" + f.s() + "\",\"weeklyHours\":4}")
        .ok(A, T, S, OS, P)
        .notFound(OT, G);
    get("/api/v1/ai/knowledge").ok(A).forbidden(T, S, OT, OS, P, G);
    post("/api/v1/ai/knowledge", docBody).ok(A).forbidden(T, S, OT, OS, P, G);
    putJson("/api/v1/ai/knowledge/{id}", docBody, docId).ok(A).forbidden(T, S, OT, OS, P, G);
    row(HttpMethod.DELETE, "/api/v1/ai/knowledge/{id}", null, docId)
        .ok(A)
        .forbidden(T, S, OT, OS, P, G);
    post("/api/v1/ai/knowledge/reindex", null).ok(A).forbidden(T, S, OT, OS, P, G);
  }

  /**
   * T209 (rà soát Polish): nhánh quyền chưa có dòng riêng ở các unit. (1) Bài thư viện đã xuất bản
   * của giáo vụ: mọi giáo viên xem và nhân bản được, chỉ giáo vụ soạn (review U3 F2). (2) Lượt làm
   * bài được giao ({@code ASSIGNMENT}): giáo viên đang phụ trách xem và chấm được, giáo viên khác
   * và người chấm test đầu vào 404 (FR-S26, Clarifications 2026-11-29); đã bắt đầu lượt thì người
   * làm tải được âm thanh (review U8 F5).
   */
  private void rowsAudit002(Fixture f) throws Exception {
    TestUser admin = people.get(A);
    TestUser teacher = people.get(T);
    TestUser student = people.get(S);
    UUID library =
        UUID.fromString(
            read(
                call(
                        httpPost("/api/v1/tests"),
                        admin,
                        "{\"title\":\"Thư viện ma trận\",\"purpose\":\"TEACHING\"}")
                    .andExpect(status().isCreated()),
                "$.id"));
    byte[] mp3 =
        java.util.Arrays.copyOf("ID3".getBytes(java.nio.charset.StandardCharsets.UTF_8), 64);
    UUID asset =
        UUID.fromString(
            read(
                mvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                            .multipart("/api/v1/test-media")
                            .file(
                                new org.springframework.mock.web.MockMultipartFile(
                                    "file", "l.mp3", "audio/mpeg", mp3))
                            .header("Authorization", "Bearer " + login(admin.email())))
                    .andExpect(status().isCreated()),
                "$.assetId"));
    String draft =
        com.englishplatform.support.PlacementDrafts.draft(
            com.englishplatform.support.PlacementDrafts.ensureTopic(jdbc), asset, true, 30);
    call(httpPut("/api/v1/tests/" + library + "/draft"), admin, draft).andExpect(status().isOk());
    call(httpPost("/api/v1/tests/" + library + "/publish"), admin).andExpect(status().isOk());

    get("/api/v1/tests/{id}", library).ok(A, T, OT, G).forbidden(S, OS, P);
    post("/api/v1/tests/{id}/duplicate", null, library).ok(A, T, OT, G).forbidden(S, OS, P);
    putJson("/api/v1/tests/{id}/draft", draft, library)
        .ok(A)
        .notFound(T, OT, G)
        .forbidden(S, OS, P);
    post("/api/v1/tests/{id}/publish", null, library).ok(A).notFound(T, OT, G).forbidden(S, OS, P);

    UUID assignment =
        id(
            call(
                    httpPost("/api/v1/test-assignments"),
                    teacher,
                    "{\"testId\":\"" + library + "\",\"studentId\":\"" + f.s() + "\"}")
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString());
    String opened =
        call(httpPost("/api/v1/test-assignments/" + assignment + "/attempts"), student)
            .andExpect(status().is2xxSuccessful())
            .andReturn()
            .getResponse()
            .getContentAsString();
    UUID attempt = UUID.fromString(JsonPath.read(opened, "$.id"));
    UUID essay =
        UUID.fromString(
            JsonPath.<List<String>>read(
                    opened, "$.paper.groups[*].questions[?(@.type == 'ESSAY')].id")
                .getFirst());

    get("/api/v1/attempts/{id}", attempt).ok(S, A, T).notFound(OT, OS, P, G);
    putJson("/api/v1/attempts/{id}/answers/{questionId}/grade", "{\"points\":1}", attempt, essay)
        .ok(A, T)
        .notFound(OT, G)
        .forbidden(S, OS, P);
    get("/api/v1/test-media/{assetId}", asset).ok(A, S).notFound(T, OT, OS, P, G);
  }

  private Fixture buildFixture() throws Exception {
    TestUser admin = user(Role.ADMIN);
    TestUser teacher = user(Role.TEACHER);
    TestUser student = user(Role.STUDENT);
    people.put(A, admin);
    people.put(T, teacher);
    people.put(S, student);
    people.put(OT, user(Role.TEACHER));
    people.put(OS, user(Role.STUDENT));
    people.put(P, createProspect());
    people.put(G, user(Role.TEACHER));
    for (DayOfWeek d : DayOfWeek.values()) {
      rules.save(new AvailabilityRule(teacher.id(), d, LocalTime.of(6, 0), LocalTime.of(22, 0)));
    }
    UUID courseId =
        courseService
            .createCourse("Khóa " + UUID.randomUUID().toString().substring(0, 8), null)
            .getId();
    CoursePackage pkg =
        courseService.createPackage(
            courseId, new CourseService.PackageSpec("Gói", 12, 45, 90, 1_000_000));
    UUID enrollment =
        enrollmentService.create(student.id(), pkg.getId(), teacher.id(), null, admin.id()).getId();
    new TransactionTemplate(txManager)
        .executeWithoutResult(s -> enrollmentApi.activateOnFirstPayment(enrollment));

    String path =
        "{\"title\":\"Lộ trình\",\"milestones\":[{\"title\":\"Chặng\",\"topics\":[{\"title\":\"A\"}]}]}";
    UUID pathId =
        id(
            call(httpPost("/api/v1/students/" + student.id() + "/learning-path"), teacher, path)
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString());
    UUID goal =
        id(
            call(
                    httpPost("/api/v1/students/" + student.id() + "/goals"),
                    teacher,
                    "{\"type\":\"IELTS\",\"target\":\"6.5\"}")
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString());
    UUID dayOff =
        id(
            call(
                    httpPost("/api/v1/teachers/" + teacher.id() + "/availability/exceptions"),
                    teacher,
                    "{\"date\":\"" + LocalDate.now(VN).plusDays(25) + "\"}")
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString());

    Instant doneStart = at(2, 10);
    UUID done = book(student, enrollment, doneStart);
    clock.set(doneStart.plus(Duration.ofMinutes(50)));
    call(httpPost("/api/v1/sessions/" + done + "/outcome"), teacher, "{\"outcome\":\"COMPLETED\"}")
        .andExpect(status().isOk());
    awaitReport(done);
    call(
            httpPut("/api/v1/sessions/" + done + "/report"),
            teacher,
            "{\"scores\":{\"listening\":3},\"comment\":\"Tốt\",\"assignments\":[{\"title\":\"Bài\"}]}")
        .andExpect(status().isOk());
    UUID assignment =
        UUID.fromString(
            read(
                call(
                    org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                        "/api/v1/assignments?studentId=" + student.id()),
                    student),
                "$[0].id"));
    Instant futureStart = at(3, 10);
    UUID future = book(student, enrollment, futureStart);
    UUID request =
        id(
            call(
                    httpPost("/api/v1/data-subject-requests"),
                    admin,
                    "{\"studentId\":\""
                        + student.id()
                        + "\",\"requesterName\":\"A\",\"type\":\"ACCESS\",\"receivedOn\":\""
                        + LocalDate.now(VN)
                        + "\"}")
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString());
    UUID notification = awaitNotification(student);

    return new Fixture(
        teacher.id(),
        student.id(),
        courseId,
        pkg,
        enrollment,
        path,
        pathId,
        goal,
        dayOff,
        done,
        assignment,
        future,
        request,
        notification,
        LocalDate.now(VN).toString());
  }

  /** Toàn bộ dòng của 001 (không đổi hành vi). */
  private void rowsBase(Fixture f) {
    UUID t = f.t();
    UUID s = f.s();
    UUID courseId = f.courseId();
    CoursePackage pkg = f.pkg();
    UUID enrollment = f.enrollment();
    String path = f.path();
    UUID pathId = f.pathId();
    UUID goal = f.goal();
    UUID dayOff = f.dayOff();
    UUID done = f.done();
    UUID assignment = f.assignment();
    UUID future = f.future();
    UUID request = f.request();
    UUID notification = f.notification();
    String today = f.today();

    // identity
    get("/api/v1/me").ok(A, T, S, OT, OS);
    row(HttpMethod.PATCH, "/api/v1/me", "{}").ok(A, T, S, OT, OS);
    post("/api/v1/me/consents", "{\"policyVersion\":\"x\"}").ok(A, T, S, OT, OS);
    post(
            "/api/v1/me/change-password",
            "{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"MatKhauMoi9\"}")
        .ok(A, T, S, OT, OS);
    get("/api/v1/users").ok(A).forbidden(T, S, OT, OS);
    get("/api/v1/users/{id}", s).ok(A).forbidden(T, S, OT, OS);
    get("/api/v1/users/{id}/policy-consents", s).ok(A).forbidden(T, S, OT, OS);
    get("/api/v1/users/{userId}/notifications", s).ok(A).forbidden(T, S, OT, OS);
    post("/api/v1/users", "{\"email\":\"m@test.local\",\"fullName\":\"M\",\"role\":\"TEACHER\"}")
        .ok(A)
        .forbidden(T, S, OT, OS);
    row(HttpMethod.PATCH, "/api/v1/users/{id}/status", "{\"status\":\"INACTIVE\"}", s)
        .ok(A)
        .forbidden(T, S, OT, OS);
    post("/api/v1/users/{id}/resend-invite", null, s).ok(A).forbidden(T, S, OT, OS);
    String consent =
        "{\"guardianName\":\"M\",\"relationship\":\"Mẹ\",\"guardianContact\":\"09\","
            + "\"consentedOn\":\"2026-01-15\"}";
    get("/api/v1/students/{studentId}/guardian-consent", s)
        .ok()
        .notFound(A)
        .forbidden(T, S, OT, OS);
    putJson("/api/v1/students/{studentId}/guardian-consent", consent, s)
        .ok(A)
        .forbidden(T, S, OT, OS);
    String dsr =
        "{\"studentId\":\""
            + s
            + "\",\"requesterName\":\"A\",\"type\":\"ACCESS\",\"receivedOn\":\""
            + today
            + "\"}";
    get("/api/v1/data-subject-requests").ok(A).forbidden(T, S, OT, OS);
    post("/api/v1/data-subject-requests", dsr).ok(A).forbidden(T, S, OT, OS);
    post("/api/v1/data-subject-requests/{id}/reject", "{\"resolutionNote\":\"x\"}", request)
        .ok(A)
        .forbidden(T, S, OT, OS);
    post("/api/v1/data-subject-requests/{id}/complete-access", null, request)
        .ok(A)
        .forbidden(T, S, OT, OS);
    post("/api/v1/data-subject-requests/{id}/anonymize", "{\"confirm\":true}", request)
        .ok(A)
        .forbidden(T, S, OT, OS);

    // catalog
    get("/api/v1/courses").ok(A, T, S, OT, OS);
    post("/api/v1/courses", "{\"name\":\"K\"}").ok(A).forbidden(T, S, OT, OS);
    putJson("/api/v1/courses/{id}", "{\"name\":\"K\",\"status\":\"ACTIVE\"}", courseId)
        .ok(A)
        .forbidden(T, S, OT, OS);
    get("/api/v1/packages").ok(A, T, S, OT, OS);
    String packageBody =
        "{\"courseId\":\""
            + courseId
            + "\",\"name\":\"G\",\"sessionCount\":6,\"sessionMinutes\":45,\"validityDays\":90,"
            + "\"priceVnd\":1000000}";
    post("/api/v1/packages", packageBody).ok(A).forbidden(T, S, OT, OS);
    putJson(
            "/api/v1/packages/{id}",
            "{\"name\":\"G\",\"sessionCount\":6,\"sessionMinutes\":45,\"validityDays\":90,"
                + "\"priceVnd\":1000000,\"status\":\"ACTIVE\"}",
            pkg.getId())
        .ok(A)
        .forbidden(T, S, OT, OS);
    post(
            "/api/v1/enrollments",
            "{\"studentId\":\""
                + s
                + "\",\"packageId\":\""
                + pkg.getId()
                + "\",\"teacherId\":\""
                + t
                + "\"}")
        .ok(A)
        .forbidden(T, S, OT, OS);
    get("/api/v1/enrollments").ok(A, T, S, OT, OS);
    get("/api/v1/enrollments/{id}", enrollment).ok(A, T, S).notFound(OT, OS);
    get("/api/v1/enrollments/{id}/teacher-history", enrollment).ok(A).forbidden(T, S, OT, OS);
    putJson(
            "/api/v1/enrollments/{id}/teacher",
            "{\"teacherId\":\"" + people.get(OT).id() + "\",\"reason\":\"x\"}",
            enrollment)
        .ok(A)
        .forbidden(T, S, OT, OS);
    post(
            "/api/v1/enrollments/{id}/extend",
            "{\"newExpiresAt\":\"" + clock.instant().plus(Duration.ofDays(30)) + "\"}",
            enrollment)
        .ok(A)
        .forbidden(T, S, OT, OS);
    post("/api/v1/enrollments/{id}/cancel", "{\"reason\":\"x\"}", enrollment)
        .ok(A)
        .forbidden(T, S, OT, OS);
    get("/api/v1/teachers/{id}/profile", t).ok(A, T).notFound(OT).forbidden(S, OS);
    putJson("/api/v1/teachers/{id}/profile", "{\"bio\":\"x\"}", t)
        .ok(A, T)
        .notFound(OT)
        .forbidden(S, OS);
    putJson(
            "/api/v1/teachers/{id}/meeting-url",
            "{\"meetingUrl\":\"https://meet.google.com/abc-defg-hij\"}",
            t)
        .ok(A, T)
        .notFound(OT)
        .forbidden(S, OS);
    get("/api/v1/students/{id}/profile", s).ok(A, T, S).notFound(OT, OS);
    putJson("/api/v1/students/{id}/profile", "{\"notes\":\"x\"}", s).ok(A).forbidden(T, S, OT, OS);
    get("/api/v1/students").ok(A, T, OT).forbidden(S, OS);

    // billing
    get("/api/v1/enrollments/{enrollmentId}/payments", enrollment)
        .ok(A, S)
        .forbidden(T, OT)
        .notFound(OS);
    post(
            "/api/v1/enrollments/{enrollmentId}/payments",
            "{\"amountVnd\":1000,\"paidAt\":\"" + today + "\",\"method\":\"CASH\"}",
            enrollment)
        .ok(A)
        .forbidden(T, S, OT, OS);
    post(
            "/api/v1/enrollments/{enrollmentId}/payments/adjustments",
            "{\"amountVnd\":-1000,\"note\":\"x\"}",
            enrollment)
        .ok(A)
        .forbidden(T, S, OT, OS);
    get("/api/v1/receivables").ok(A).forbidden(T, S, OT, OS);
    get("/api/v1/reports/revenue").ok(A).forbidden(T, S, OT, OS);

    // scheduling
    String availabilityBase = "/api/v1/teachers/{teacherId}/availability";
    get(availabilityBase, t).ok(A, T).notFound(OT).forbidden(S, OS);
    putJson(availabilityBase, "[]", t).ok(A, T).notFound(OT).forbidden(S, OS);
    get(availabilityBase + "/exceptions", t).ok(A, T).notFound(OT).forbidden(S, OS);
    post(
            availabilityBase + "/exceptions",
            "{\"date\":\"" + LocalDate.now(VN).plusDays(26) + "\"}",
            t)
        .ok(A, T)
        .notFound(OT)
        .forbidden(S, OS);
    row(HttpMethod.DELETE, availabilityBase + "/exceptions/{exceptionId}", null, t, dayOff)
        .ok(A, T)
        .notFound(OT)
        .forbidden(S, OS);
    get("/api/v1/enrollments/{enrollmentId}/slots", enrollment)
        .ok(A, S)
        .forbidden(T, OT)
        .notFound(OS);
    post(
            "/api/v1/sessions",
            "{\"enrollmentId\":\"" + enrollment + "\",\"startsAt\":\"" + at(4, 10) + "\"}")
        .ok(A, S)
        .forbidden(T, OT)
        .notFound(OS);
    get("/api/v1/sessions").ok(A, T, S, OT, OS);
    get("/api/v1/sessions/{id}", future).ok(A, T, S).notFound(OT, OS);
    get("/api/v1/sessions/{id}/cancel-preview", future).ok(A, S).forbidden(T, OT).notFound(OS);
    post("/api/v1/sessions/{id}/cancel", "{\"reason\":\"x\"}", future).ok(A, T, S).notFound(OT, OS);
    post("/api/v1/sessions/{id}/reschedule", "{\"newStartsAt\":\"" + at(5, 10) + "\"}", future)
        .ok(A, S)
        .forbidden(T, OT)
        .notFound(OS);
    post("/api/v1/sessions/{id}/outcome", "{\"outcome\":\"COMPLETED\"}", future)
        .ok(A, T)
        .notFound(OT)
        .forbidden(S, OS);
    get("/api/v1/sessions/{id}/outcome-history", done).ok(A).forbidden(T, S, OT, OS);
    post("/api/v1/sessions/{id}/interruption-decision", "{\"decision\":\"COUNT\"}", done)
        .ok(A)
        .forbidden(T, S, OT, OS);
    post("/api/v1/sessions/{id}/join", null, future).ok(T, S).forbidden(A).notFound(OT, OS);
    get("/api/v1/reports/teacher-sessions").ok(A).forbidden(T, S, OT, OS);

    // learning
    get("/api/v1/students/{studentId}/assessments", s).ok(A, T, S).notFound(OT, OS);
    post(
            "/api/v1/students/{studentId}/assessments",
            "{\"type\":\"PLACEMENT\",\"listening\":\"B1\",\"speaking\":\"A2\",\"reading\":\"B1\","
                + "\"writing\":\"A2\",\"grammarVocab\":\"B1\"}",
            s)
        .ok(A, T)
        .notFound(OT)
        .forbidden(S, OS);
    get("/api/v1/students/{studentId}/proficiency", s).ok(A, T, S).notFound(OT, OS);
    get("/api/v1/students/{studentId}/goals", s).ok(A, T, S).notFound(OT, OS);
    post("/api/v1/students/{studentId}/goals", "{\"type\":\"IELTS\",\"target\":\"7\"}", s)
        .ok(A, T)
        .notFound(OT)
        .forbidden(S, OS);
    putJson("/api/v1/students/{studentId}/goals/{goalId}", "{\"status\":\"DROPPED\"}", s, goal)
        .ok(A, T)
        .notFound(OT)
        .forbidden(S, OS);
    get("/api/v1/students/{studentId}/learning-path", s).ok(A, T, S).notFound(OT, OS);
    post("/api/v1/students/{studentId}/learning-path", path, s)
        .ok(A, T)
        .notFound(OT)
        .forbidden(S, OS);
    putJson(
            "/api/v1/learning-paths/{pathId}",
            path.replace("}]}]}", "}]}],\"reason\":\"x\",\"version\":0}"),
            pathId)
        .ok(A, T)
        .notFound(OT)
        .forbidden(S, OS);
    get("/api/v1/learning-paths/{pathId}/revisions", pathId).ok(A, T).notFound(OT).forbidden(S, OS);
    // 003 U1: bản nháp lộ trình — học viên (kể cả chính chủ) nhận 404 như người lạ (FR-P10)
    get("/api/v1/students/{studentId}/path-draft", s).ok(A, T).notFound(OT, S, OS);
    get("/api/v1/session-reports").ok(A, T, OT).forbidden(S, OS);
    get("/api/v1/sessions/{sessionId}/report", done).ok(A, T, S).notFound(OT, OS);
    putJson(
            "/api/v1/sessions/{sessionId}/report",
            "{\"scores\":{\"listening\":3},\"comment\":\"x\"}",
            done)
        .ok(T)
        .notFound(OT)
        .forbidden(A, S, OS);
    post("/api/v1/sessions/{sessionId}/report/close", "{\"reason\":\"x\"}", done)
        .ok(A)
        .forbidden(T, S, OT, OS);
    get("/api/v1/assignments").ok(A, T, S, OT, OS);
    putJson("/api/v1/assignments/{id}/submission", "{\"textAnswer\":\"x\"}", assignment)
        .ok(S)
        .notFound(OS)
        .forbidden(A, T, OT);
    post("/api/v1/assignments/{id}/grade", "{\"score\":5}", assignment)
        .ok(T)
        .notFound(OT)
        .forbidden(A, S, OS);
    get("/api/v1/students/{studentId}/progress", s).ok(A, T, S).notFound(OT, OS);
    post("/api/v1/sessions/{sessionId}/feedback", "{\"stars\":4}", done)
        .ok(S)
        .notFound(OS)
        .forbidden(A, T, OT);
    get("/api/v1/session-feedback/mine").ok(S, OS).forbidden(A, T, OT);
    get("/api/v1/sessions/{sessionId}/feedback", done).ok().notFound(A).forbidden(T, S, OT, OS);

    // notification
    get("/api/v1/notifications").ok(A, T, S, OT, OS);
    post("/api/v1/notifications/{id}/read", null, notification).ok(S).notFound(A, T, OT, OS);
    post("/api/v1/notifications/read-all", null).ok(A, T, S, OT, OS);
  }

  private static MockHttpServletRequestBuilder httpPost(String path) {
    return request(HttpMethod.POST, path);
  }

  private static MockHttpServletRequestBuilder httpPut(String path) {
    return request(HttpMethod.PUT, path);
  }

  private static UUID id(String json) {
    return UUID.fromString(JsonPath.read(json, "$.id"));
  }

  private UUID book(TestUser student, UUID enrollment, Instant startsAt) throws Exception {
    return id(
        call(
                httpPost("/api/v1/sessions"),
                student,
                "{\"enrollmentId\":\"" + enrollment + "\",\"startsAt\":\"" + startsAt + "\"}")
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString());
  }

  private void awaitReport(UUID sessionId) {
    org.awaitility.Awaitility.await()
        .atMost(Duration.ofSeconds(10))
        .until(
            () ->
                jdbc.queryForObject(
                        "select count(*) from session_report where session_id = ?",
                        Long.class,
                        sessionId)
                    == 1);
  }

  private UUID awaitNotification(TestUser student) {
    org.awaitility.Awaitility.await()
        .atMost(Duration.ofSeconds(10))
        .until(
            () ->
                jdbc.queryForObject(
                        "select count(*) from notification where user_id = ?",
                        Long.class,
                        student.id())
                    > 0);
    return jdbc.queryForList(
            "select id from notification where user_id = ?", UUID.class, student.id())
        .get(0);
  }

  private MockHttpServletRequestBuilder builder(Row row) {
    MockHttpServletRequestBuilder b = request(row.method(), row.path());
    if (row.body() != null) {
      b.contentType(MediaType.APPLICATION_JSON).content(row.body());
    }
    return b;
  }

  private Set<String> declared() throws Exception {
    buildMatrix();
    Set<String> keys = new TreeSet<>();
    rows.forEach(r -> keys.add(r.key()));
    return keys;
  }

  /** Quên khai báo endpoint mới vào ma trận thì đỏ, không âm thầm bỏ sót. */
  @Test
  void everyEndpointIsInTheMatrix() throws Exception {
    Set<String> actual = new TreeSet<>();
    mappings
        .getHandlerMethods()
        .keySet()
        .forEach(
            info ->
                info.getPatternValues().stream()
                    .filter(
                        p ->
                            p.startsWith("/api/v1/")
                                && !p.startsWith("/api/v1/auth/")
                                && !p.startsWith("/api/v1/public/"))
                    .forEach(
                        p -> {
                          assertThat(info.getMethodsCondition().getMethods())
                              .as("mapping phải khai method: " + p)
                              .isNotEmpty();
                          info.getMethodsCondition()
                              .getMethods()
                              .forEach(m -> actual.add(m.name() + " " + p));
                        }));

    assertThat(declared()).containsExactlyInAnyOrderElementsOf(actual);
  }

  @Test
  void everyRowCoversEveryActor() throws Exception {
    buildMatrix();
    List<String> incomplete = new ArrayList<>();
    for (Row row : rows) {
      Set<Actor> covered = EnumSet.noneOf(Actor.class);
      covered.addAll(row.allowed());
      covered.addAll(row.denied().keySet());
      if (covered.size() != Actor.values().length) {
        incomplete.add(row.key());
      }
    }
    assertThat(incomplete).isEmpty();
  }

  @Test
  void anonymousGets401Everywhere() throws Exception {
    buildMatrix();
    List<String> wrong = new ArrayList<>();
    for (Row row : rows) {
      int code = mvc.perform(builder(row)).andReturn().getResponse().getStatus();
      if (code != 401) {
        wrong.add(row.key() + " -> " + code);
      }
    }
    assertThat(wrong).isEmpty();
  }

  @Test
  void deniedActorsGetExpectedStatus() throws Exception {
    buildMatrix();
    List<String> wrong = new ArrayList<>();
    for (Row row : rows) {
      for (Map.Entry<Actor, Integer> e : row.denied().entrySet()) {
        int code =
            call(builder(row), people.get(e.getKey()), null).andReturn().getResponse().getStatus();
        if (code != e.getValue()) {
          wrong.add(row.key() + " as " + e.getKey() + ": mong " + e.getValue() + ", được " + code);
        }
      }
    }
    assertThat(wrong).isEmpty();
  }

  @Test
  void allowedActorsCanReadWithStatus2xx() throws Exception {
    buildMatrix();
    List<String> wrong = new ArrayList<>();
    for (Row row : rows) {
      if (row.method() != HttpMethod.GET) {
        continue;
      }
      for (Actor actor : row.allowed()) {
        int code =
            call(builder(row), people.get(actor), null).andReturn().getResponse().getStatus();
        if (code / 100 != 2) {
          wrong.add(row.key() + " as " + actor + ": được " + code);
        }
      }
    }
    assertThat(wrong).isEmpty();
  }

  /** Danh sách trả 200 cho mọi người nhưng chỉ dữ liệu của mình. */
  @Test
  void listsAreScopedToCaller() throws Exception {
    buildMatrix();
    for (String path : List.of("/api/v1/enrollments", "/api/v1/sessions", "/api/v1/assignments")) {
      for (Actor outsider : List.of(OT, OS, P, G)) {
        String body =
            call(request(HttpMethod.GET, path), people.get(outsider))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(JsonPath.<List<?>>read(body, "$")).as(path + " as " + outsider).isEmpty();
      }
    }
  }

  /** Tài liệu API không mở công khai ngoài môi trường dev. */
  @Test
  void apiDocsAreDisabledOutsideLocalProfile() throws Exception {
    mvc.perform(request(HttpMethod.GET, "/v3/api-docs")).andExpect(status().isNotFound());
    mvc.perform(request(HttpMethod.GET, "/swagger-ui/index.html")).andExpect(status().isNotFound());
  }
}
