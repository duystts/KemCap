package com.englishplatform.ai.internal.client;

import com.englishplatform.ai.internal.AiProperties;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Kết nối trực tiếp Ollama HTTP API ({@code /api/chat}, {@code /api/embed}, {@code /api/tags}). */
@Component
@ConditionalOnProperty(name = "app.providers.ai", havingValue = "ollama")
public class OllamaAiClient implements AiClient {

  private static final Logger log = LoggerFactory.getLogger(OllamaAiClient.class);

  private final AiProperties properties;
  private final RestClient restClient;
  private final ObjectMapper objectMapper;

  public OllamaAiClient(AiProperties properties, ObjectMapper objectMapper) {
    this.properties = properties;
    this.objectMapper = objectMapper;
    Duration timeout = Duration.ofSeconds(properties.ollama().timeoutSeconds());
    HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
    requestFactory.setReadTimeout(timeout);
    this.restClient =
        RestClient.builder()
            .baseUrl(properties.ollama().baseUrl())
            .requestFactory(requestFactory)
            .build();
  }

  @Override
  public String providerName() {
    return "ollama";
  }

  @Override
  public String chatModelName() {
    return properties.ollama().chatModel();
  }

  @Override
  public String embedModelName() {
    return properties.ollama().embedModel();
  }

  @Override
  public boolean isAvailable() {
    try {
      String body = restClient.get().uri("/api/tags").retrieve().body(String.class);
      return body != null && !body.isBlank();
    } catch (RestClientException ex) {
      log.debug("Ollama chưa sẵn sàng tại {}: {}", properties.ollama().baseUrl(), ex.getMessage());
      return false;
    }
  }

  @Override
  public Optional<String> chat(String systemPrompt, String userPrompt, boolean jsonMode) {
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("model", chatModelName());
    payload.put("stream", false);
    if (jsonMode) {
      payload.put("format", "json");
    }
    payload.put("options", Map.of("temperature", jsonMode ? 0.2 : 0.3, "num_ctx", 2048));
    payload.put(
        "messages",
        List.of(
            Map.of("role", "system", "content", systemPrompt),
            Map.of("role", "user", "content", userPrompt)));

    try {
      String raw =
          restClient
              .post()
              .uri("/api/chat")
              .contentType(MediaType.APPLICATION_JSON)
              .body(payload)
              .retrieve()
              .body(String.class);
      if (raw == null || raw.isBlank()) {
        return Optional.empty();
      }
      JsonNode root = objectMapper.readTree(raw);
      String content = root.path("message").path("content").asString(null);
      return content == null || content.isBlank() ? Optional.empty() : Optional.of(content.trim());
    } catch (Exception ex) {
      log.warn("Lỗi gọi Ollama /api/chat ({}): {}", chatModelName(), ex.getMessage());
      return Optional.empty();
    }
  }

  @Override
  public Optional<float[]> embed(String text) {
    if (text == null || text.isBlank()) {
      return Optional.empty();
    }
    Map<String, Object> payload = Map.of("model", embedModelName(), "input", text);
    try {
      String raw =
          restClient
              .post()
              .uri("/api/embed")
              .contentType(MediaType.APPLICATION_JSON)
              .body(payload)
              .retrieve()
              .body(String.class);
      if (raw == null || raw.isBlank()) {
        return Optional.empty();
      }
      JsonNode embeddings = objectMapper.readTree(raw).path("embeddings");
      if (!embeddings.isArray() || embeddings.isEmpty()) {
        return Optional.empty();
      }
      JsonNode vec = embeddings.get(0);
      if (!vec.isArray() || vec.isEmpty()) {
        return Optional.empty();
      }
      float[] result = new float[vec.size()];
      for (int i = 0; i < vec.size(); i++) {
        result[i] = (float) vec.get(i).asDouble();
      }
      return Optional.of(result);
    } catch (Exception ex) {
      log.warn("Lỗi gọi Ollama /api/embed ({}): {}", embedModelName(), ex.getMessage());
      return Optional.empty();
    }
  }
}
