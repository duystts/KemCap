typedef AvailabilityRule = AvailabilityRuleDto;
typedef AvailabilityException = AvailabilityExceptionDto;

/// Thứ trong tuần khớp `java.time.DayOfWeek` và bảng nhãn ở `AvailabilityEditor.tsx`.
enum AvailabilityDayOfWeek {
  monday('MONDAY', 'Thứ Hai'),
  tuesday('TUESDAY', 'Thứ Ba'),
  wednesday('WEDNESDAY', 'Thứ Tư'),
  thursday('THURSDAY', 'Thứ Năm'),
  friday('FRIDAY', 'Thứ Sáu'),
  saturday('SATURDAY', 'Thứ Bảy'),
  sunday('SUNDAY', 'Chủ Nhật');

  const AvailabilityDayOfWeek(this.apiValue, this.label);

  final String apiValue;
  final String label;

  static AvailabilityDayOfWeek fromApi(String raw) {
    final normalized = raw.toUpperCase();
    for (final day in AvailabilityDayOfWeek.values) {
      if (day.apiValue == normalized) return day;
    }
    throw FormatException('Unknown dayOfWeek "$raw"');
  }

  String toApi() => apiValue;
}

final RegExp _localTimeRegex = RegExp(
  r'^([01]\d|2[0-3]):[0-5]\d(:[0-5]\d)?$',
);
final RegExp _localDateRegex = RegExp(r'^\d{4}-\d{2}-\d{2}$');

/// Quy tắc khung giờ rảnh hằng tuần (`GET/PUT /api/v1/teachers/{id}/availability`).
class AvailabilityRuleDto {
  const AvailabilityRuleDto({
    required this.dayOfWeek,
    required this.startTime,
    required this.endTime,
  });

  final AvailabilityDayOfWeek dayOfWeek;
  final String startTime; // "HH:mm" hoặc "HH:mm:ss"
  final String endTime; // "HH:mm" hoặc "HH:mm:ss"

  /// Chuỗi hiển thị `"HH:mm"` khớp `rule.startTime.slice(0, 5)` trên Web FE.
  String get startHm =>
      startTime.length >= 5 ? startTime.substring(0, 5) : startTime;

  /// Chuỗi hiển thị `"HH:mm"` khớp `rule.endTime.slice(0, 5)` trên Web FE.
  String get endHm => endTime.length >= 5 ? endTime.substring(0, 5) : endTime;

  factory AvailabilityRuleDto.fromJson(Map<String, dynamic> json) {
    return AvailabilityRuleDto(
      dayOfWeek: AvailabilityDayOfWeek.fromApi(
        _requireNonEmptyString(json, 'dayOfWeek'),
      ),
      startTime: _requireLocalTime(json, 'startTime'),
      endTime: _requireLocalTime(json, 'endTime'),
    );
  }

  Map<String, dynamic> toJson() => {
    'dayOfWeek': dayOfWeek.toApi(),
    'startTime': startTime,
    'endTime': endTime,
  };

  @override
  bool operator ==(Object other) =>
      identical(this, other) ||
      other is AvailabilityRuleDto &&
          dayOfWeek == other.dayOfWeek &&
          startHm == other.startHm &&
          endHm == other.endHm;

  @override
  int get hashCode => Object.hash(dayOfWeek, startHm, endHm);
}

/// Ngày nghỉ ngoại lệ của giáo viên (`GET/POST /api/v1/teachers/{id}/availability/exceptions`).
class AvailabilityExceptionDto {
  const AvailabilityExceptionDto({
    this.id,
    required this.date,
    this.startTime,
    this.endTime,
    this.reason,
  });

  final String? id;
  final String date; // "YYYY-MM-DD"
  final String? startTime; // null khi nghỉ cả ngày
  final String? endTime; // null khi nghỉ cả ngày
  final String? reason;

  bool get isFullDay => startTime == null && endTime == null;

  String? get startHm => startTime != null && startTime!.length >= 5
      ? startTime!.substring(0, 5)
      : startTime;

  String? get endHm => endTime != null && endTime!.length >= 5
      ? endTime!.substring(0, 5)
      : endTime;

  factory AvailabilityExceptionDto.fromJson(Map<String, dynamic> json) {
    final startTime = _optionalLocalTime(json, 'startTime');
    final endTime = _optionalLocalTime(json, 'endTime');
    if ((startTime == null) != (endTime == null)) {
      throw const FormatException(
        'AvailabilityException requires both startTime and endTime, or neither',
      );
    }
    return AvailabilityExceptionDto(
      id: _optionalString(json, 'id'),
      date: _requireLocalDate(json, 'date'),
      startTime: startTime,
      endTime: endTime,
      reason: _optionalString(json, 'reason'),
    );
  }

