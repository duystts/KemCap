/// Thông tin học viên tóm tắt (dùng trong danh sách)
class StudentSummaryDto {
  const StudentSummaryDto({
    required this.id,
    required this.fullName,
    required this.email,
    this.phone,
    required this.status,
    this.currentLevel,
    required this.needsConsulting,
  });

  final String id;
  final String fullName;
  final String email;
  final String? phone;
  final String status; // 'ACTIVE' | 'INACTIVE' | 'AWAITING_GUARDIAN_CONSENT'
  final String? currentLevel; // CEFR Level
  final bool needsConsulting;

  factory StudentSummaryDto.fromJson(Map<String, dynamic> json) {
    return StudentSummaryDto(
      id: json['id'] as String? ?? '',
      fullName: json['fullName'] as String? ?? '',
      email: json['email'] as String? ?? '',
      phone: json['phone'] as String?,
      status: json['status'] as String? ?? 'ACTIVE',
      currentLevel: json['currentLevel'] as String?,
      needsConsulting: json['needsConsulting'] as bool? ?? false,
    );
  }

  Map<String, dynamic> toJson() => {
        'id': id,
        'fullName': fullName,
        'email': email,
        if (phone != null) 'phone': phone,
        'status': status,
        if (currentLevel != null) 'currentLevel': currentLevel,
        'needsConsulting': needsConsulting,
      };
}
