/// Vai trò backend (`ADMIN | TEACHER | STUDENT`).
/// Học viên tiềm năng được phân biệt qua `GET /me/student-status` ([StudentStatus]).
enum UserRole {
  admin,
  teacher,
  student,
  unknown;

  static UserRole fromApi(String? raw) {
    switch (raw?.toUpperCase()) {
      case 'ADMIN':
        return UserRole.admin;
      case 'TEACHER':
        return UserRole.teacher;
      case 'STUDENT':
        return UserRole.student;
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
      case UserRole.unknown:
        return 'Không xác định';
    }
  }
}

/// Trạng thái học viên từ `GET /api/v1/me/student-status`.
class StudentStatus {
  const StudentStatus({
    required this.prospect,
    this.pendingSelfEnrollmentId,
    this.pendingPackageName,
  });

  /// Chưa có ghi danh nào từng được kích hoạt (002 R-01).
  final bool prospect;
  final String? pendingSelfEnrollmentId;
  final String? pendingPackageName;

  factory StudentStatus.fromJson(Map<String, dynamic> json) {
    return StudentStatus(
      prospect: json['prospect'] as bool? ?? false,
      pendingSelfEnrollmentId: json['pendingSelfEnrollmentId'] as String?,
      pendingPackageName: json['pendingPackageName'] as String?,
    );
  }

  Map<String, dynamic> toJson() => {
    'prospect': prospect,
    'pendingSelfEnrollmentId': pendingSelfEnrollmentId,
    'pendingPackageName': pendingPackageName,
  };
}

class UserSummary {
  const UserSummary({
    required this.id,
    required this.email,
    required this.fullName,
    required this.role,
    required this.timezone,
    this.phone,
    this.status,
    this.consentRequired = false,
    this.currentPolicyVersion,
  });

  final String id;
  final String email;
  final String fullName;
  final UserRole role;
  final String timezone;
  final String? phone;
  final String? status;
  final bool consentRequired;
  final String? currentPolicyVersion;

  UserSummary copyWith({
    String? id,
    String? email,
    String? fullName,
    UserRole? role,
    String? timezone,
    String? phone,
    String? status,
    bool? consentRequired,
    String? currentPolicyVersion,
  }) {
    return UserSummary(
      id: id ?? this.id,
      email: email ?? this.email,
      fullName: fullName ?? this.fullName,
      role: role ?? this.role,
      timezone: timezone ?? this.timezone,
      phone: phone ?? this.phone,
      status: status ?? this.status,
      consentRequired: consentRequired ?? this.consentRequired,
      currentPolicyVersion: currentPolicyVersion ?? this.currentPolicyVersion,
    );
  }

  factory UserSummary.fromJson(Map<String, dynamic> json) {
    return UserSummary(
      id: json['id'] as String? ?? '',
      email: json['email'] as String? ?? '',
      fullName: json['fullName'] as String? ?? '',
      role: UserRole.fromApi(json['role'] as String?),
      timezone: json['timezone'] as String? ?? 'Asia/Ho_Chi_Minh',
      phone: json['phone'] as String?,
      status: json['status'] as String?,
      consentRequired: json['consentRequired'] as bool? ?? false,
      currentPolicyVersion: json['currentPolicyVersion'] as String?,
    );
  }

  Map<String, dynamic> toJson() => {
    'id': id,
    'email': email,
    'fullName': fullName,
    'role': role.toApi(),
    'timezone': timezone,
    'phone': phone,
    'status': status,
    'consentRequired': consentRequired,
    'currentPolicyVersion': currentPolicyVersion,
  };
}
