package com.englishplatform.learning.internal.seed;

import static org.assertj.core.api.Assertions.assertThat;

import com.englishplatform.identity.Role;
import com.englishplatform.identity.UserDirectory;
import com.englishplatform.identity.UserStatus;
import com.englishplatform.identity.internal.UserAccount;
import com.englishplatform.learning.internal.test.authoring.AudioAssetService;
import com.englishplatform.learning.internal.test.authoring.TestAuthoringService;
import com.englishplatform.learning.internal.test.placement.PlacementSettingService;
import com.englishplatform.learning.internal.test.topic.TopicService;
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
  @Autowired TopicService topics;

  /** Số câu của phiên bản hiện hành thiếu mức, loại kiến thức hoặc chủ đề. */
  private int unlabelled(UUID testId) {
    return jdbc.queryForObject(
        """
        select count(*) from test_question q
        join test_group g on g.id = q.group_id
        join test t on t.current_version_id = g.version_id
        where t.id = ?
          and (q.level is null or q.knowledge is null
               or not exists (select 1 from test_question_topic qt where qt.question_id = q.id))
        """,
        Integer.class,
        testId);
  }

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
    TestDemoSeed seed = new TestDemoSeed(authoring, audio, placement, userDirectory, topics, jdbc);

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
    // U9: đủ nhãn chẩn đoán cho cả 20 câu, danh mục chủ đề demo đã có
    assertThat(unlabelled(testId)).isZero();
    assertThat(topics.list(true))
        .extracting(TopicService.TopicView::name)
        .containsAll(TestDemoSeed.TOPICS);
    long tests = jdbc.queryForObject("select count(*) from test", Long.class);
    long topicCount = jdbc.queryForObject("select count(*) from test_topic", Long.class);

    seed.run(null);

    assertThat(jdbc.queryForObject("select count(*) from test", Long.class)).isEqualTo(tests);
    assertThat(jdbc.queryForObject("select count(*) from test_topic", Long.class))
        .isEqualTo(topicCount);
    Integer versionNumber =
        jdbc.queryForObject(
            "select v.number from test_version v join test t on t.current_version_id = v.id"
                + " where t.id = ?",
            Integer.class,
            testId);

    // DB đã seed trước U9: bản hiện hành chưa có nhãn → seed gắn nhãn bằng một phiên bản mới
    jdbc.update(
        """
        update test_question set level = null, knowledge = null
        where group_id in (select g.id from test_group g
                           join test t on t.current_version_id = g.version_id where t.id = ?)
        """,
        testId);
    jdbc.update(
        """
        delete from test_question_topic where question_id in (
          select q.id from test_question q join test_group g on g.id = q.group_id
          join test t on t.current_version_id = g.version_id where t.id = ?)
        """,
        testId);
    assertThat(unlabelled(testId)).isEqualTo(20);
    seed.run(null);
    assertThat(unlabelled(testId)).isZero();
    assertThat(
            jdbc.queryForObject(
                "select v.number from test_version v join test t on t.current_version_id = v.id"
                    + " where t.id = ?",
                Integer.class,
                testId))
        .isEqualTo(versionNumber + 1);
    assertThat(jdbc.queryForObject("select count(*) from test", Long.class)).isEqualTo(tests);

    // review U3 F6: giáo vụ bỏ cài đặt rồi khởi động lại → không tạo trùng bài hay tệp âm thanh,
    // bài cũ được đặt lại làm test công khai
    long audioAssets = jdbc.queryForObject("select count(*) from test_audio_asset", Long.class);
    placement.set(null, UUID.randomUUID());
    seed.run(null);
    assertThat(jdbc.queryForObject("select count(*) from test", Long.class)).isEqualTo(tests);
    assertThat(jdbc.queryForObject("select count(*) from test_audio_asset", Long.class))
        .isEqualTo(audioAssets);
    assertThat(placement.currentTestId()).contains(testId);

    // bài Dạy học không xáo trộn: đáp án đúng không luôn ở vị trí đầu
    assertThat(
            jdbc.queryForList(
                """
                select distinct o.position from test_option o
                join test_question q on q.id = o.question_id
                join test_group g on g.id = q.group_id
                join test t on t.current_version_id = g.version_id
                where t.title = ? and o.correct
                """,
                Integer.class,
                TestDemoSeed.TEACHING_TITLE))
        .hasSizeGreaterThan(1);
  }
}
