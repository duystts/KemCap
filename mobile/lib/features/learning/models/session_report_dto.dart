import 'json_parsing.dart';

/// Phiếu đánh giá buổi học (khớp SessionReportController.ReportDto)
/// LƯU Ý: có trường teacherAssigned bắt buộc (fail-closed)
class SessionReportDto {
  const SessionReportDto({
    required this.id,
    required this.sessionId,
    required this.teacherId,
    required this.studentId,
    required this.status,
    required this.sessionEndsAt,
    required this.dueAt,
    required this.overdue,
    this.onTime,
    required this.taughtTopicIds,
    this.scores,
    this.comment,
    this.submittedAt,
    required this.teacherAssigned,
    this.closeReason,
    this.closedAt,
  });

  final String id;
  final String sessionId;
  final String teacherId;
  final String studentId;
  final String status; // 'PENDING' | 'SUBMITTED' | 'CLOSED'
  final DateTime sessionEndsAt;
  final DateTime dueAt;
  final bool overdue;
  final bool? onTime;
  final List<String> taughtTopicIds;
  final ReportScores? scores;
  final String? comment;
  final DateTime? submittedAt;

  /// **QUAN TRỌNG**: Nếu false, giáo viên không còn phụ trách học viên
  /// → UI phải ẩn/không gửi taughtTopicIds và completedTopicIds
  final bool teacherAssigned;

  final String? closeReason;
  final DateTime? closedAt;

  factory SessionReportDto.fromJson(Map<String, dynamic> json) {
    final scoresJson = optionalMap(json, 'scores');
    return SessionReportDto(
      id: requireString(json, 'id'),
      sessionId: requireString(json, 'sessionId'),
      teacherId: requireString(json, 'teacherId'),
      studentId: requireString(json, 'studentId'),
      status: requireString(json, 'status'),
      sessionEndsAt: requireUtcDateTime(json, 'sessionEndsAt'),
      dueAt: requireUtcDateTime(json, 'dueAt'),
      overdue: requireBool(json, 'overdue'),
      onTime: optionalBool(json, 'onTime'),
      taughtTopicIds: requireStringList(json, 'taughtTopicIds'),
      scores: scoresJson != null ? ReportScores.fromJson(scoresJson) : null,
      comment: optionalString(json, 'comment'),
      submittedAt: optionalUtcDateTime(json, 'submittedAt'),
      teacherAssigned: requireBool(json, 'teacherAssigned'),
      closeReason: optionalString(json, 'closeReason'),
      closedAt: optionalUtcDateTime(json, 'closedAt'),
    );
  }

  Map<String, dynamic> toJson() => {
        'id': id,
        'sessionId': sessionId,
        'teacherId': teacherId,
        'studentId': studentId,
        'status': status,
        'sessionEndsAt': sessionEndsAt.toUtc().toIso8601String(),
        'dueAt': dueAt.toUtc().toIso8601String(),
        'overdue': overdue,
        if (onTime != null) 'onTime': onTime,
        'taughtTopicIds': taughtTopicIds,
        if (scores != null) 'scores': scores!.toJson(),
        if (comment != null) 'comment': comment,
        if (submittedAt != null)
          'submittedAt': submittedAt!.toUtc().toIso8601String(),
        'teacherAssigned': teacherAssigned,
        if (closeReason != null) 'closeReason': closeReason,
        if (closedAt != null) 'closedAt': closedAt!.toUtc().toIso8601String(),
      };
}

/// Dòng tóm tắt phiếu đánh giá cho GET /api/v1/session-reports
/// (khớp SessionReportController.ReportListItem)
class ReportListItem {
  const ReportListItem({
    required this.sessionId,
    required this.teacherId,
    this.teacherName,
    required this.studentId,
    required this.studentName,
    required this.status,
    required this.sessionEndsAt,
    required this.dueAt,
    required this.overdue,
    this.onTime,
  });

