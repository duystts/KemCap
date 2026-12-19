class CancelPreviewDto {
  const CancelPreviewDto({
    required this.willConsume,
    required this.cutoffAt,
  });

  final bool willConsume;
  final DateTime cutoffAt;

  factory CancelPreviewDto.fromJson(Map<String, dynamic> json) {
    final willConsume = json['willConsume'];
    if (willConsume is! bool) {
      throw const FormatException(
        'Invalid or missing bool field "willConsume".',
      );
    }
    return CancelPreviewDto(
      willConsume: willConsume,
      cutoffAt: _requireUtcDateTime(json, 'cutoffAt'),
    );
  }

  Map<String, dynamic> toJson() => {
    'willConsume': willConsume,
    'cutoffAt': cutoffAt.toUtc().toIso8601String(),
  };

  @override
  bool operator ==(Object other) =>
      identical(this, other) ||
      other is CancelPreviewDto &&
          willConsume == other.willConsume &&
          cutoffAt == other.cutoffAt;

  @override
  int get hashCode => Object.hash(willConsume, cutoffAt);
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
