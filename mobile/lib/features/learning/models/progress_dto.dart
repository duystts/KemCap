import 'json_parsing.dart';
import 'session_report_dto.dart';

/// Tiến độ học tập (khớp ProgressController.ProgressDto)
class ProgressDto {
  const ProgressDto({
    required this.skillSeries,
    this.pathCompletion,
    required this.recentReports,
    required this.testResults,
  });

  final List<SkillPoint> skillSeries;
  final int? pathCompletion;
  final List<RecentReport> recentReports;
  final List<ProgressTestResultDto> testResults;

  factory ProgressDto.fromJson(Map<String, dynamic> json) {
    return ProgressDto(
      skillSeries: requireList(json, 'skillSeries')
          .map((e) => SkillPoint.fromJson(requireMap(e, 'skillSeries[]')))
          .toList(),
      pathCompletion: optionalInt(json, 'pathCompletion'),
      recentReports: requireList(json, 'recentReports')
          .map((e) => RecentReport.fromJson(requireMap(e, 'recentReports[]')))
          .toList(),
      testResults: requireList(json, 'testResults')
          .map(
            (e) => ProgressTestResultDto.fromJson(
              requireMap(e, 'testResults[]'),
            ),
          )
          .toList(),
    );
  }

  Map<String, dynamic> toJson() => {
        'skillSeries': skillSeries.map((e) => e.toJson()).toList(),
        if (pathCompletion != null) 'pathCompletion': pathCompletion,
        'recentReports': recentReports.map((e) => e.toJson()).toList(),
        'testResults': testResults.map((e) => e.toJson()).toList(),
      };
}

class SkillPoint {
  const SkillPoint({
    required this.sessionId,
    required this.date,
    this.listening,
    this.speaking,
    this.reading,
    this.writing,
    this.grammarVocab,
  });

  final String sessionId;
  final String date; // LocalDate: YYYY-MM-DD
  final int? listening;
  final int? speaking;
  final int? reading;
  final int? writing;
  final int? grammarVocab;

  factory SkillPoint.fromJson(Map<String, dynamic> json) {
    return SkillPoint(
      sessionId: requireString(json, 'sessionId'),
      date: requireString(json, 'date'),
      listening: optionalInt(json, 'listening'),
      speaking: optionalInt(json, 'speaking'),
      reading: optionalInt(json, 'reading'),
      writing: optionalInt(json, 'writing'),
      grammarVocab: optionalInt(json, 'grammarVocab'),
    );
  }

  Map<String, dynamic> toJson() => {
        'sessionId': sessionId,
        'date': date,
        if (listening != null) 'listening': listening,
        if (speaking != null) 'speaking': speaking,
        if (reading != null) 'reading': reading,
        if (writing != null) 'writing': writing,
        if (grammarVocab != null) 'grammarVocab': grammarVocab,
      };
}

class RecentReport {
  const RecentReport({
    required this.sessionId,
    required this.sessionEndsAt,
    required this.submittedAt,
    this.scores,
    this.comment,
  });

  final String sessionId;
  final DateTime sessionEndsAt;
  final DateTime submittedAt;
  final ReportScores? scores;
  final String? comment;

  factory RecentReport.fromJson(Map<String, dynamic> json) {
    final scoresJson = optionalMap(json, 'scores');
    return RecentReport(
      sessionId: requireString(json, 'sessionId'),
      sessionEndsAt: requireUtcDateTime(json, 'sessionEndsAt'),
      submittedAt: requireUtcDateTime(json, 'submittedAt'),
      scores: scoresJson != null ? ReportScores.fromJson(scoresJson) : null,
      comment: optionalString(json, 'comment'),
    );
  }

  Map<String, dynamic> toJson() => {
        'sessionId': sessionId,
        'sessionEndsAt': sessionEndsAt.toUtc().toIso8601String(),
        'submittedAt': submittedAt.toUtc().toIso8601String(),
        if (scores != null) 'scores': scores!.toJson(),
        if (comment != null) 'comment': comment,
      };
}

class ProgressTestResultDto {
  const ProgressTestResultDto({
    required this.assignmentId,
    required this.title,
    required this.submittedAt,
    this.score10,
    required this.late,
  });

  final String assignmentId;
  final String title;
  final DateTime submittedAt;
  final double? score10;
  final bool late;

  factory ProgressTestResultDto.fromJson(Map<String, dynamic> json) {
    return ProgressTestResultDto(
      assignmentId: requireString(json, 'assignmentId'),
      title: requireString(json, 'title'),
      submittedAt: requireUtcDateTime(json, 'submittedAt'),
      score10: optionalDouble(json, 'score10'),
      late: requireBool(json, 'late'),
    );
  }

  Map<String, dynamic> toJson() => {
        'assignmentId': assignmentId,
        'title': title,
        'submittedAt': submittedAt.toUtc().toIso8601String(),
        if (score10 != null) 'score10': score10,
        'late': late,
      };
}
