enum EnrollmentStatus {
  pendingPayment,
  active,
  exhausted,
  expired,
  cancelled,
  unknown;

  static EnrollmentStatus fromApi(String? raw) {
    switch (raw?.toUpperCase()) {
      case 'PENDING_PAYMENT':
        return EnrollmentStatus.pendingPayment;
      case 'ACTIVE':
        return EnrollmentStatus.active;
      case 'EXHAUSTED':
        return EnrollmentStatus.exhausted;
      case 'EXPIRED':
        return EnrollmentStatus.expired;
      case 'CANCELLED':
        return EnrollmentStatus.cancelled;
      default:
        return EnrollmentStatus.unknown;
    }
  }

  String toApi() {
    switch (this) {
      case EnrollmentStatus.pendingPayment:
        return 'PENDING_PAYMENT';
      case EnrollmentStatus.active:
        return 'ACTIVE';
      case EnrollmentStatus.exhausted:
        return 'EXHAUSTED';
      case EnrollmentStatus.expired:
        return 'EXPIRED';
      case EnrollmentStatus.cancelled:
        return 'CANCELLED';
      case EnrollmentStatus.unknown:
        return 'UNKNOWN';
    }
  }
}

enum EnrollmentSource {
  admin,
  self,
  unknown;

  static EnrollmentSource fromApi(String? raw) {
    switch (raw?.toUpperCase()) {
      case 'ADMIN':
        return EnrollmentSource.admin;
      case 'SELF':
        return EnrollmentSource.self;
      default:
        return EnrollmentSource.unknown;
    }
  }

  String toApi() => name.toUpperCase();
}

class EnrollmentDto {
  const EnrollmentDto({
    required this.id,
    required this.studentId,
    this.teacherId,
    required this.packageId,
    required this.sessionsTotal,
    required this.sessionsReserved,
    required this.sessionsConsumed,
    required this.sessionsRemaining,
    required this.sessionMinutes,
    this.priceVnd,
    this.activatedAt,
    this.expiresAt,
    required this.status,
    required this.source,
    this.durationMonths = 1,
    required this.version,
  });

  final String id;
  final String studentId;
  final String? teacherId;
  final String packageId;
  final int sessionsTotal;
  final int sessionsReserved;
  final int sessionsConsumed;
  final int sessionsRemaining;
  final int sessionMinutes;
  final int? priceVnd;
  final DateTime? activatedAt;
  final DateTime? expiresAt;
  final EnrollmentStatus status;
  final EnrollmentSource source;
  final int durationMonths;
  final int version;

  bool get isActive => status == EnrollmentStatus.active;

  factory EnrollmentDto.fromJson(Map<String, dynamic> json) {
    return EnrollmentDto(
      id: _requireString(json, 'id'),
      studentId: _requireString(json, 'studentId'),
      teacherId: _optionalString(json, 'teacherId'),
      packageId: _requireString(json, 'packageId'),
      sessionsTotal: _requireInt(json, 'sessionsTotal'),
      sessionsReserved: _requireInt(json, 'sessionsReserved'),
      sessionsConsumed: _requireInt(json, 'sessionsConsumed'),
      sessionsRemaining: _requireInt(json, 'sessionsRemaining'),
      sessionMinutes: _requireInt(json, 'sessionMinutes'),
      priceVnd: _optionalInt(json, 'priceVnd'),
      activatedAt: _optionalUtcDateTime(json, 'activatedAt'),
      expiresAt: _optionalUtcDateTime(json, 'expiresAt'),
      status: EnrollmentStatus.fromApi(_optionalString(json, 'status')),
      source: EnrollmentSource.fromApi(_optionalString(json, 'source')),
      durationMonths: _optionalInt(json, 'durationMonths') ?? 1,
      version: _requireInt(json, 'version'),
    );
  }

  Map<String, dynamic> toJson() => {
    'id': id,
    'studentId': studentId,
    'teacherId': teacherId,
    'packageId': packageId,
    'sessionsTotal': sessionsTotal,
    'sessionsReserved': sessionsReserved,
    'sessionsConsumed': sessionsConsumed,
    'sessionsRemaining': sessionsRemaining,
    'sessionMinutes': sessionMinutes,
    'priceVnd': priceVnd,
    'activatedAt': activatedAt?.toUtc().toIso8601String(),
    'expiresAt': expiresAt?.toUtc().toIso8601String(),
    'status': status.toApi(),
    'source': source.toApi(),
    'durationMonths': durationMonths,
    'version': version,
  };

  @override
  bool operator ==(Object other) =>
      identical(this, other) ||
      other is EnrollmentDto &&
          id == other.id &&
          studentId == other.studentId &&
          teacherId == other.teacherId &&
          packageId == other.packageId &&
          sessionsTotal == other.sessionsTotal &&
          sessionsReserved == other.sessionsReserved &&
          sessionsConsumed == other.sessionsConsumed &&
          sessionsRemaining == other.sessionsRemaining &&
          sessionMinutes == other.sessionMinutes &&
          priceVnd == other.priceVnd &&
          activatedAt == other.activatedAt &&
          expiresAt == other.expiresAt &&
          status == other.status &&
          source == other.source &&
          durationMonths == other.durationMonths &&
          version == other.version;

  @override
  int get hashCode => Object.hash(
    id,
    studentId,
    teacherId,
    packageId,
    sessionsTotal,
    sessionsReserved,
    sessionsConsumed,
    sessionsRemaining,
    sessionMinutes,
    priceVnd,
    activatedAt,
    expiresAt,
    status,
    source,
    durationMonths,
    version,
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

int? _optionalInt(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value == null) return null;
  if (value is int) return value;
  throw FormatException('Expected int or null for field "$key".');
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
