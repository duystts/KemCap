package com.englishplatform.learning.internal.test.authoring;

import com.englishplatform.identity.Role;
import com.englishplatform.identity.UserDirectory;
import com.englishplatform.identity.UserView;
import com.englishplatform.learning.internal.test.delivery.PaperView;
import com.englishplatform.learning.internal.test.placement.PlacementSettingService;
import com.englishplatform.learning.internal.test.scoring.CefrBands;
import com.englishplatform.learning.internal.test.scoring.ScoringResult;
import com.englishplatform.learning.internal.test.scoring.TestScoring;
import com.englishplatform.learning.internal.test.topic.TopicService;
import com.englishplatform.shared.security.CurrentUser;
import com.englishplatform.shared.web.BusinessException;
import com.englishplatform.shared.web.ErrorCode;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Soạn bài (FR-S07..S14, M-8, M-15, R-13). Quyền: giáo vụ quản lý mọi bài; giáo viên quản lý bài
 * riêng của mình, chỉ xem/nhân bản bài thư viện đã xuất bản. Không thấy bài → 404 (không 403).
 */
@Service
public class TestAuthoringService {

  static final int MAX_QUESTIONS = 300;
  static final int MAX_TOPICS_PER_QUESTION = 10;
  private static final BigDecimal MAX_POINTS = new BigDecimal("9999.99");

  private final TestRepository tests;
  private final TestVersionRepository versions;
  private final MediaAccessPolicy mediaAccess;
  private final PlacementSettingService placement;
  private final UserDirectory userDirectory;
  private final TopicService topics;
  private final Clock clock;

  TestAuthoringService(
      TestRepository tests,
      TestVersionRepository versions,
      MediaAccessPolicy mediaAccess,
      PlacementSettingService placement,
      UserDirectory userDirectory,
      TopicService topics,
      Clock clock) {
    this.tests = tests;
    this.versions = versions;
    this.mediaAccess = mediaAccess;
    this.placement = placement;
    this.userDirectory = userDirectory;
    this.topics = topics;
    this.clock = clock;
  }

  public record Summary(
      UUID id,
      String title,
      TestPurpose purpose,
      TestScope scope,
      TestStatus status,
      UUID ownerId,
      String ownerName,
      Integer currentVersionNumber,
      boolean hasDraft,
      Instant updatedAt) {}

  public record VersionSummary(UUID id, int number, Instant publishedAt) {}

  public record Detail(Summary summary, List<VersionSummary> versions) {}

  public record SaveResult(Instant savedAt, List<ValidationIssue> issues) {}

  public record AnswerInput(UUID questionId, List<UUID> selectedOptionIds, String textAnswer) {}

  // ---------------------------------------------------------------- đọc

  @Transactional(readOnly = true)
  public List<Summary> list(
      TestPurpose purpose, TestStatus status, TestScope scope, String q, CurrentUser caller) {
    String pattern =
        q == null || q.isBlank() ? "%" : "%" + escapeLike(q.strip().toLowerCase(Locale.ROOT)) + "%";
    List<Test> found = tests.search(isAdmin(caller), caller.id(), purpose, status, scope, pattern);
    return summaries(found);
  }

  @Transactional(readOnly = true)
  public Detail detail(UUID id, CurrentUser caller) {
    return detailOf(requireVisible(id, caller));
  }

  @Transactional(readOnly = true)
  public PaperView preview(UUID id, CurrentUser caller) {
    Test test = requireManageable(id, caller);
    return PaperView.of(
        test.getTitle(), previewVersion(test), ThreadLocalRandom.current().nextLong());
  }

