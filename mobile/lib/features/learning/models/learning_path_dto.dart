/// Lộ trình học cá nhân hóa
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
  final double completionPercent;
  final int? version;
  final String? source; // 'TEACHER' | 'PLACEMENT'
  final String? sourceSubmittedAt;
  final String? approvedAt;
  final String? approvedBy;
  final String? archivedAt;

  factory LearningPathDto.fromJson(Map<String, dynamic> json) {
    return LearningPathDto(
      id: json['id'] as String? ?? '',
      studentId: json['studentId'] as String? ?? '',
      title: json['title'] as String? ?? '',
      status: json['status'] as String? ?? 'ACTIVE',
      milestones: (json['milestones'] as List<dynamic>?)
              ?.map((e) => MilestoneItem.fromJson(e as Map<String, dynamic>))
              .toList() ??
          [],
      completionPercent: (json['completionPercent'] as num?)?.toDouble() ?? 0.0,
      version: json['version'] as int?,
      source: json['source'] as String?,
      sourceSubmittedAt: json['sourceSubmittedAt'] as String?,
      approvedAt: json['approvedAt'] as String?,
      approvedBy: json['approvedBy'] as String?,
      archivedAt: json['archivedAt'] as String?,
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
        if (sourceSubmittedAt != null) 'sourceSubmittedAt': sourceSubmittedAt,
        if (approvedAt != null) 'approvedAt': approvedAt,
        if (approvedBy != null) 'approvedBy': approvedBy,
        if (archivedAt != null) 'archivedAt': archivedAt,
      };
}

class MilestoneItem {
  const MilestoneItem({
    required this.id,
    required this.position,
    required this.title,
    this.targetDate,
    required this.topics,
  });

  final String id;
  final int position;
  final String title;
  final String? targetDate;
  final List<TopicItem> topics;

  factory MilestoneItem.fromJson(Map<String, dynamic> json) {
    return MilestoneItem(
      id: json['id'] as String? ?? '',
      position: json['position'] as int? ?? 0,
      title: json['title'] as String? ?? '',
      targetDate: json['targetDate'] as String?,
      topics: (json['topics'] as List<dynamic>?)
              ?.map((e) => TopicItem.fromJson(e as Map<String, dynamic>))
              .toList() ??
          [],
    );
  }

  Map<String, dynamic> toJson() => {
        'id': id,
        'position': position,
        'title': title,
        if (targetDate != null) 'targetDate': targetDate,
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
      id: json['id'] as String? ?? '',
      position: json['position'] as int? ?? 0,
      title: json['title'] as String? ?? '',
      objective: json['objective'] as String?,
      status: json['status'] as String? ?? 'PLANNED',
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
