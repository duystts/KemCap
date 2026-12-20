import 'package:flutter/foundation.dart';
import 'phone_validator.dart';

typedef TeacherProfile = TeacherProfileDto;
typedef MyTeacherDto = AssignedTeacherDto;

const int meetingUrlMaxLength = 500;

/// Kiểm tra link phòng họp ngoài khớp `TeacherProfilePage.tsx` (NFR-SEC-15):
/// rỗng để xóa; ngược lại bắt đầu bằng `https://`, có host hợp lệ, không chứa khoảng trắng, ≤ 500 ký tự.
String? meetingUrlError(String value) {
  final url = value.trim();
  if (url.isEmpty) return null;
  if (url.length > meetingUrlMaxLength) return 'Link tối đa 500 ký tự';
  if (!url.startsWith('https://')) return 'Link phải bắt đầu bằng https://';
  if (RegExp(r'\s').hasMatch(url)) return 'Link không hợp lệ';
  final uri = Uri.tryParse(url);
  if (uri == null || !uri.hasAuthority || uri.host.isEmpty) {
    return 'Link không hợp lệ';
  }
  return null;
}

/// Hồ sơ giảng dạy của giáo viên (`GET/PUT /teachers/{id}/profile`, `PUT /teachers/{id}/meeting-url`).
class TeacherProfileDto {
  TeacherProfileDto({
    required this.userId,
    this.bio,
    required List<String> specialties,
    this.certificates,
    this.meetingUrl,
  }) : specialties = List.unmodifiable(specialties);

  final String userId;
  final String? bio;
  final List<String> specialties;
  final String? certificates;
  final String? meetingUrl;

  factory TeacherProfileDto.fromJson(Map<String, dynamic> json) {
    return TeacherProfileDto(
      userId: _requireNonEmptyString(json, 'userId'),
      bio: _optionalString(json, 'bio'),
      specialties: _requireStringList(json, 'specialties'),
      certificates: _optionalString(json, 'certificates'),
      meetingUrl: _optionalString(json, 'meetingUrl'),
    );
  }

  Map<String, dynamic> toJson() => {
    'userId': userId,
    'bio': bio,
    'specialties': specialties,
    'certificates': certificates,
    'meetingUrl': meetingUrl,
  };

  @override
  bool operator ==(Object other) =>
      identical(this, other) ||
      other is TeacherProfileDto &&
          userId == other.userId &&
          bio == other.bio &&
          listEquals(specialties, other.specialties) &&
          certificates == other.certificates &&
          meetingUrl == other.meetingUrl;

  @override
  int get hashCode => Object.hash(
    userId,
    bio,
    Object.hashAll(specialties),
    certificates,
    meetingUrl,
  );
}

/// Body gửi `PUT /api/v1/teachers/{id}/profile`.
class UpdateTeacherProfileRequest {
  UpdateTeacherProfileRequest({
    this.bio,
    List<String>? specialties,
    this.certificates,
  }) : specialties = specialties == null
           ? null
           : List.unmodifiable(specialties);

  final String? bio;
  final List<String>? specialties;
  final String? certificates;

  Map<String, dynamic> toJson() => {
    if (bio != null) 'bio': bio,
    if (specialties != null) 'specialties': specialties,
    if (certificates != null) 'certificates': certificates,
  };
}

/// Tóm tắt giáo viên phụ trách hiện tại của học viên (`GET /api/v1/me/teacher` — `MyTeacherDto`).
class AssignedTeacherDto {
  AssignedTeacherDto({
    required this.teacherId,
    required this.fullName,
    this.bio,
    required List<String> specialties,
  }) : specialties = List.unmodifiable(specialties);

  final String teacherId;
  final String fullName;
  final String? bio;
  final List<String> specialties;

  factory AssignedTeacherDto.fromJson(Map<String, dynamic> json) {
    return AssignedTeacherDto(
      teacherId: _requireNonEmptyString(json, 'teacherId'),
      fullName: _requireNonEmptyString(json, 'fullName'),
      bio: _optionalString(json, 'bio'),
      specialties: _requireStringList(json, 'specialties'),
    );
  }

  Map<String, dynamic> toJson() => {
    'teacherId': teacherId,
    'fullName': fullName,
    'bio': bio,
    'specialties': specialties,
  };

  @override
  bool operator ==(Object other) =>
      identical(this, other) ||
      other is AssignedTeacherDto &&
          teacherId == other.teacherId &&
          fullName == other.fullName &&
          bio == other.bio &&
          listEquals(specialties, other.specialties);

  @override
  int get hashCode =>
      Object.hash(teacherId, fullName, bio, Object.hashAll(specialties));
}

/// Body gửi `PATCH /api/v1/me` (`MeController.UpdateMeRequest`), tự chuẩn hóa SĐT qua `normalizePhone`.
class UpdateMeRequest {
  const UpdateMeRequest({this.fullName, this.phone, this.timezone});

  final String? fullName;
  final String? phone;
  final String? timezone;

  Map<String, dynamic> toJson() => {
    if (fullName != null) 'fullName': fullName,
    if (phone != null) 'phone': normalizePhone(phone!),
    if (timezone != null) 'timezone': timezone,
  };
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

List<String> _requireStringList(Map<String, dynamic> json, String key) {
  final raw = json[key];
  if (raw is! List<dynamic>) {
    throw FormatException('Expected List for "$key", got ${raw.runtimeType}');
  }
  return raw.map((item) {
    if (item is String) return item;
    throw FormatException(
      'Expected String element in "$key", got ${item.runtimeType}',
    );
  }).toList();
}
