class StudentStatusDto {
  const StudentStatusDto({
    required this.prospect,
    this.pendingSelfEnrollmentId,
    this.pendingPackageName,
  });

  final bool prospect;
  final String? pendingSelfEnrollmentId;
  final String? pendingPackageName;

  factory StudentStatusDto.fromJson(Map<String, dynamic> json) {
    final prospect = json['prospect'];
    if (prospect is! bool) {
      throw const FormatException('Invalid or missing bool field "prospect".');
    }
    return StudentStatusDto(
      prospect: prospect,
      pendingSelfEnrollmentId: _optionalString(json, 'pendingSelfEnrollmentId'),
      pendingPackageName: _optionalString(json, 'pendingPackageName'),
    );
  }

  Map<String, dynamic> toJson() => {
    'prospect': prospect,
    'pendingSelfEnrollmentId': pendingSelfEnrollmentId,
    'pendingPackageName': pendingPackageName,
  };

  @override
  bool operator ==(Object other) =>
      identical(this, other) ||
      other is StudentStatusDto &&
          prospect == other.prospect &&
          pendingSelfEnrollmentId == other.pendingSelfEnrollmentId &&
          pendingPackageName == other.pendingPackageName;

  @override
  int get hashCode =>
      Object.hash(prospect, pendingSelfEnrollmentId, pendingPackageName);
}

String? _optionalString(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value == null) return null;
  if (value is String) return value;
  throw FormatException('Expected string or null for field "$key".');
}
