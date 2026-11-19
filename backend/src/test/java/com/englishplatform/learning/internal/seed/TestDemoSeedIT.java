package com.englishplatform.learning.internal.seed;

import static org.assertj.core.api.Assertions.assertThat;

import com.englishplatform.identity.Role;
import com.englishplatform.identity.UserDirectory;
import com.englishplatform.identity.UserStatus;
import com.englishplatform.identity.internal.UserAccount;
import com.englishplatform.learning.internal.test.authoring.AudioAssetService;
import com.englishplatform.learning.internal.test.authoring.TestAuthoringService;
import com.englishplatform.learning.internal.test.placement.PlacementSettingService;
import com.englishplatform.support.ApiTestSupport;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** Seed bài kiểm tra demo chạy được, xuất bản đủ 20 câu, đặt làm test công khai, không lặp lại. */
class TestDemoSeedIT extends ApiTestSupport {

  @Autowired TestAuthoringService authoring;
  @Autowired AudioAssetService audio;
  @Autowired PlacementSettingService placement;
  @Autowired UserDirectory userDirectory;
  @Autowired JdbcTemplate jdbc;

  @AfterEach
  void clearPlacement() {
    placement.set(null, UUID.randomUUID());
  }

  @Test
  void seedsPublishedPlacementTestOnce() throws Exception {
    if (userDirectory.findByEmail("admin@demo.local").isEmpty()) {
      UserAccount admin =
          new UserAccount("admin@demo.local", "Giáo vụ Demo", Role.ADMIN, null, UserStatus.INVITED);
      admin.activate(passwordEncoder.encode(PASSWORD));
      users.save(admin);
    }
    placement.set(null, UUID.randomUUID());
    TestDemoSeed seed = new TestDemoSeed(authoring, audio, placement, userDirectory);

    seed.run(null);

    UUID testId = placement.currentTestId().orElseThrow();
    assertThat(
            jdbc.queryForObject(
                """
                select count(*) from test_question q
                join test_group g on g.id = q.group_id
                join test t on t.current_version_id = g.version_id
                where t.id = ?
                """,
                Integer.class,
                testId))
        .isEqualTo(20);
    assertThat(
            jdbc.queryForObject(
                "select duration_minutes from test_version v join test t"
                    + " on t.current_version_id = v.id where t.id = ?",
                Integer.class,
                testId))
        .isEqualTo(30);
    long tests = jdbc.queryForObject("select count(*) from test", Long.class);

    seed.run(null);

    assertThat(jdbc.queryForObject("select count(*) from test", Long.class)).isEqualTo(tests);
  }
}
