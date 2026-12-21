package com.englishplatform.ai.internal.client;

import com.englishplatform.ai.internal.AiProperties;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Adapter AI mặc định khi chạy test hoặc tắt AI local: luôn trả rỗng để dịch vụ dùng fallback. */
@Component
@ConditionalOnProperty(name = "app.providers.ai", havingValue = "fake", matchIfMissing = true)
public class FakeAiClient implements AiClient {

  private final AiProperties properties;

  public FakeAiClient(AiProperties properties) {
    this.properties = properties;
  }

  @Override
  public String providerName() {
    return "fake";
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
    return false;
  }

  @Override
  public Optional<String> chat(String systemPrompt, String userPrompt, boolean jsonMode) {
    return Optional.empty();
  }

  @Override
  public Optional<float[]> embed(String text) {
    return Optional.empty();
  }
}
