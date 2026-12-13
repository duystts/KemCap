enum UserRole {
  admin,
  teacher,
  student,
  prospect,
  unknown;

  static UserRole fromApi(String? raw) {
    switch (raw?.toUpperCase()) {
      case 'ADMIN':
        return UserRole.admin;
      case 'TEACHER':
        return UserRole.teacher;
      case 'STUDENT':
        return UserRole.student;
      case 'PROSPECT':
        return UserRole.prospect;
      default:
        return UserRole.unknown;
    }
  }

  String toApi() => name.toUpperCase();

  String get displayName {
    switch (this) {
      case UserRole.admin:
        return 'Giáo vụ';
      case UserRole.teacher:
        return 'Giáo viên';
      case UserRole.student:
        return 'Học viên';
      case UserRole.prospect:
        return 'Học viên tiềm năng';
      case UserRole.unknown:
        return 'Không xác định';
    }
  }
}

class UserSummary {
  const UserSummary({
    required this.id,
    required this.email,
    required this.fullName,
    required this.role,
    required this.timezone,
  });

  final String id;
  final String email;
  final String fullName;
  final UserRole role;
  final String timezone;

  factory UserSummary.fromJson(Map<String, dynamic> json) {
    return UserSummary(
      id: json['id'] as String? ?? '',
      email: json['email'] as String? ?? '',
      fullName: json['fullName'] as String? ?? '',
      role: UserRole.fromApi(json['role'] as String?),
      timezone: json['timezone'] as String? ?? 'Asia/Ho_Chi_Minh',
    );
  }

  Map<String, dynamic> toJson() => {
    'id': id,
    'email': email,
    'fullName': fullName,
    'role': role.toApi(),
    'timezone': timezone,
  };
}
