package com.englishplatform.learning.internal.test.web;

import com.englishplatform.learning.internal.test.delivery.AttemptService;
import com.englishplatform.learning.internal.test.delivery.AttemptSource;
import com.englishplatform.learning.internal.test.delivery.ResultView;
import com.englishplatform.learning.internal.test.grading.GradingService;
import com.englishplatform.shared.security.CurrentUser;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Lượt làm bài (contracts/rest-api.md "learning — làm bài"). Thao tác làm bài chỉ dành cho học viên
 * chủ lượt (vai trò khác 403, học viên khác 404); xem lượt: chủ lượt, giáo vụ, người chấm, giáo
 * viên phụ trách.
 */
@RestController
class AttemptController {

  private final AttemptService attempts;
  private final GradingService grading;

  AttemptController(AttemptService attempts, GradingService grading) {
    this.attempts = attempts;
    this.grading = grading;
  }

  record AnswerRequest(List<UUID> selectedOptionIds, String textAnswer) {}

  record UnknownWordsRequest(List<String> words) {}

  /**
   * Chủ lượt: {@code AttemptView} khi còn mở, {@code ResultView} khi đã nộp. Nhân sự: {@code
   * GradingView}.
   */
  @GetMapping("/api/v1/attempts/{id}")
  @PreAuthorize("isAuthenticated()")
  Object get(@PathVariable UUID id) {
    CurrentUser caller = CurrentUser.require();
    return switch (attempts.viewerOf(id, caller)) {
      case OWNER -> attempts.ownerView(id, caller);
      case STAFF -> grading.view(id, caller);
    };
  }

  @PutMapping("/api/v1/attempts/{id}/answers/{questionId}")
  @PreAuthorize("hasRole('STUDENT')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void saveAnswer(
      @PathVariable UUID id, @PathVariable UUID questionId, @RequestBody AnswerRequest r) {
    attempts.saveAnswer(
        id,
        questionId,
        r == null ? null : r.selectedOptionIds(),
        r == null ? null : r.textAnswer(),
        CurrentUser.require());
  }

  @PostMapping("/api/v1/attempts/{id}/submit")
  @PreAuthorize("hasRole('STUDENT')")
  ResultView submit(@PathVariable UUID id) {
    return attempts.submit(id, CurrentUser.require());
  }

  @PostMapping("/api/v1/attempts/{id}/groups/{groupId}/play")
  @PreAuthorize("hasRole('STUDENT')")
  AttemptService.PlayResult play(@PathVariable UUID id, @PathVariable UUID groupId) {
    return attempts.play(id, groupId, CurrentUser.require());
  }

  @PostMapping("/api/v1/attempts/{id}/audio-issue")
  @PreAuthorize("hasRole('STUDENT')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void audioIssue(@PathVariable UUID id) {
    attempts.reportAudioIssue(id, CurrentUser.require());
  }

  @PutMapping("/api/v1/attempts/{id}/questions/{questionId}/unknown-words")
  @PreAuthorize("hasRole('STUDENT')")
  AttemptService.UnknownWordsResult unknownWords(
      @PathVariable UUID id, @PathVariable UUID questionId, @RequestBody UnknownWordsRequest r) {
    return attempts.markUnknownWords(
        id, questionId, r == null ? null : r.words(), CurrentUser.require());
  }

  @GetMapping("/api/v1/me/attempts")
  @PreAuthorize("hasRole('STUDENT')")
  List<AttemptService.MyAttempt> mine(@RequestParam(required = false) AttemptSource source) {
    return attempts.listMine(CurrentUser.require(), source);
  }
}
