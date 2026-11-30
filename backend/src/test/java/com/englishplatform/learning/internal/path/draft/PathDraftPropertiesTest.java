package com.englishplatform.learning.internal.path.draft;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/** T018 (003 NFR-CFG-01): tham số bộ sinh ngoài khoảng thì ứng dụng không khởi động. */
class PathDraftPropertiesTest {

  @Configuration
  @EnableConfigurationProperties(PathDraftProperties.class)
  static class Config {}

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner().withUserConfiguration(Config.class);

  @Test
  void defaultsApplyWhenMissing() {
    runner.run(
        ctx -> {
          assertThat(ctx).hasNotFailed();
          PathDraftProperties p = ctx.getBean(PathDraftProperties.class);
          assertThat(p.maxWeakTopics()).isEqualTo(10);
          assertThat(p.maxWordsPerItem()).isEqualTo(30);
          assertThat(p.knowledgeReinforceRatio()).isEqualByComparingTo("0.50");
        });
  }

  @Test
  void boundaryValuesBind() {
    runner
        .withPropertyValues(
            "app.learning.path-draft.max-weak-topics=50",
            "app.learning.path-draft.max-words-per-item=1",
            "app.learning.path-draft.knowledge-reinforce-ratio=1")
        .run(
            ctx -> {
              assertThat(ctx).hasNotFailed();
              PathDraftProperties p = ctx.getBean(PathDraftProperties.class);
              assertThat(p.maxWeakTopics()).isEqualTo(50);
              assertThat(p.maxWordsPerItem()).isEqualTo(1);
              assertThat(p.knowledgeReinforceRatio()).isEqualByComparingTo(BigDecimal.ONE);
            });
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "app.learning.path-draft.max-weak-topics=0",
        "app.learning.path-draft.max-weak-topics=51",
        "app.learning.path-draft.max-words-per-item=0",
        "app.learning.path-draft.max-words-per-item=201",
        "app.learning.path-draft.knowledge-reinforce-ratio=0",
        "app.learning.path-draft.knowledge-reinforce-ratio=-0.1",
        "app.learning.path-draft.knowledge-reinforce-ratio=1.01"
      })
  void outOfRangeValueFailsStartup(String property) {
    runner.withPropertyValues(property).run(ctx -> assertThat(ctx).hasFailed());
  }
}
