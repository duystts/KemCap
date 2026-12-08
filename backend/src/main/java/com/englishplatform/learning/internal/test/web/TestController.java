package com.englishplatform.learning.internal.test.web;

import com.englishplatform.learning.internal.test.authoring.AuthoringView;
import com.englishplatform.learning.internal.test.authoring.DraftInput;
import com.englishplatform.learning.internal.test.authoring.TestAuthoringService;
import com.englishplatform.learning.internal.test.authoring.TestAuthoringService.AnswerInput;
import com.englishplatform.learning.internal.test.authoring.TestAuthoringService.Detail;
import com.englishplatform.learning.internal.test.authoring.TestAuthoringService.SaveResult;
import com.englishplatform.learning.internal.test.authoring.TestAuthoringService.Summary;
import com.englishplatform.learning.internal.test.authoring.TestAuthoringService.VersionSummary;
import com.englishplatform.learning.internal.test.authoring.TestPurpose;
import com.englishplatform.learning.internal.test.authoring.TestScope;
import com.englishplatform.learning.internal.test.authoring.TestStatus;
import com.englishplatform.learning.internal.test.authoring.ValidationIssue;
import com.englishplatform.learning.internal.test.delivery.AttemptEvaluator;
import com.englishplatform.learning.internal.test.delivery.PaperView;
import com.englishplatform.learning.internal.test.scoring.Diagnosis;
import com.englishplatform.learning.internal.test.scoring.ScoringResult;
import com.englishplatform.shared.security.CurrentUser;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Soạn bài kiểm tra (contracts/rest-api.md của 002, nhóm "learning — soạn bài"). Giáo vụ và giáo
 * viên; quyền theo bài do {@link TestAuthoringService} kiểm (không thấy → 404).
 */
@RestController
@RequestMapping("/api/v1/tests")
@PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
class TestController {

  private final TestAuthoringService service;

  TestController(TestAuthoringService service) {
    this.service = service;
  }

  record TestSummaryDto(
      UUID id,
      String title,
      TestPurpose purpose,
      TestScope scope,
      TestStatus status,
      UUID ownerId,
      String ownerName,
      Integer currentVersionNumber,
      boolean hasDraft,
      Instant updatedAt) {

    static TestSummaryDto of(Summary s) {
      return new TestSummaryDto(
          s.id(),
          s.title(),
          s.purpose(),
          s.scope(),
          s.status(),
          s.ownerId(),
          s.ownerName(),
          s.currentVersionNumber(),
          s.hasDraft(),
          s.updatedAt());
    }
  }

  record TestDetailDto(
      UUID id,
      String title,
      TestPurpose purpose,
      TestScope scope,
      TestStatus status,
      UUID ownerId,
      String ownerName,
      Integer currentVersionNumber,
      boolean hasDraft,
      Instant updatedAt,
      List<VersionSummary> versions) {

    static TestDetailDto of(Detail d) {
      Summary s = d.summary();
      return new TestDetailDto(
          s.id(),
          s.title(),
          s.purpose(),
          s.scope(),
          s.status(),
          s.ownerId(),
          s.ownerName(),
          s.currentVersionNumber(),
          s.hasDraft(),
          s.updatedAt(),
          d.versions());
    }
  }

  record CreateRequest(String title, TestPurpose purpose) {}

  record SaveDraftResponse(Instant savedAt, List<ValidationIssue> issues) {
    static SaveDraftResponse of(SaveResult r) {
      return new SaveDraftResponse(r.savedAt(), r.issues());
    }
  }

  record PreviewScoreRequest(List<AnswerInput> answers) {}

  record AnswerPoints(UUID questionId, BigDecimal points) {}

  /**
   * Kết quả chấm thử: điểm, không có đáp án đúng (NFR-SEC-03). Mức CEFR (kỹ năng và chung) theo
   * {@code Diagnosis} như kết quả thật: {@code A1}…{@code C2} hoặc {@code BELOW_A1} (T248).
   */
  record PreviewScoreResponse(
      List<Diagnosis.SkillLevel> skills,
      String overallCefr,
      BigDecimal score,
      BigDecimal maxScore,
      List<AnswerPoints> answers) {

    static PreviewScoreResponse of(AttemptEvaluator.Evaluation ev) {
      ScoringResult r = ev.scoring();
      return new PreviewScoreResponse(
          ev.diagnosis().skills(),
          ev.diagnosis().overallCefr(),
          r.score(),
          r.maxScore(),
          r.perQuestionPoints().entrySet().stream()
              .map((Map.Entry<UUID, BigDecimal> e) -> new AnswerPoints(e.getKey(), e.getValue()))
              .toList());
    }
  }

  @GetMapping
  List<TestSummaryDto> list(
      @RequestParam(required = false) TestPurpose purpose,
      @RequestParam(required = false) TestStatus status,
      @RequestParam(required = false) TestScope scope,
      @RequestParam(required = false) String q) {
    return service.list(purpose, status, scope, q, CurrentUser.require()).stream()
        .map(TestSummaryDto::of)
        .toList();
  }

  @PostMapping
  ResponseEntity<TestDetailDto> create(@RequestBody CreateRequest r) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(TestDetailDto.of(service.create(r.title(), r.purpose(), CurrentUser.require())));
  }

  @GetMapping("/{id}")
  TestDetailDto get(@PathVariable UUID id) {
    return TestDetailDto.of(service.detail(id, CurrentUser.require()));
  }

  @GetMapping("/{id}/draft")
  AuthoringView draft(@PathVariable UUID id) {
    return service.getDraft(id, CurrentUser.require());
  }

  @PutMapping("/{id}/draft")
  SaveDraftResponse saveDraft(@PathVariable UUID id, @RequestBody DraftInput input) {
    return SaveDraftResponse.of(service.saveDraft(id, input, CurrentUser.require()));
  }

  @PostMapping("/{id}/publish")
  TestDetailDto publish(@PathVariable UUID id) {
    return TestDetailDto.of(service.publish(id, CurrentUser.require()));
  }

  @PostMapping("/{id}/unpublish")
  TestDetailDto unpublish(@PathVariable UUID id) {
    return TestDetailDto.of(service.unpublish(id, CurrentUser.require()));
  }

  @PostMapping("/{id}/duplicate")
  ResponseEntity<TestDetailDto> duplicate(@PathVariable UUID id) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(TestDetailDto.of(service.duplicate(id, CurrentUser.require())));
  }

  @DeleteMapping("/{id}")
  ResponseEntity<Void> delete(@PathVariable UUID id) {
    service.delete(id, CurrentUser.require());
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/{id}/preview")
  PaperView preview(@PathVariable UUID id) {
    return service.preview(id, CurrentUser.require());
  }

  @PostMapping("/{id}/preview/score")
  PreviewScoreResponse previewScore(
      @PathVariable UUID id, @RequestBody(required = false) PreviewScoreRequest r) {
    return PreviewScoreResponse.of(
        service.previewScore(id, r == null ? List.of() : r.answers(), CurrentUser.require()));
  }
}
