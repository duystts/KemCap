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
import com.englishplatform.learning.internal.test.authoring.TestScope;
import com.englishplatform.learning.internal.test.authoring.TestStatus;
import com.englishplatform.learning.internal.test.placement.PlacementSettingService;
import com.englishplatform.shared.security.CurrentUser;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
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
 * thì không tạo lại (theo tên bài).
 */
@Component
@Profile("demo-seed")
@Order(50)
class TestDemoSeed implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(TestDemoSeed.class);
  private static final String AUDIO = "demo/audio/listening-1.mp3";
  static final String PLACEMENT_TITLE = "Test thử trình độ (demo)";
  static final String TEACHING_TITLE = "Ôn tập thì hiện tại (demo)";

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
    UserView adminView = userDirectory.findByEmail("admin@demo.local").orElse(null);
    if (adminView == null || adminView.role() != Role.ADMIN) {
      return;
    }
    CurrentUser admin =
        new CurrentUser(
            adminView.id(), Role.ADMIN.name(), adminView.fullName(), "Asia/Ho_Chi_Minh");

    // review U3 F6: mỗi bài seed theo tên, có rồi thì không tạo lại (không trùng bài, không trùng
    // tệp âm thanh khi khởi động lại, kể cả khi giáo vụ đã bỏ cài đặt test công khai)
    UUID placementTest =
        existing(admin, PLACEMENT_TITLE)
            .orElseGet(
                () ->
                    createPublished(
                        admin, PLACEMENT_TITLE, TestPurpose.PLACEMENT, placementDraft(admin)));
    if (placement.currentTestId().isEmpty()
        && authoring.detail(placementTest, admin).summary().status() == TestStatus.PUBLISHED) {
      placement.set(placementTest, admin.id());
    }
    if (existing(admin, TEACHING_TITLE).isEmpty()) {
      createPublished(admin, TEACHING_TITLE, TestPurpose.TEACHING, teachingDraft());
    }
    log.info("Seed bài kiểm tra demo: test đầu vào công khai + một bài Dạy học");
  }

  private Optional<UUID> existing(CurrentUser admin, String title) {
    return authoring.list(null, null, TestScope.LIBRARY, title, admin).stream()
        .filter(s -> s.title().equals(title))
        .map(TestAuthoringService.Summary::id)
        .findFirst();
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
            // bài không xáo trộn lựa chọn → đáp án đúng đặt ở các vị trí khác nhau (review U3 F6)
            single(choiceAt("He usually ___ coffee.", 1, "drink", "drinks", "drinking")),
            single(choiceAt("Look! It ___.", 2, "rains", "rain", "is raining")),
            single(
                new QuestionInput(
                    null,
                    QuestionType.MULTI_CHOICE,
                    "Chọn các câu đúng ngữ pháp.",
                    Skill.GRAMMAR_VOCAB,
                    new BigDecimal("2"),
                    "Câu 2 và câu 3 đúng.",
                    null,
                    null,
                    List.of(
                        new OptionInput(null, "They is happy.", false),
                        new OptionInput(null, "She works here.", true),
                        new OptionInput(null, "I am reading now.", true))))));
  }

  /** Câu một đáp án ngữ pháp, đáp án đúng ở vị trí {@code correctIndex}. */
  static QuestionInput choiceAt(String prompt, int correctIndex, String... options) {
    List<OptionInput> list = new ArrayList<>();
    for (int i = 0; i < options.length; i++) {
      list.add(new OptionInput(null, options[i], i == correctIndex));
    }
    return new QuestionInput(
        null,
        QuestionType.SINGLE_CHOICE,
        prompt,
        Skill.GRAMMAR_VOCAB,
        BigDecimal.ONE,
        null,
        null,
        null,
        list);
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