  /** Chấm thử trắc nghiệm, không ghi gì (FR-S11, nfr P-5). Tự luận để chờ chấm (null). */
  @Transactional(readOnly = true)
  public ScoringResult previewScore(UUID id, List<AnswerInput> answers, CurrentUser caller) {
    Test test = requireManageable(id, caller);
    TestVersion version = previewVersion(test);
    List<TestScoring.Question> questions =
        version.allQuestions().stream()
            .filter(
                q -> q.getSkill() != null && q.getPoints() != null && q.getPoints().signum() > 0)
            .map(
                q ->
                    new TestScoring.Question(
                        q.getId(), q.getType(), q.getSkill(), q.getPoints(), q.correctOptionIds()))
            .toList();
    Map<UUID, Set<UUID>> selections = new HashMap<>();
    if (answers != null) {
      for (AnswerInput a : answers) {
        if (a != null && a.questionId() != null && a.selectedOptionIds() != null) {
          selections.put(a.questionId(), new HashSet<>(a.selectedOptionIds()));
        }
      }
    }
    int[] bands = version.getCefrBands();
    CefrBands cefr = CefrBands.isValid(bands) ? CefrBands.of(bands) : CefrBands.DEFAULT;
    return TestScoring.score(questions, selections, Map.of(), cefr);
  }

  // ---------------------------------------------------------------- ghi

  @Transactional
  public Detail create(String title, TestPurpose purpose, CurrentUser caller) {
    String cleanTitle = requireTitle(title);
    if (purpose == null) {
      throw BusinessException.validation("purpose", "Chưa chọn mục đích");
    }
    boolean admin = isAdmin(caller);
    if (!admin && purpose == TestPurpose.PLACEMENT) {
      throw BusinessException.validation(
          "purpose", "Giáo viên không tạo được bài mục đích Test đầu vào");
    }
    Test test =
        new Test(cleanTitle, purpose, admin ? TestScope.LIBRARY : TestScope.PRIVATE, caller.id());
    TestVersion draft = new TestVersion(test.getId(), 1);
    test.attachDraft(draft);
    tests.save(test);
    versions.save(draft);
    return detailOf(test);
  }

  /** Nội dung nháp cho trình soạn; chưa có nháp thì sao chép sâu từ bản hiện hành (R-13). */
  @Transactional
  public AuthoringView getDraft(UUID id, CurrentUser caller) {
    Test test = lockManageable(id, caller);
    return AuthoringView.of(ensureDraft(test));
  }

  /** Thay toàn bộ cây của bản nháp; kiểm tối thiểu, trả {@code issues} của FR-S12. */
  @Transactional
  public SaveResult saveDraft(UUID id, DraftInput input, CurrentUser caller) {
    Test test = lockManageable(id, caller);
    TestVersion draft = ensureDraft(test);
    checkInput(input, draft, caller);
    draft.setContent(
        blankToNull(input.description()),
        input.durationMinutes(),
        input.cefrBands() == null
            ? TestVersion.DEFAULT_CEFR_BANDS
            : input.cefrBands().stream().mapToInt(Integer::intValue).toArray(),
        Boolean.TRUE.equals(input.shuffleOptions()));
    draft.clearGroups();
    versions.flush();
    for (DraftInput.GroupInput g : nullSafe(input.groups())) {
      TestGroup group =
          draft.addGroup(
              g.kind(),
              blankToNull(g.passage()),
              g.kind() == GroupKind.LISTENING ? g.audioAssetId() : null,
              g.kind() == GroupKind.LISTENING ? g.maxPlays() : null);
      for (DraftInput.QuestionInput q : nullSafe(g.questions())) {
        TestQuestion question =
            group.addQuestion(
                q.type(),
                q.prompt(),
                q.skill(),
                q.points(),
                blankToNull(q.explanation()),
                q.type() == QuestionType.ESSAY ? blankToNull(q.rubric()) : null,
                q.type() == QuestionType.ESSAY ? q.wordLimit() : null);
        question.setLabels(q.level(), q.knowledge(), q.topicIds());
        if (q.type().isChoice()) {
          for (DraftInput.OptionInput o : nullSafe(q.options())) {
            question.addOption(o.text(), Boolean.TRUE.equals(o.correct()));
          }
        }
      }
    }
    return new SaveResult(clock.instant(), validate(draft, test.getPurpose()));
  }

