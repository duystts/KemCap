import 'json_parsing.dart';

/// Lộ trình học cá nhân hóa (khớp LearningPathController.PathDto)
class LearningPathDto {
  const LearningPathDto({
    required this.id,
    required this.studentId,
    required this.title,
    required this.status,
    required this.milestones,
    required this.completionPercent,
    this.version,
    this.source,
    this.sourceSubmittedAt,
    this.approvedAt,
    this.approvedBy,
    this.archivedAt,
  });

  final String id;
  final String studentId;
  final String title;
  final String status; // 'ACTIVE' | 'ARCHIVED'
  final List<MilestoneItem> milestones;
  final int completionPercent;
  final int? version;
  final String? source; // 'TEACHER' | 'PLACEMENT'
  final DateTime? sourceSubmittedAt;
  final DateTime? approvedAt;
  final String? approvedBy;
  final DateTime? archivedAt;

  factory LearningPathDto.fromJson(Map<String, dynamic> json) {
    return LearningPathDto(
      id: requireString(json, 'id'),
      studentId: requireString(json, 'studentId'),
      title: requireString(json, 'title'),
      status: requireString(json, 'status'),
      milestones: requireList(json, 'milestones')
          .map((e) => MilestoneItem.fromJson(requireMap(e, 'milestones[]')))
          .toList(),
      completionPercent: requireInt(json, 'completionPercent'),
      version: optionalInt(json, 'version'),
      source: optionalString(json, 'source'),
      sourceSubmittedAt: optionalUtcDateTime(json, 'sourceSubmittedAt'),
      approvedAt: optionalUtcDateTime(json, 'approvedAt'),
      approvedBy: optionalString(json, 'approvedBy'),
      archivedAt: optionalUtcDateTime(json, 'archivedAt'),
    );
  }

  Map<String, dynamic> toJson() => {
        'id': id,
        'studentId': studentId,
        'title': title,
        'status': status,
        'milestones': milestones.map((e) => e.toJson()).toList(),
        'completionPercent': completionPercent,
        if (version != null) 'version': version,
        if (source != null) 'source': source,
        if (sourceSubmittedAt != null)
          'sourceSubmittedAt': sourceSubmittedAt!.toUtc().toIso8601String(),
        if (approvedAt != null)
          'approvedAt': approvedAt!.toUtc().toIso8601String(),
        if (approvedBy != null) 'approvedBy': approvedBy,
        if (archivedAt != null)
          'archivedAt': archivedAt!.toUtc().toIso8601String(),
      };
}

class MilestoneItem {
  const MilestoneItem({
    required this.id,
    required this.position,
    required this.title,
    this.targetDate,
    required this.status,
    required this.topics,
  });

  final String id;
  final int position;
  final String title;
  final String? targetDate; // LocalDate: YYYY-MM-DD
  final String status; // 'PLANNED' | 'IN_PROGRESS' | 'DONE'
  final List<TopicItem> topics;

  factory MilestoneItem.fromJson(Map<String, dynamic> json) {
    return MilestoneItem(
      id: requireString(json, 'id'),
      position: requireInt(json, 'position'),
      title: requireString(json, 'title'),
      targetDate: optionalString(json, 'targetDate'),
      status: requireString(json, 'status'),
      topics: requireList(json, 'topics')
          .map((e) => TopicItem.fromJson(requireMap(e, 'topics[]')))
          .toList(),
    );
  }

  Map<String, dynamic> toJson() => {
        'id': id,
        'position': position,
        'title': title,
        if (targetDate != null) 'targetDate': targetDate,
        'status': status,
        'topics': topics.map((e) => e.toJson()).toList(),
      };
}

class TopicItem {
  const TopicItem({
    required this.id,
    required this.position,
    required this.title,
    this.objective,
    required this.status,
  });

  final String id;
  final int position;
  final String title;
  final String? objective;
  final String status; // 'PLANNED' | 'DONE'

  factory TopicItem.fromJson(Map<String, dynamic> json) {
    return TopicItem(
      id: requireString(json, 'id'),
      position: requireInt(json, 'position'),
      title: requireString(json, 'title'),
      objective: optionalString(json, 'objective'),
      status: requireString(json, 'status'),
    );
  }

  Map<String, dynamic> toJson() => {
        'id': id,
        'position': position,
        'title': title,
        if (objective != null) 'objective': objective,
        'status': status,
      };
}
