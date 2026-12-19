enum SessionStatus {
  booked,
  completed,
  studentNoShow,
  teacherAbsent,
  cancelledOnTime,
  cancelledLate,
  cancelledSystem,
  interrupted,
  unknown;

  static SessionStatus fromApi(String? raw) {
    switch (raw?.toUpperCase()) {
      case 'BOOKED':
        return SessionStatus.booked;
      case 'COMPLETED':
        return SessionStatus.completed;
      case 'STUDENT_NO_SHOW':
        return SessionStatus.studentNoShow;
      case 'TEACHER_ABSENT':
        return SessionStatus.teacherAbsent;
      case 'CANCELLED_ON_TIME':
        return SessionStatus.cancelledOnTime;
      case 'CANCELLED_LATE':
        return SessionStatus.cancelledLate;
      case 'CANCELLED_SYSTEM':
        return SessionStatus.cancelledSystem;
      case 'INTERRUPTED':
        return SessionStatus.interrupted;
      default:
        return SessionStatus.unknown;
    }
  }

  String toApi() {
    switch (this) {
      case SessionStatus.booked:
        return 'BOOKED';
      case SessionStatus.completed:
        return 'COMPLETED';
      case SessionStatus.studentNoShow:
        return 'STUDENT_NO_SHOW';
      case SessionStatus.teacherAbsent:
        return 'TEACHER_ABSENT';
      case SessionStatus.cancelledOnTime:
        return 'CANCELLED_ON_TIME';
      case SessionStatus.cancelledLate:
        return 'CANCELLED_LATE';
      case SessionStatus.cancelledSystem:
        return 'CANCELLED_SYSTEM';
      case SessionStatus.interrupted:
        return 'INTERRUPTED';
      case SessionStatus.unknown:
        return 'UNKNOWN';
    }
  }
}

enum InterruptionDecision {
  count,
  makeUp,
  unknown;

  static InterruptionDecision fromApi(String? raw) {
    switch (raw?.toUpperCase()) {
      case 'COUNT':
        return InterruptionDecision.count;
      case 'MAKE_UP':
        return InterruptionDecision.makeUp;
      default:
        return InterruptionDecision.unknown;
    }
  }

  String toApi() {
    switch (this) {
      case InterruptionDecision.count:
        return 'COUNT';
      case InterruptionDecision.makeUp:
        return 'MAKE_UP';
      case InterruptionDecision.unknown:
        return 'UNKNOWN';
    }
  }
}

class SessionDto {
  const SessionDto({
    required this.id,
    required this.enrollmentId,
    required this.teacherId,
    required this.studentId,
    required this.startsAt,
    required this.endsAt,
    required this.status,
    required this.version,
    this.bookedBy,
    this.cancelledBy,
    this.cancelReason,
    this.rescheduledFromId,
    this.outcomeBy,
    this.teacherJoinedAt,
    this.studentJoinedAt,
    this.interruptionDecision,
    this.teacherName,
    this.studentName,
  });

  static const Duration ratingWindow = Duration(days: 7);

  final String id;
  final String enrollmentId;
  final String teacherId;
  final String studentId;
  final DateTime startsAt;
  final DateTime endsAt;
  final SessionStatus status;
  final int version;
  final String? bookedBy;
  final String? cancelledBy;
  final String? cancelReason;
  final String? rescheduledFromId;
  final String? outcomeBy;
  final DateTime? teacherJoinedAt;
  final DateTime? studentJoinedAt;
  final InterruptionDecision? interruptionDecision;
  final String? teacherName;
  final String? studentName;

  int get durationMinutes =>
      ((endsAt.millisecondsSinceEpoch - startsAt.millisecondsSinceEpoch) /
              60000)
          .round();

  bool canRate(DateTime now) {
    if (status != SessionStatus.completed) return false;
    return !endsAt.toUtc().add(ratingWindow).isBefore(now.toUtc());
  }

  SessionDto copyWith({
    String? teacherName,
    String? studentName,
    SessionStatus? status,
  }) {
    return SessionDto(
      id: id,
      enrollmentId: enrollmentId,
      teacherId: teacherId,
      studentId: studentId,
      startsAt: startsAt,
      endsAt: endsAt,
      status: status ?? this.status,
      version: version,
      bookedBy: bookedBy,
      cancelledBy: cancelledBy,
      cancelReason: cancelReason,
      rescheduledFromId: rescheduledFromId,
      outcomeBy: outcomeBy,
      teacherJoinedAt: teacherJoinedAt,
      studentJoinedAt: studentJoinedAt,
      interruptionDecision: interruptionDecision,
      teacherName: teacherName ?? this.teacherName,
      studentName: studentName ?? this.studentName,
    );
  }

