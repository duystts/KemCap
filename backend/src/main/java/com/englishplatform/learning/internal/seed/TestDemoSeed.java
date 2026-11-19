package com.englishplatform.learning.internal.seed;

import com.englishplatform.identity.Role;
import com.englishplatform.identity.UserDirectory;
import com.englishplatform.identity.UserView;
import com.englishplatform.learning.internal.test.authoring.AudioAsset;
import com.englishplatform.learning.internal.test.authoring.AudioAssetService;
import com.englishplatform.learning.internal.test.authoring.DraftInput;
import com.englishplatform.learning.internal.test.authoring.DraftInput.GroupInput;
import com.englishplatform.learning.internal.test.authoring.DraftInput.OptionInput;
import com.englishplatform.learning.internal.test.authoring.DraftInput.QuestionInput;
import com.englishplatform.learning.internal.test.authoring.GroupKind;
import com.englishplatform.learning.internal.test.authoring.QuestionType;
import com.englishplatform.learning.internal.test.authoring.Skill;
import com.englishplatform.learning.internal.test.authoring.TestAuthoringService;
import com.englishplatform.learning.internal.test.authoring.TestPurpose;
import com.englishplatform.learning.internal.test.placement.PlacementSettingService;
import com.englishplatform.shared.security.CurrentUser;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bài kiểm tra demo (002 quickstart §2): bài test đầu vào 20 câu đã xuất bản (Ngữ pháp/Từ vựng, một
 * nhóm đọc, một nhóm nghe, một câu tự luận Viết, 30 phút) đặt làm test công khai, và một bài Dạy
 * học. Âm thanh {@code demo/audio/listening-1.mp3} đi qua {@code FileStorage}. Đã có bài công khai
 * thì không seed lại.
 */