  /** FR-S12 kèm chủ đề ngừng dùng (FR-S29). */
  private List<ValidationIssue> validate(TestVersion version, TestPurpose purpose) {
    Set<UUID> used =
        version.allQuestions().stream()
            .flatMap(q -> q.getTopicIds().stream())
            .collect(Collectors.toSet());
    return TestValidator.validate(version, purpose, topics.inactiveAmong(used));
  }

  @Transactional
  public Detail publish(UUID id, CurrentUser caller) {
    Test test = lockManageable(id, caller);
    if (test.getDraftVersionId() == null && test.getStatus() == TestStatus.PUBLISHED) {
      throw new BusinessException(
          ErrorCode.INVALID_STATE_TRANSITION, "Bài không có thay đổi nào để xuất bản");
    }
    TestVersion draft = ensureDraft(test);
    List<ValidationIssue> issues = validate(draft, test.getPurpose());
    if (!issues.isEmpty()) {
      throw new BusinessException(ErrorCode.TEST_INVALID).withDetail("issues", issues);
    }
    TestVersion current =
        test.getCurrentVersionId() == null
            ? null
            : versions.findById(test.getCurrentVersionId()).orElseThrow();
    test.publish(draft, current, clock.instant());
    return detailOf(test);
  }

  /** Bài đang là test đầu vào công khai thì không gỡ được (M-8). */
  @Transactional
  public Detail unpublish(UUID id, CurrentUser caller) {
    Test test = lockManageable(id, caller);
    if (placement.isPublicPlacement(test.getId())) {
      throw new BusinessException(
          ErrorCode.INVALID_STATE_TRANSITION,
          "Bài đang là test đầu vào công khai; hãy đổi hoặc bỏ cài đặt trước");
    }
    test.unpublish();
    return detailOf(test);
  }

  /**
   * Nhân bản thành bài nháp mới của người gọi (M-15): giáo viên → bài riêng, giáo vụ → thư viện.
   * Người quản lý bài lấy bản nháp nếu có; người khác lấy bản đã xuất bản. Dùng chung âm thanh.
   */
  @Transactional
  public Detail duplicate(UUID id, CurrentUser caller) {
    Test source = requireVisible(id, caller);
    UUID sourceVersionId =
        canManage(source, caller) && source.getDraftVersionId() != null
            ? source.getDraftVersionId()
            : source.getCurrentVersionId();
    if (sourceVersionId == null) {
      sourceVersionId = source.getDraftVersionId();
    }
    TestVersion from = versions.findWithContent(sourceVersionId).orElseThrow();
    boolean admin = isAdmin(caller);
    Test copy =
        new Test(
            truncate(source.getTitle() + " (bản sao)", 200),
            source.getPurpose(),
            admin ? TestScope.LIBRARY : TestScope.PRIVATE,
            caller.id());
    TestVersion draft = from.copyTo(copy.getId(), 1);
    copy.attachDraft(draft);
    tests.save(copy);
    versions.save(draft);
    return detailOf(copy);
  }

  /** Chỉ xóa được bài chưa từng xuất bản (NFR-PRIV-06). */
  @Transactional
  public void delete(UUID id, CurrentUser caller) {
    Test test = lockManageable(id, caller);
    if (test.wasEverPublished()) {
      throw new BusinessException(
          ErrorCode.INVALID_STATE_TRANSITION, "Bài đã xuất bản thì không xóa được");
    }
    for (TestVersion v : versions.findByTestIdOrderByNumber(test.getId())) {
      versions.delete(versions.findWithContent(v.getId()).orElseThrow());
    }
    versions.flush();
    tests.delete(test);
  }

  // ---------------------------------------------------------------- quyền

  private static boolean isAdmin(CurrentUser caller) {
    return caller.hasRole(Role.ADMIN.name());
  }

  private static boolean canManage(Test test, CurrentUser caller) {
    return isAdmin(caller) || test.getOwnerId().equals(caller.id());
  }

  private static boolean canSee(Test test, CurrentUser caller) {
    return canManage(test, caller)
        || (test.getScope() == TestScope.LIBRARY && test.getStatus() == TestStatus.PUBLISHED);
  }

  private Test requireVisible(UUID id, CurrentUser caller) {
    return tests
        .findById(id)
        .filter(t -> canSee(t, caller))
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
  }

