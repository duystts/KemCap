package com.englishplatform.ai.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.ai")
public record AiProperties(Ollama ollama) {

  public AiProperties {
    if (ollama == null) {
      ollama = new Ollama("http://localhost:11434", "qwen2.5:3b", "granite-embedding:278m", 60);
    }
  }

  public record Ollama(String baseUrl, String chatModel, String embedModel, int timeoutSeconds) {
    public Ollama {
      if (baseUrl == null || baseUrl.isBlank()) baseUrl = "http://localhost:11434";
      if (chatModel == null || chatModel.isBlank()) chatModel = "qwen2.5:3b";
      if (embedModel == null || embedModel.isBlank()) embedModel = "granite-embedding:278m";
      if (timeoutSeconds <= 0) timeoutSeconds = 60;
    }
  }
}
