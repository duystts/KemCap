/// Bài tập giao cho học viên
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
  final String? dueAt;
  final String status; // 'PENDING' | 'SUBMITTED' | 'GRADED'
  final AssignmentSubmission? submission;

  factory AssignmentDto.fromJson(Map<String, dynamic> json) {
    return AssignmentDto(
      id: json['id'] as String? ?? '',
      sessionId: json['sessionId'] as String? ?? '',
      studentId: json['studentId'] as String? ?? '',
      teacherId: json['teacherId'] as String? ?? '',
      title: json['title'] as String? ?? '',
      instructions: json['instructions'] as String?,
      dueAt: json['dueAt'] as String?,
      status: json['status'] as String? ?? 'PENDING',
      submission: json['submission'] != null
          ? AssignmentSubmission.fromJson(
              json['submission'] as Map<String, dynamic>)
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
        if (dueAt != null) 'dueAt': dueAt,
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
  final String submittedAt;
  final bool late;
  final double? score;
  final String? feedback;
  final String? gradedBy;
  final String? gradedAt;

  factory AssignmentSubmission.fromJson(Map<String, dynamic> json) {
    return AssignmentSubmission(
      textAnswer: json['textAnswer'] as String? ?? '',
      submittedAt: json['submittedAt'] as String? ?? '',
      late: json['late'] as bool? ?? false,
      score: (json['score'] as num?)?.toDouble(),
      feedback: json['feedback'] as String?,
      gradedBy: json['gradedBy'] as String?,
      gradedAt: json['gradedAt'] as String?,
    );
  }

  Map<String, dynamic> toJson() => {
        'textAnswer': textAnswer,
        'submittedAt': submittedAt,
        'late': late,
        if (score != null) 'score': score,
        if (feedback != null) 'feedback': feedback,
        if (gradedBy != null) 'gradedBy': gradedBy,
        if (gradedAt != null) 'gradedAt': gradedAt,
      };
}