  Map<String, dynamic> toJson() => {
    if (id != null) 'id': id,
    'date': date,
    'startTime': startTime,
    'endTime': endTime,
    if (reason != null) 'reason': reason,
  };

  @override
  bool operator ==(Object other) =>
      identical(this, other) ||
      other is AvailabilityExceptionDto &&
          id == other.id &&
          date == other.date &&
          startHm == other.startHm &&
          endHm == other.endHm &&
          reason == other.reason;

  @override
  int get hashCode => Object.hash(id, date, startHm, endHm, reason);
}

/// Body gửi `POST /api/v1/teachers/{id}/availability/exceptions`.
class AvailabilityExceptionRequest {
  const AvailabilityExceptionRequest({
    required this.date,
    this.startTime,
    this.endTime,
    this.reason,
  });

  final String date; // "YYYY-MM-DD"
  final String? startTime;
  final String? endTime;
  final String? reason;

  Map<String, dynamic> toJson() => {
    'date': date,
    'startTime': startTime,
    'endTime': endTime,
    if (reason != null && reason!.isNotEmpty) 'reason': reason,
  };
}

/// Buổi `BOOKED` bị trùng trích từ `details['sessions']` khi gặp `409 EXCEPTION_OVERLAPS_SESSIONS`
/// (`AvailabilityService.java` & `OverlappingSession` ở `AvailabilityEditor.tsx`).
class OverlappingSessionDto {
  const OverlappingSessionDto({
    required this.id,
    required this.studentId,
    required this.startsAt,
    required this.endsAt,
  });

  final String id;
  final String studentId;
  final DateTime startsAt;
  final DateTime endsAt;

  factory OverlappingSessionDto.fromJson(Map<String, dynamic> json) {
    return OverlappingSessionDto(
      id: _requireNonEmptyString(json, 'id'),
      studentId: _requireNonEmptyString(json, 'studentId'),
      startsAt: _requireUtcDateTime(json, 'startsAt'),
      endsAt: _requireUtcDateTime(json, 'endsAt'),
    );
  }

  /// Trích xuất danh sách buổi trùng từ `ApiError.details` (trả rỗng nếu không có `sessions`).
  static List<OverlappingSessionDto> listFromDetails(
    Map<String, dynamic> details,
  ) {
    final raw = details['sessions'];
    if (raw is! List<dynamic>) return const [];
    return raw.map((item) {
      if (item is Map<String, dynamic>) {
        return OverlappingSessionDto.fromJson(item);
      }
      throw FormatException(
        'Expected JSON object in details["sessions"], got ${item.runtimeType}',
      );
    }).toList();
  }

  Map<String, dynamic> toJson() => {
    'id': id,
    'studentId': studentId,
    'startsAt': startsAt.toUtc().toIso8601String(),
    'endsAt': endsAt.toUtc().toIso8601String(),
  };

  @override
  bool operator ==(Object other) =>
      identical(this, other) ||
      other is OverlappingSessionDto &&
          id == other.id &&
          studentId == other.studentId &&
          startsAt == other.startsAt &&
          endsAt == other.endsAt;

  @override
  int get hashCode => Object.hash(id, studentId, startsAt, endsAt);
}

String _requireNonEmptyString(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value is String && value.isNotEmpty) return value;
  throw FormatException(
    'Expected non-empty String for "$key", got ${value.runtimeType}',
  );
}

String? _optionalString(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value == null) return null;
  if (value is String) return value;
  throw FormatException(
    'Expected String? for "$key", got ${value.runtimeType}',
  );
}

String _requireLocalDate(Map<String, dynamic> json, String key) {
  final raw = _requireNonEmptyString(json, key);
  if (_localDateRegex.hasMatch(raw)) return raw;
  throw FormatException('Expected YYYY-MM-DD for "$key", got "$raw"');
}

String _requireLocalTime(Map<String, dynamic> json, String key) {
  final raw = _requireNonEmptyString(json, key);
  if (_localTimeRegex.hasMatch(raw)) return raw;
  throw FormatException('Expected HH:mm or HH:mm:ss for "$key", got "$raw"');
}

String? _optionalLocalTime(Map<String, dynamic> json, String key) {
  final raw = _optionalString(json, key);
  if (raw == null || raw.isEmpty) return null;
  if (_localTimeRegex.hasMatch(raw)) return raw;
  throw FormatException('Expected HH:mm or HH:mm:ss for "$key", got "$raw"');
}

DateTime _requireUtcDateTime(Map<String, dynamic> json, String key) {
  final raw = _requireNonEmptyString(json, key);
  final parsed = DateTime.tryParse(raw);
  if (parsed != null) return parsed.toUtc();
  throw FormatException('Invalid ISO-8601 timestamp for "$key": "$raw"');
}