@Component
@Profile("demo-seed")
@Order(50)
class TestDemoSeed implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(TestDemoSeed.class);
  private static final String AUDIO = "demo/audio/listening-1.mp3";

  private final TestAuthoringService authoring;
  private final AudioAssetService audio;
  private final PlacementSettingService placement;
  private final UserDirectory userDirectory;

  TestDemoSeed(
      TestAuthoringService authoring,
      AudioAssetService audio,
      PlacementSettingService placement,
      UserDirectory userDirectory) {
    this.authoring = authoring;
    this.audio = audio;
    this.placement = placement;
    this.userDirectory = userDirectory;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    if (placement.currentTestId().isPresent()) {
      return;
    }
    UserView adminView = userDirectory.findByEmail("admin@demo.local").orElse(null);
    if (adminView == null || adminView.role() != Role.ADMIN) {
      return;
    }
    CurrentUser admin =
        new CurrentUser(
            adminView.id(), Role.ADMIN.name(), adminView.fullName(), "Asia/Ho_Chi_Minh");

    UUID placementTest =
        createPublished(
            admin, "Test thử trình độ (demo)", TestPurpose.PLACEMENT, placementDraft(admin));
    placement.set(placementTest, admin.id());
    createPublished(admin, "Ôn tập thì hiện tại (demo)", TestPurpose.TEACHING, teachingDraft());
    log.info("Seed bài kiểm tra demo: test đầu vào công khai + một bài Dạy học");
  }

  private UUID createPublished(
      CurrentUser admin, String title, TestPurpose purpose, DraftInput draft) {
    UUID id = authoring.create(title, purpose, admin).summary().id();
    authoring.saveDraft(id, draft, admin);
    authoring.publish(id, admin);
    return id;
  }

  private DraftInput placementDraft(CurrentUser admin) {
    List<GroupInput> groups = new ArrayList<>();
    String[][] grammar = {
      {"She ___ a student.", "is", "are", "am"},
      {"They ___ football every Sunday.", "play", "plays", "playing"},
      {"I ___ to Da Nang last summer.", "went", "go", "have gone"},
      {"There isn't ___ milk in the fridge.", "any", "some", "many"},
      {"He is ___ than his brother.", "taller", "tallest", "more tall"},
      {"We ___ dinner when the phone rang.", "were having", "had", "have"},
      {"If it rains, we ___ at home.", "will stay", "stayed", "would stay"},
      {"The book ___ by millions of people.", "has been read", "has read", "is reading"},
      {"I'm looking forward to ___ you.", "seeing", "see", "saw"},
      {"She asked me where I ___.", "lived", "live", "do live"},
      {"Choose the word closest to 'rapid'.", "fast", "slow", "heavy"},
      {"Opposite of 'generous'?", "mean", "kind", "polite"},
      {"He gave ___ smoking last year.", "up", "in", "on"},
      {"Had I known, I ___ earlier.", "would have come", "would come", "came"},
      {"Pick the correct spelling.", "accommodation", "accomodation", "acommodation"}
    };
    for (String[] g : grammar) {
      groups.add(single(choice(g[0], Skill.GRAMMAR_VOCAB, g[1], g[2], g[3])));
    }
    groups.add(
        new GroupInput(
            null,
            GroupKind.READING,
            "Lan lives in Hue with her parents. Every morning she rides her bike to school. "
                + "After school she helps her mother in their small bakery near the river.",
            null,
            null,
            List.of(
                choice("Where does Lan live?", Skill.READING, "In Hue", "In Hanoi", "In Da Nang"),
                choice("How does she go to school?", Skill.READING, "By bike", "By bus", "On foot"),
                choice(
                    "What does her family own?",
                    Skill.READING,
                    "A bakery",
                    "A bookshop",
                    "A restaurant"))));
    AudioAsset asset = loadAudio(admin);
    groups.add(
        new GroupInput(
            null,
            GroupKind.LISTENING,
            "Nghe đoạn âm thanh rồi trả lời.",
            asset.getId(),
            2,
            List.of(
                choice(
                    "Bạn nghe thấy gì?",
                    Skill.LISTENING,
                    "Khoảng lặng",
                    "Tiếng nhạc",
                    "Tiếng nói"))));
    groups.add(
        single(
            new QuestionInput(
                null,
                QuestionType.ESSAY,
                "Write 60–100 words about your favourite hobby.",
                Skill.WRITING,
                new BigDecimal("5"),
                null,
                "Đúng chủ đề, đủ độ dài, ngữ pháp và từ vựng phù hợp.",
                100,
                List.of())));
    return new DraftInput(
        "Bài test thử trình độ: 20 câu, 30 phút. Câu tự luận sẽ được giáo vụ chấm sau.",
        30,
        List.of(20, 40, 60, 75, 90),
        true,
        groups);
  }

  private DraftInput teachingDraft() {
    return new DraftInput(
        "Ôn tập nhanh thì hiện tại đơn và hiện tại tiếp diễn.",
        null,
        List.of(20, 40, 60, 75, 90),
        false,
        List.of(
            single(
                choice(
                    "He usually ___ coffee.", Skill.GRAMMAR_VOCAB, "drinks", "drink", "drinking")),
            single(choice("Look! It ___.", Skill.GRAMMAR_VOCAB, "is raining", "rains", "rain")),
            single(
                new QuestionInput(
                    null,
                    QuestionType.MULTI_CHOICE,
                    "Chọn các câu đúng ngữ pháp.",
                    Skill.GRAMMAR_VOCAB,
                    new BigDecimal("2"),
                    "Hai câu đầu đúng.",
                    null,
                    null,
                    List.of(
                        new OptionInput(null, "She works here.", true),
                        new OptionInput(null, "I am reading now.", true),
                        new OptionInput(null, "They is happy.", false))))));
  }

  private AudioAsset loadAudio(CurrentUser admin) {
    ClassPathResource resource = new ClassPathResource(AUDIO);
    try {
      return audio.store(
          resource.getInputStream(),
          resource.contentLength(),
          "audio/mpeg",
          "listening-1.mp3",
          admin.id());
    } catch (IOException e) {
      throw new UncheckedIOException("Không đọc được " + AUDIO, e);
    }
  }

  private static GroupInput single(QuestionInput q) {
    return new GroupInput(null, GroupKind.SINGLE, null, null, null, List.of(q));
  }

  /** Câu một đáp án; lựa chọn đầu là đáp án đúng (bài bật xáo trộn lựa chọn). */
  private static QuestionInput choice(String prompt, Skill skill, String correct, String... wrong) {
    List<OptionInput> options = new ArrayList<>();
    options.add(new OptionInput(null, correct, true));
    for (String w : wrong) {
      options.add(new OptionInput(null, w, false));
    }
    return new QuestionInput(
        null, QuestionType.SINGLE_CHOICE, prompt, skill, BigDecimal.ONE, null, null, null, options);
  }
}
