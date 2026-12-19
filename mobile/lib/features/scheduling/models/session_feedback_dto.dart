class SessionFeedbackDto {
  const SessionFeedbackDto({
    required this.sessionId,
    required this.studentId,
    required this.teacherId,
    required this.stars,
    this.comment,
    required this.createdAt,
  });

  final String sessionId;
  final String studentId;
  final String teacherId;
  final int stars;
  final String? comment;
  final DateTime createdAt;

  factory SessionFeedbackDto.fromJson(Map<String, dynamic> json) {
    final comment = json['comment'];
    if (comment != null && comment is! String) {
      throw const FormatException(
        'Expected string or null for field "comment".',
      );
    }
    return SessionFeedbackDto(
      sessionId: _requireString(json, 'sessionId'),
      studentId: _requireString(json, 'studentId'),
      teacherId: _requireString(json, 'teacherId'),
      stars: _requireInt(json, 'stars'),
      comment: comment as String?,
      createdAt: _requireUtcDateTime(json, 'createdAt'),
    );
  }

  Map<String, dynamic> toJson() => {
    'sessionId': sessionId,
    'studentId': studentId,
    'teacherId': teacherId,
    'stars': stars,
    'comment': comment,
    'createdAt': createdAt.toUtc().toIso8601String(),
  };

  @override
  bool operator ==(Object other) =>
      identical(this, other) ||
      other is SessionFeedbackDto &&
          sessionId == other.sessionId &&
          studentId == other.studentId &&
          teacherId == other.teacherId &&
          stars == other.stars &&
          comment == other.comment &&
          createdAt == other.createdAt;

  @override
  int get hashCode =>
      Object.hash(sessionId, studentId, teacherId, stars, comment, createdAt);
}

String _requireString(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value is String && value.isNotEmpty) return value;
  throw FormatException('Invalid or missing string field "$key".');
}

int _requireInt(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value is int) return value;
  throw FormatException('Invalid or missing int field "$key".');
}

DateTime _requireUtcDateTime(Map<String, dynamic> json, String key) {
  final value = _requireString(json, key);
  final parsed = DateTime.tryParse(value);
  if (parsed == null) {
    throw FormatException('Invalid ISO-8601 timestamp for field "$key": "$value".');
  }
  return parsed.toUtc();
}