  private Test requireManageable(UUID id, CurrentUser caller) {
    return tests
        .findById(id)
        .filter(t -> canManage(t, caller))
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
  }

  private Test lockManageable(UUID id, CurrentUser caller) {
    requireManageable(id, caller);
    return tests.findForUpdate(id).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
  }

  // ---------------------------------------------------------------- nội bộ

  private TestVersion ensureDraft(Test test) {
    if (test.getDraftVersionId() != null) {
      return versions.findWithContent(test.getDraftVersionId()).orElseThrow();
    }
    TestVersion current = versions.findWithContent(test.getCurrentVersionId()).orElseThrow();
    TestVersion draft = current.deepCopyAsDraft();
    versions.save(draft);
    test.attachDraft(draft);
    return draft;
  }

  private TestVersion previewVersion(Test test) {
    UUID versionId =
        test.getDraftVersionId() != null ? test.getDraftVersionId() : test.getCurrentVersionId();
    return versions.findWithContent(versionId).orElseThrow();
  }

  /** Kiểm tối thiểu khi lưu nháp: kiểu dữ liệu, giới hạn số lựa chọn, quyền dùng âm thanh. */
  private void checkInput(DraftInput input, TestVersion draft, CurrentUser caller) {
    if (input == null) {
      throw BusinessException.validation("draft", "Thiếu nội dung bản nháp");
    }
    if (input.durationMinutes() != null
        && (input.durationMinutes() <= 0 || input.durationMinutes() > 600)) {
      throw BusinessException.validation("durationMinutes", "Thời gian làm bài từ 1 đến 600 phút");
    }
    if (input.cefrBands() != null
        && (input.cefrBands().size() != 5
            || input.cefrBands().stream().anyMatch(java.util.Objects::isNull))) {
      throw BusinessException.validation("cefrBands", "Bảng ngưỡng CEFR cần đúng 5 giá trị");
    }
    Set<UUID> allowedAudio =
        draft.getGroups().stream()
            .map(TestGroup::getAudioAssetId)
            .filter(java.util.Objects::nonNull)
            .collect(Collectors.toSet());
    int questionCount = 0;
    Map<String, List<UUID>> topicPaths = new java.util.LinkedHashMap<>();
    List<DraftInput.GroupInput> groups = nullSafe(input.groups());
    for (int i = 0; i < groups.size(); i++) {
      DraftInput.GroupInput g = groups.get(i);
      String gp = "groups[" + i + "]";
      if (g == null || g.kind() == null) {
        throw BusinessException.validation(gp + ".kind", "Thiếu loại nhóm");
      }
      if (g.maxPlays() != null && g.maxPlays() <= 0) {
        throw BusinessException.validation(gp + ".maxPlays", "Số lần nghe phải là số dương");
      }
      if (g.kind() == GroupKind.LISTENING
          && g.audioAssetId() != null
          && !allowedAudio.contains(g.audioAssetId())
          && !mediaAccess.canRead(g.audioAssetId(), caller)) {
        throw BusinessException.validation(gp + ".audioAssetId", "Không tìm thấy tệp âm thanh");
      }
      List<DraftInput.QuestionInput> questions = nullSafe(g.questions());
      if (g.kind() == GroupKind.SINGLE && questions.size() > 1) {
        throw BusinessException.validation(gp + ".questions", "Nhóm một câu chỉ chứa một câu");
      }
      questionCount += questions.size();
      for (int j = 0; j < questions.size(); j++) {
        DraftInput.QuestionInput q = questions.get(j);
        String qp = gp + ".questions[" + j + "]";
        if (q == null || q.type() == null) {
          throw BusinessException.validation(qp + ".type", "Thiếu loại câu");
        }
        if (q.points() != null
            && (q.points().signum() <= 0
                || q.points().compareTo(MAX_POINTS) > 0
                || q.points().scale() > 2)) {
          throw BusinessException.validation(
              qp + ".points", "Điểm là số dương, tối đa 2 chữ số thập phân");
        }
        if (q.wordLimit() != null && q.wordLimit() <= 0) {
          throw BusinessException.validation(qp + ".wordLimit", "Giới hạn số từ phải là số dương");
        }
        if (q.type().isChoice() && nullSafe(q.options()).size() > q.type().maxOptions()) {
          throw BusinessException.validation(
              qp + ".options", "Tối đa " + q.type().maxOptions() + " lựa chọn");
        }
        for (DraftInput.OptionInput o : nullSafe(q.options())) {
          if (o == null) {
            throw BusinessException.validation(qp + ".options", "Lựa chọn không hợp lệ");
          }
        }
        List<UUID> topicIds = nullSafe(q.topicIds());
        if (topicIds.size() > MAX_TOPICS_PER_QUESTION
            || topicIds.stream().anyMatch(java.util.Objects::isNull)) {
          throw BusinessException.validation(
              qp + ".topicIds", "Mỗi câu gắn tối đa " + MAX_TOPICS_PER_QUESTION + " chủ đề");
        }
        if (!topicIds.isEmpty()) {
          topicPaths.putIfAbsent(qp + ".topicIds", topicIds);
        }
      }
    }
    if (questionCount > MAX_QUESTIONS) {
      throw BusinessException.validation("groups", "Tối đa " + MAX_QUESTIONS + " câu mỗi bài");
    }
    Set<UUID> unknown =
        topics.unknownAmong(
            topicPaths.values().stream().flatMap(List::stream).collect(Collectors.toSet()));
    topicPaths.entrySet().stream()
        .filter(e -> e.getValue().stream().anyMatch(unknown::contains))
        .findFirst()
        .ifPresent(
            e -> {
              throw BusinessException.validation(e.getKey(), "Không tìm thấy chủ đề");
            });
  }

