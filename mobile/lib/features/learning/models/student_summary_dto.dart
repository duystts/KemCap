import 'json_parsing.dart';

/// Thông tin học viên tóm tắt (khớp ProfileController.StudentListItem)
class StudentSummaryDto {
  const StudentSummaryDto({
    required this.id,
    required this.fullName,
    required this.email,
    required this.status,
    this.selfReportedLevel,
    required this.teacherIds,
    required this.needsConsulting,
  });

  final String id;
  final String fullName;
  final String email;
  final String status; // 'ACTIVE' | 'INACTIVE' | 'AWAITING_GUARDIAN_CONSENT'
  final String? selfReportedLevel; // CEFR Level: 'A1'..'C2'
  final List<String> teacherIds;
  final bool needsConsulting;

  factory StudentSummaryDto.fromJson(Map<String, dynamic> json) {
    return StudentSummaryDto(
      id: requireString(json, 'id'),
      fullName: requireString(json, 'fullName'),
      email: requireString(json, 'email'),
      status: requireString(json, 'status'),
      selfReportedLevel: optionalString(json, 'selfReportedLevel'),
      teacherIds: requireStringList(json, 'teacherIds'),
      needsConsulting: requireBool(json, 'needsConsulting'),
    );
  }

  Map<String, dynamic> toJson() => {
        'id': id,
        'fullName': fullName,
        'email': email,
        'status': status,
        if (selfReportedLevel != null) 'selfReportedLevel': selfReportedLevel,
        'teacherIds': teacherIds,
        'needsConsulting': needsConsulting,
      };
}
