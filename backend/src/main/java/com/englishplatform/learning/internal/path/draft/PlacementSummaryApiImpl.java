package com.englishplatform.learning.internal.path.draft;

import com.englishplatform.learning.PlacementSummary;
import com.englishplatform.learning.PlacementSummaryApi;
import com.englishplatform.learning.internal.path.DiagnosisSnapshot;
import com.englishplatform.learning.internal.test.delivery.PlacementDiagnosisReader;
import com.englishplatform.shared.security.CurrentUser;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class PlacementSummaryApiImpl implements PlacementSummaryApi {

  private final PlacementDiagnosisReader reader;
  private final PathDraftAccess pathDraftAccess;

  PlacementSummaryApiImpl(PlacementDiagnosisReader reader, PathDraftAccess pathDraftAccess) {
    this.reader = reader;
    this.pathDraftAccess = pathDraftAccess;
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<PlacementSummary> latestCompletedPlacement(CurrentUser actor, UUID studentId) {
    if (!actor.id().equals(studentId)) {
      pathDraftAccess.require(actor, studentId);
    }
    return reader
        .latestCompletedPlacement(studentId)
        .flatMap(latest -> reader.snapshotForAi(latest.attemptId()))
        .map(PlacementSummaryApiImpl::toSummary);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<PlacementSummary> placementForAi(
      CurrentUser actor, UUID studentId, UUID attemptId) {
    if (!actor.id().equals(studentId)) {
      pathDraftAccess.require(actor, studentId);
    }
    if (attemptId != null) {
      return reader
          .snapshotForAi(attemptId)
          .filter(d -> d.studentId().equals(studentId))
          .map(PlacementSummaryApiImpl::toSummary);
    }
    return reader
        .latestSubmittedPlacement(studentId)
        .flatMap(latest -> reader.snapshotForAi(latest.attemptId()))
        .map(PlacementSummaryApiImpl::toSummary);
  }

  private static PlacementSummary toSummary(PlacementDiagnosisReader.PlacementDiagnosisForAi d) {
    DiagnosisSnapshot snapshot = d.snapshot();
    Map<String, String> skillCefrs = new LinkedHashMap<>();
    for (DiagnosisSnapshot.SkillScore s : snapshot.skills()) {
      skillCefrs.put(s.skill().name(), s.cefr() == null ? "PENDING" : s.cefr());
    }
    return new PlacementSummary(
        snapshot.attemptId(),
        snapshot.overallCefr(),
        snapshot.vocabLevel(),
        snapshot.weakTopics().stream().map(DiagnosisSnapshot.WeakTopic::name).toList(),
        snapshot.unknownWords().stream().map(DiagnosisSnapshot.UnknownWord::word).toList(),
        skillCefrs,
        d.preliminary(),
        d.aimGoalType(),
        d.aimTargetCefr(),
        d.aimTargetLabel(),
        d.aimSelfLevel(),
        d.aimWeeklyHours());
  }
}
