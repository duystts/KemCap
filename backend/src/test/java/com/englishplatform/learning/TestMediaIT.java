package com.englishplatform.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.identity.Role;
import com.englishplatform.shared.storage.InMemoryFileStorage;
import com.jayway.jsonpath.JsonPath;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;

/**
 * Tải lên và phát âm thanh (FR-S13, NFR-SEC-08, NFR-SEC-09, NFR-PERF-03, R-19, review U1 F7). Chạy
 * với Tomcat thật để kiểm 413 cho tệp 21 MB đi qua giới hạn multipart của servlet.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TestMediaIT extends TestAuthoringSupport {

  @Autowired JdbcTemplate jdbc;
  @Autowired InMemoryFileStorage storage;

  @LocalServerPort int port;

  TestUser admin;
  TestUser teacher;
  TestUser otherTeacher;
  TestUser student;

  @BeforeEach
  void setUp() throws Exception {
    admin = user(Role.ADMIN);
    teacher = user(Role.TEACHER);
    otherTeacher = user(Role.TEACHER);
    student = user(Role.STUDENT);
  }

  @Test
  void uploadValidMp3StoresUnderServerGeneratedKey() throws Exception {
    MockMultipartFile file =
        new MockMultipartFile("file", "../../etc/bai nghe.mp3", "text/plain", mp3Bytes(5000));
    String body =
        upload(multipart("/api/v1/test-media").file(file), teacher)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.contentType").value("audio/mpeg"))
            .andExpect(jsonPath("$.sizeBytes").value(5000))
            .andReturn()
            .getResponse()
            .getContentAsString();
    UUID assetId = UUID.fromString(JsonPath.read(body, "$.assetId"));
    String key =
        jdbc.queryForObject(
            "select storage_key from test_audio_asset where id = ?", String.class, assetId);
    assertThat(key).matches("audio/[0-9a-f\\-]{36}");
    assertThat(
            jdbc.queryForObject(
                "select original_name from test_audio_asset where id = ?", String.class, assetId))
        .isEqualTo("bai nghe.mp3");
    try (var in = storage.open(key).getInputStream()) {
      assertThat(in.readAllBytes()).isEqualTo(mp3Bytes(5000));
    }
  }

  @Test
  void exeRenamedToMp3IsRejected() throws Exception {
    byte[] exe = Arrays.copyOf("MZ\u0090\u0000".getBytes(StandardCharsets.ISO_8859_1), 2048);
    upload(
            multipart("/api/v1/test-media")
                .file(new MockMultipartFile("file", "bai.mp3", "audio/mpeg", exe)),
            teacher)
        .andExpect(status().is(422))
        .andExpect(jsonPath("$.code").value("FILE_TYPE_NOT_ALLOWED"));
    upload(
            multipart("/api/v1/test-media")
                .file(new MockMultipartFile("file", "bai.ogg", "audio/ogg", mp3Bytes(100))),
            teacher)
        .andExpect(status().is(422));
  }

  @Test
  void missingFileIs400() throws Exception {
    upload(multipart("/api/v1/test-media"), teacher)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  @Test
  void studentCannotUpload() throws Exception {
    upload(
            multipart("/api/v1/test-media")
                .file(new MockMultipartFile("file", "a.mp3", "audio/mpeg", mp3Bytes(100))),
            student)
        .andExpect(status().isForbidden());
  }

  /** Review U1 F7: qua Tomcat thật, tệp 21 MB → 413 FILE_TOO_LARGE (không cắt kết nối). */
  @Test
  void twentyOneMegabytesIs413OverRealHttp() throws Exception {
    byte[] big = mp3Bytes(21 * 1024 * 1024);
    String boundary = "----u3boundary" + UUID.randomUUID();
    ByteArrayOutputStream body = new ByteArrayOutputStream();
    body.write(
        ("--"
                + boundary
                + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"lon.mp3\"\r\n"
                + "Content-Type: audio/mpeg\r\n\r\n")
            .getBytes(StandardCharsets.US_ASCII));
    body.write(big);
    body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.US_ASCII));

    HttpRequest request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/test-media"))
            .timeout(Duration.ofSeconds(60))
            .header("Authorization", teacher.bearer())
            .header("Content-Type", "multipart/form-data; boundary=" + boundary)
            .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
            .build();
    HttpResponse<String> response;
    try (HttpClient client = HttpClient.newHttpClient()) {
      response = client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    assertThat(response.statusCode()).isEqualTo(413);
    assertThat(JsonPath.<String>read(response.body(), "$.code")).isEqualTo("FILE_TOO_LARGE");
    assertThat(
            jdbc.queryForObject(
                "select count(*) from test_audio_asset where owner_id = ?",
                Integer.class,
                teacher.id()))
        .isZero();
  }

  @Test
  void playReturnsHeadersAndSupportsRange() throws Exception {
    UUID assetId = uploadAudio(teacher);

    call(get("/api/v1/test-media/" + assetId), teacher)
        .andExpect(status().isOk())
        .andExpect(content().contentType("audio/mpeg"))
        .andExpect(header().string("X-Content-Type-Options", "nosniff"))
        .andExpect(header().string("Content-Disposition", "inline"))
        .andExpect(header().string("Cache-Control", "private, no-store"))
        .andExpect(content().bytes(mp3Bytes(4096)));

    byte[] part =
        call(get("/api/v1/test-media/" + assetId).header("Range", "bytes=0-1023"), teacher)
            .andExpect(status().isPartialContent())
            .andExpect(header().string("Content-Range", "bytes 0-1023/4096"))
            .andExpect(header().string("X-Content-Type-Options", "nosniff"))
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(part).isEqualTo(Arrays.copyOf(mp3Bytes(4096), 1024));
  }

  @Test
  void onlyUploaderAuthorOrAdminCanPlay() throws Exception {
    UUID assetId = uploadAudio(teacher);
    call(get("/api/v1/test-media/" + assetId), admin).andExpect(status().isOk());
    call(get("/api/v1/test-media/" + assetId), otherTeacher)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    call(get("/api/v1/test-media/" + assetId), student).andExpect(status().isNotFound());
    call(get("/api/v1/test-media/" + UUID.randomUUID()), admin).andExpect(status().isNotFound());
    mvc.perform(get("/api/v1/test-media/" + assetId)).andExpect(status().isUnauthorized());

    // giáo viên nhân bản bài thư viện dùng âm thanh của giáo vụ → nghe được qua bài của mình
    UUID adminAudio = uploadAudio(admin);
    UUID library = createTest(admin, "TEACHING");
    saveDraft(admin, library, validDraft(adminAudio));
    publish(admin, library);
    call(get("/api/v1/test-media/" + adminAudio), otherTeacher).andExpect(status().isNotFound());
    call(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                "/api/v1/tests/" + library + "/duplicate"),
            otherTeacher)
        .andExpect(status().isCreated());
    call(get("/api/v1/test-media/" + adminAudio), otherTeacher).andExpect(status().isOk());
  }
}
