package com.englishplatform.ai.internal.client;

import java.util.Optional;

/** Giao diện gọi mô hình AI local (Ollama) hoặc giả lập (fake) cho test. */
public interface AiClient {

  String providerName();

  String chatModelName();

  String embedModelName();

  boolean isAvailable();

  Optional<String> chat(String systemPrompt, String userPrompt, boolean jsonMode);

  Optional<float[]> embed(String text);
}
