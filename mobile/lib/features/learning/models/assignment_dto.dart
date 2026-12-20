import 'json_parsing.dart';

/// Bài tập giao cho học viên (khớp AssignmentController.AssignmentDto)
class AssignmentDto {
  const AssignmentDto({
    required this.id,
    required this.sessionId,
    required this.studentId,
    required this.teacherId,
    required this.title,
    this.instructions,
    this.dueAt,
    required this.status,
    this.submission,
  });

  final String id;
  final String sessionId;
  final String studentId;
  final String teacherId;
  final String title;
  final String? instructions;
  final DateTime? dueAt;
  final String status; // 'PENDING' | 'SUBMITTED' | 'GRADED'
  final AssignmentSubmission? submission;

  factory AssignmentDto.fromJson(Map<String, dynamic> json) {
    final submissionJson = optionalMap(json, 'submission');
    return AssignmentDto(
      id: requireString(json, 'id'),
      sessionId: requireString(json, 'sessionId'),
      studentId: requireString(json, 'studentId'),
      teacherId: requireString(json, 'teacherId'),
      title: requireString(json, 'title'),
      instructions: optionalString(json, 'instructions'),
      dueAt: optionalUtcDateTime(json, 'dueAt'),
      status: requireString(json, 'status'),
      submission: submissionJson != null
          ? AssignmentSubmission.fromJson(submissionJson)
          : null,
    );
  }

  Map<String, dynamic> toJson() => {
        'id': id,
        'sessionId': sessionId,
        'studentId': studentId,
        'teacherId': teacherId,
        'title': title,
        if (instructions != null) 'instructions': instructions,
        if (dueAt != null) 'dueAt': dueAt!.toUtc().toIso8601String(),
        'status': status,
        if (submission != null) 'submission': submission!.toJson(),
      };
}

class AssignmentSubmission {
  const AssignmentSubmission({
    required this.textAnswer,
    required this.submittedAt,
    required this.late,
    this.score,
    this.feedback,
    this.gradedBy,
    this.gradedAt,
  });

  final String textAnswer;
  final DateTime submittedAt;
  final bool late;
  final double? score;
  final String? feedback;
  final String? gradedBy;
  final DateTime? gradedAt;

  factory AssignmentSubmission.fromJson(Map<String, dynamic> json) {
    return AssignmentSubmission(
      textAnswer: requireString(json, 'textAnswer'),
      submittedAt: requireUtcDateTime(json, 'submittedAt'),
      late: requireBool(json, 'late'),
      score: optionalDouble(json, 'score'),
      feedback: optionalString(json, 'feedback'),
      gradedBy: optionalString(json, 'gradedBy'),
      gradedAt: optionalUtcDateTime(json, 'gradedAt'),
    );
  }

  Map<String, dynamic> toJson() => {
        'textAnswer': textAnswer,
        'submittedAt': submittedAt.toUtc().toIso8601String(),
        'late': late,
        if (score != null) 'score': score,
        if (feedback != null) 'feedback': feedback,
        if (gradedBy != null) 'gradedBy': gradedBy,
        if (gradedAt != null) 'gradedAt': gradedAt!.toUtc().toIso8601String(),
      };
}
