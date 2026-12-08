package com.englishplatform.learning;

import static org.assertj.core.api.Assertions.assertThat;

import com.englishplatform.learning.internal.test.vocab.VocabLevel;
import com.englishplatform.learning.internal.test.vocab.VocabService;
import com.englishplatform.support.ApiTestSupport;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Migration nạp đủ danh sách CEFR-J từ {@code db/data/cefrj-vocab.csv} (R-21) và {@link
 * VocabService} tra trên dữ liệu thật trong PostgreSQL.
 */
class VocabWordIT extends ApiTestSupport {

  @Autowired JdbcTemplate jdbc;
  @Autowired VocabService vocab;

  @Test
  void migrationLoadsEveryCsvRow() throws Exception {
    List<String> lines;
    try (BufferedReader reader =
        new BufferedReader(
            new InputStreamReader(
                new ClassPathResource("db/data/cefrj-vocab.csv").getInputStream(),
                StandardCharsets.UTF_8))) {
      lines = reader.lines().skip(1).filter(l -> !l.isBlank()).toList();
    }
    assertThat(lines).hasSizeGreaterThan(5000);
    assertThat(jdbc.queryForObject("select count(*) from vocab_word", Integer.class))
        .isEqualTo(lines.size());
    assertThat(
            jdbc.queryForObject(
                "select count(*) from vocab_word where source <> 'CEFR-J'", Integer.class))
        .isZero();
    assertThat(vocab.size()).isEqualTo(lines.size());
  }

  @Test
  void looksUpRealWords() {
    assertThat(vocab.levelOf("Book")).isEqualTo(VocabLevel.A1);
    assertThat(vocab.levelOf("travelling")).isNotNull();
    assertThat(vocab.levelOf("watches")).isEqualTo(VocabLevel.A1);
    assertThat(vocab.levelOf("abandoned")).isEqualTo(VocabLevel.B2);
    assertThat(vocab.levelOf("abandon")).isEqualTo(VocabLevel.B1);
    assertThat(vocab.levelOf("photosynthesis")).isEqualTo(VocabLevel.ABOVE_B2);
    assertThat(vocab.levelsOf(List.of("Book", " book ", "zzzz")))
        .containsEntry("book", VocabLevel.A1)
        .containsEntry("zzzz", VocabLevel.ABOVE_B2)
        .hasSize(2);
  }
}