  private List<Summary> summaries(List<Test> found) {
    Set<UUID> ownerIds = found.stream().map(Test::getOwnerId).collect(Collectors.toSet());
    Map<UUID, String> names =
        userDirectory.findAll(ownerIds).stream()
            .collect(Collectors.toMap(UserView::id, UserView::fullName, (a, b) -> a));
    Set<UUID> currentIds =
        found.stream()
            .map(Test::getCurrentVersionId)
            .filter(java.util.Objects::nonNull)
            .collect(Collectors.toSet());
    Map<UUID, TestVersion> current =
        versions.findAllById(currentIds).stream()
            .collect(Collectors.toMap(TestVersion::getId, Function.identity()));
    List<Summary> result = new ArrayList<>();
    for (Test t : found) {
      TestVersion cv =
          t.getCurrentVersionId() == null ? null : current.get(t.getCurrentVersionId());
      result.add(
          new Summary(
              t.getId(),
              t.getTitle(),
              t.getPurpose(),
              t.getScope(),
              t.getStatus(),
              t.getOwnerId(),
              names.get(t.getOwnerId()),
              cv == null ? null : cv.getNumber(),
              t.getDraftVersionId() != null,
              t.getUpdatedAt()));
    }
    return result;
  }

  private Detail detailOf(Test test) {
    tests.flush();
    Summary summary = summaries(List.of(test)).get(0);
    List<VersionSummary> list =
        versions.findByTestIdOrderByNumber(test.getId()).stream()
            .map(v -> new VersionSummary(v.getId(), v.getNumber(), v.getPublishedAt()))
            .toList();
    return new Detail(summary, list);
  }

  private static String requireTitle(String title) {
    if (title == null || title.isBlank()) {
      throw BusinessException.validation("title", "Chưa nhập tên bài");
    }
    String t = title.strip();
    if (t.length() > 200) {
      throw BusinessException.validation("title", "Tên bài tối đa 200 ký tự");
    }
    return t;
  }

  private static String truncate(String s, int max) {
    return s.length() > max ? s.substring(0, max) : s;
  }

  private static String blankToNull(String s) {
    return s == null || s.isBlank() ? null : s;
  }

  private static String escapeLike(String s) {
    return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }

  private static <T> List<T> nullSafe(List<T> list) {
    return list == null ? List.of() : list;
  }
}
