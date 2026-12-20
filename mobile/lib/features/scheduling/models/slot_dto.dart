class SlotDto {
  const SlotDto({
    required this.startsAt,
    required this.endsAt,
  });

  final DateTime startsAt;
  final DateTime endsAt;

  int get durationMinutes =>
      ((endsAt.millisecondsSinceEpoch - startsAt.millisecondsSinceEpoch) /
              60000)
          .round();

  factory SlotDto.fromJson(Map<String, dynamic> json) {
    return SlotDto(
      startsAt: _requireUtcDateTime(json, 'startsAt'),
      endsAt: _requireUtcDateTime(json, 'endsAt'),
    );
  }

  Map<String, dynamic> toJson() => {
    'startsAt': startsAt.toUtc().toIso8601String(),
    'endsAt': endsAt.toUtc().toIso8601String(),
  };

  @override
  bool operator ==(Object other) =>
      identical(this, other) ||
      other is SlotDto &&
          startsAt == other.startsAt &&
          endsAt == other.endsAt;

  @override
  int get hashCode => Object.hash(startsAt, endsAt);
}

DateTime _requireUtcDateTime(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value is! String || value.isEmpty) {
    throw FormatException('Invalid or missing timestamp field "$key".');
  }
  final parsed = DateTime.tryParse(value);
  if (parsed == null) {
    throw FormatException('Invalid ISO-8601 timestamp for field "$key": "$value".');
  }
  return parsed.toUtc();
}
