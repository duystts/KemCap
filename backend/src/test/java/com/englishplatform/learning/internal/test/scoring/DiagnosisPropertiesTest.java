package com.englishplatform.learning.internal.test.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/** Review B3b F8: ngưỡng chẩn đoán sai khoảng thì ứng dụng không khởi động (NFR-REL-11). */
class DiagnosisPropertiesTest {

  @Configuration
  @EnableConfigurationProperties(DiagnosisProperties.class)
  static class Config {}

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner().withUserConfiguration(Config.class);

  @Test
  void defaultsAndValidValuesBind() {
    runner
        .withPropertyValues(
            "app.placement.diagnosis.level-pass-ratio=1", "app.placement.diagnosis.min-questions=1")
        .run(
            ctx -> {
              assertThat(ctx).hasNotFailed();
              DiagnosisProperties p = ctx.getBean(DiagnosisProperties.class);
              assertThat(p.levelPassRatio()).isEqualByComparingTo(BigDecimal.ONE);
              assertThat(p.weakTopicRatio()).isEqualByComparingTo("0.50");
              assertThat(p.minQuestions()).isEqualTo(1);
              assertThat(p.vocabKnownRatio()).isEqualByComparingTo("0.90");
            });
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "app.placement.diagnosis.level-pass-ratio=0",
        "app.placement.diagnosis.level-pass-ratio=1.01",
        "app.placement.diagnosis.weak-topic-ratio=-0.5",
        "app.placement.diagnosis.weak-topic-ratio=2",
        "app.placement.diagnosis.vocab-known-ratio=0",
        "app.placement.diagnosis.min-questions=0"
      })
  void outOfRangeValueFailsStartup(String property) {
    runner.withPropertyValues(property).run(ctx -> assertThat(ctx).hasFailed());
  }
}