  factory SessionDto.fromJson(Map<String, dynamic> json) {
    final rawDecision = _optionalString(json, 'interruptionDecision');
    return SessionDto(
      id: _requireString(json, 'id'),
      enrollmentId: _requireString(json, 'enrollmentId'),
      teacherId: _requireString(json, 'teacherId'),
      studentId: _requireString(json, 'studentId'),
      startsAt: _requireUtcDateTime(json, 'startsAt'),
      endsAt: _requireUtcDateTime(json, 'endsAt'),
      status: SessionStatus.fromApi(_optionalString(json, 'status')),
      version: _requireInt(json, 'version'),
      bookedBy: _optionalString(json, 'bookedBy'),
      cancelledBy: _optionalString(json, 'cancelledBy'),
      cancelReason: _optionalString(json, 'cancelReason'),
      rescheduledFromId: _optionalString(json, 'rescheduledFromId'),
      outcomeBy: _optionalString(json, 'outcomeBy'),
      teacherJoinedAt: _optionalUtcDateTime(json, 'teacherJoinedAt'),
      studentJoinedAt: _optionalUtcDateTime(json, 'studentJoinedAt'),
      interruptionDecision: rawDecision == null
          ? null
          : InterruptionDecision.fromApi(rawDecision),
      teacherName: _optionalString(json, 'teacherName'),
      studentName: _optionalString(json, 'studentName'),
    );
  }

  Map<String, dynamic> toJson() => {
    'id': id,
    'enrollmentId': enrollmentId,
    'teacherId': teacherId,
    'studentId': studentId,
    'startsAt': startsAt.toUtc().toIso8601String(),
    'endsAt': endsAt.toUtc().toIso8601String(),
    'status': status.toApi(),
    'version': version,
    'bookedBy': bookedBy,
    'cancelledBy': cancelledBy,
    'cancelReason': cancelReason,
    'rescheduledFromId': rescheduledFromId,
    'outcomeBy': outcomeBy,
    'teacherJoinedAt': teacherJoinedAt?.toUtc().toIso8601String(),
    'studentJoinedAt': studentJoinedAt?.toUtc().toIso8601String(),
    'interruptionDecision': interruptionDecision?.toApi(),
    'teacherName': teacherName,
    'studentName': studentName,
  };

  @override
  bool operator ==(Object other) =>
      identical(this, other) ||
      other is SessionDto &&
          id == other.id &&
          enrollmentId == other.enrollmentId &&
          teacherId == other.teacherId &&
          studentId == other.studentId &&
          startsAt == other.startsAt &&
          endsAt == other.endsAt &&
          status == other.status &&
          version == other.version &&
          bookedBy == other.bookedBy &&
          cancelledBy == other.cancelledBy &&
          cancelReason == other.cancelReason &&
          rescheduledFromId == other.rescheduledFromId &&
          outcomeBy == other.outcomeBy &&
          teacherJoinedAt == other.teacherJoinedAt &&
          studentJoinedAt == other.studentJoinedAt &&
          interruptionDecision == other.interruptionDecision &&
          teacherName == other.teacherName &&
          studentName == other.studentName;

  @override
  int get hashCode => Object.hash(
    id,
    enrollmentId,
    teacherId,
    studentId,
    startsAt,
    endsAt,
    status,
    version,
    bookedBy,
    cancelledBy,
    cancelReason,
    rescheduledFromId,
    outcomeBy,
    teacherJoinedAt,
    studentJoinedAt,
    interruptionDecision,
    teacherName,
    studentName,
  );
}

String _requireString(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value is String && value.isNotEmpty) return value;
  throw FormatException('Invalid or missing string field "$key".');
}

String? _optionalString(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value == null) return null;
  if (value is String) return value;
  throw FormatException('Expected string or null for field "$key".');
}

int _requireInt(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value is int) return value;
  throw FormatException('Invalid or missing int field "$key".');
}

DateTime _requireUtcDateTime(Map<String, dynamic> json, String key) {
  final raw = _requireString(json, key);
  final parsed = DateTime.tryParse(raw);
  if (parsed == null) {
    throw FormatException('Invalid ISO-8601 timestamp for field "$key": "$raw".');
  }
  return parsed.toUtc();
}

DateTime? _optionalUtcDateTime(Map<String, dynamic> json, String key) {
  final raw = _optionalString(json, key);
  if (raw == null || raw.isEmpty) return null;
  final parsed = DateTime.tryParse(raw);
  if (parsed == null) {
    throw FormatException('Invalid ISO-8601 timestamp for field "$key": "$raw".');
  }
  return parsed.toUtc();
}
