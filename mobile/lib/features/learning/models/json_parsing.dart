/// Shared fail-closed JSON parsing helpers for learning DTOs.
///
/// Throws [FormatException] when required fields are missing or have unexpected
/// types, preventing silent schema-drift fallbacks.
library;

String requireString(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value is String) return value;
  throw FormatException('Expected String for "$key", got ${value.runtimeType}');
}

String? optionalString(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value == null) return null;
  if (value is String) return value;
  throw FormatException(
    'Expected String? for "$key", got ${value.runtimeType}',
  );
}

bool requireBool(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value is bool) return value;
  throw FormatException('Expected bool for "$key", got ${value.runtimeType}');
}

bool? optionalBool(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value == null) return null;
  if (value is bool) return value;
  throw FormatException('Expected bool? for "$key", got ${value.runtimeType}');
}

int requireInt(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value is int) return value;
  throw FormatException('Expected int for "$key", got ${value.runtimeType}');
}

int? optionalInt(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value == null) return null;
  if (value is int) return value;
  throw FormatException('Expected int? for "$key", got ${value.runtimeType}');
}

double? optionalDouble(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value == null) return null;
  if (value is num) return value.toDouble();
  throw FormatException('Expected num? for "$key", got ${value.runtimeType}');
}

DateTime requireUtcDateTime(Map<String, dynamic> json, String key) {
  final raw = requireString(json, key);
  try {
    return DateTime.parse(raw).toUtc();
  } on FormatException {
    throw FormatException('Invalid ISO-8601 timestamp for "$key": "$raw"');
  }
}

DateTime? optionalUtcDateTime(Map<String, dynamic> json, String key) {
  final raw = optionalString(json, key);
  if (raw == null) return null;
  try {
    return DateTime.parse(raw).toUtc();
  } on FormatException {
    throw FormatException('Invalid ISO-8601 timestamp for "$key": "$raw"');
  }
}

List<dynamic> requireList(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value is List<dynamic>) return value;
  throw FormatException('Expected List for "$key", got ${value.runtimeType}');
}

List<dynamic>? optionalList(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value == null) return null;
  if (value is List<dynamic>) return value;
  throw FormatException('Expected List? for "$key", got ${value.runtimeType}');
}

List<String> requireStringList(Map<String, dynamic> json, String key) {
  final list = requireList(json, key);
  return list.map((item) {
    if (item is String) return item;
    throw FormatException(
      'Expected String element in "$key", got ${item.runtimeType}',
    );
  }).toList();
}

Map<String, dynamic> requireMap(dynamic value, String context) {
  if (value is Map<String, dynamic>) return value;
  throw FormatException(
    'Expected JSON object for "$context", got ${value.runtimeType}',
  );
}

Map<String, dynamic>? optionalMap(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value == null) return null;
  if (value is Map<String, dynamic>) return value;
  throw FormatException(
    'Expected JSON object? for "$key", got ${value.runtimeType}',
  );
}