  final String sessionId;
  final String teacherId;
  final String? teacherName;
  final String studentId;
  final String studentName;
  final String status; // 'PENDING' | 'SUBMITTED' | 'CLOSED'
  final DateTime sessionEndsAt;
  final DateTime dueAt;
  final bool overdue;
  final bool? onTime;

  factory ReportListItem.fromJson(Map<String, dynamic> json) {
    return ReportListItem(
      sessionId: requireString(json, 'sessionId'),
      teacherId: requireString(json, 'teacherId'),
      teacherName: optionalString(json, 'teacherName'),
      studentId: requireString(json, 'studentId'),
      studentName: requireString(json, 'studentName'),
      status: requireString(json, 'status'),
      sessionEndsAt: requireUtcDateTime(json, 'sessionEndsAt'),
      dueAt: requireUtcDateTime(json, 'dueAt'),
      overdue: requireBool(json, 'overdue'),
      onTime: optionalBool(json, 'onTime'),
    );
  }

  Map<String, dynamic> toJson() => {
        'sessionId': sessionId,
        'teacherId': teacherId,
        if (teacherName != null) 'teacherName': teacherName,
        'studentId': studentId,
        'studentName': studentName,
        'status': status,
        'sessionEndsAt': sessionEndsAt.toUtc().toIso8601String(),
        'dueAt': dueAt.toUtc().toIso8601String(),
        'overdue': overdue,
        if (onTime != null) 'onTime': onTime,
      };
}

/// Điểm 5 kỹ năng trong phiếu đánh giá (thang nguyên 1..5)
class ReportScores {
  const ReportScores({
    this.listening,
    this.speaking,
    this.reading,
    this.writing,
    this.grammarVocab,
  });

  final int? listening;
  final int? speaking;
  final int? reading;
  final int? writing;
  final int? grammarVocab;

  bool get isEmpty =>
      listening == null &&
      speaking == null &&
      reading == null &&
      writing == null &&
      grammarVocab == null;

  factory ReportScores.fromJson(Map<String, dynamic> json) {
    return ReportScores(
      listening: optionalInt(json, 'listening'),
      speaking: optionalInt(json, 'speaking'),
      reading: optionalInt(json, 'reading'),
      writing: optionalInt(json, 'writing'),
      grammarVocab: optionalInt(json, 'grammarVocab'),
    );
  }

  Map<String, dynamic> toJson() => {
        if (listening != null) 'listening': listening,
        if (speaking != null) 'speaking': speaking,
        if (reading != null) 'reading': reading,
        if (writing != null) 'writing': writing,
        if (grammarVocab != null) 'grammarVocab': grammarVocab,
      };
}

/// Bài tập về nhà đính kèm khi nộp phiếu đánh giá buổi học.
class NewAssignmentInput {
  const NewAssignmentInput({
    required this.title,
    this.instructions,
    this.dueAt,
  });

  final String title;
  final String? instructions;
  final DateTime? dueAt;

  Map<String, dynamic> toJson() => {
        'title': title.trim(),
        if (instructions != null && instructions!.trim().isNotEmpty)
          'instructions': instructions!.trim(),
        if (dueAt != null) 'dueAt': dueAt!.toUtc().toIso8601String(),
      };
}

/// Payload cho PUT /api/v1/sessions/{sessionId}/report.
class SubmitReportRequest {
  const SubmitReportRequest({
    this.taughtTopicIds = const [],
    this.completedTopicIds = const [],
    required this.scores,
    required this.comment,
    this.assignments = const [],
  });

  final List<String> taughtTopicIds;
  final List<String> completedTopicIds;
  final ReportScores scores;
  final String comment;
  final List<NewAssignmentInput> assignments;

  Map<String, dynamic> toJson() => {
        'taughtTopicIds': taughtTopicIds,
        'completedTopicIds': completedTopicIds,
        'scores': scores.toJson(),
        'comment': comment.trim(),
        'assignments': assignments.map((a) => a.toJson()).toList(),
      };
}
