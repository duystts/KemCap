/// Phiếu đánh giá buổi học - LƯU Ý: có trường teacherAssigned quan trọng
class SessionReportDto {
  const SessionReportDto({
    required this.id,
    required this.sessionId,
    required this.teacherId,
    required this.studentId,
    required this.status,
    required this.sessionEndsAt,
    required this.dueAt,
    required this.overdue,
    this.onTime,
    required this.taughtTopicIds,
    this.scores,
    this.comment,
    this.submittedAt,
    required this.teacherAssigned,
    this.closeReason,
    this.closedAt,
  });

  final String id;
  final String sessionId;
  final String teacherId;
  final String studentId;
  final String status; // 'PENDING' | 'SUBMITTED' | 'CLOSED'
  final String sessionEndsAt;
  final String dueAt;
  final bool overdue;
  final bool? onTime;
  final List<String> taughtTopicIds;
  final ReportScores? scores;
  final String? comment;
  final String? submittedAt;
  
  /// **QUAN TRỌNG**: Nếu false, giáo viên không còn phụ trách học viên
  /// → UI phải ẩn/không gửi taughtTopicIds và completedTopicIds
  final bool teacherAssigned;
  
  final String? closeReason;
  final String? closedAt;

  factory SessionReportDto.fromJson(Map<String, dynamic> json) {
    return SessionReportDto(
      id: json['id'] as String? ?? '',
      sessionId: json['sessionId'] as String? ?? '',
      teacherId: json['teacherId'] as String? ?? '',
      studentId: json['studentId'] as String? ?? '',
      status: json['status'] as String? ?? 'PENDING',
      sessionEndsAt: json['sessionEndsAt'] as String? ?? '',
      dueAt: json['dueAt'] as String? ?? '',
      overdue: json['overdue'] as bool? ?? false,
      onTime: json['onTime'] as bool?,
      taughtTopicIds:
          (json['taughtTopicIds'] as List<dynamic>?)?.cast<String>() ?? [],
      scores: json['scores'] != null
          ? ReportScores.fromJson(json['scores'] as Map<String, dynamic>)
          : null,
      comment: json['comment'] as String?,
      submittedAt: json['submittedAt'] as String?,
      teacherAssigned: json['teacherAssigned'] as bool? ?? true,
      closeReason: json['closeReason'] as String?,
      closedAt: json['closedAt'] as String?,
    );
  }

  Map<String, dynamic> toJson() => {
        'id': id,
        'sessionId': sessionId,
        'teacherId': teacherId,
        'studentId': studentId,
        'status': status,
        'sessionEndsAt': sessionEndsAt,
        'dueAt': dueAt,
        'overdue': overdue,
        if (onTime != null) 'onTime': onTime,
        'taughtTopicIds': taughtTopicIds,
        if (scores != null) 'scores': scores!.toJson(),
        if (comment != null) 'comment': comment,
        if (submittedAt != null) 'submittedAt': submittedAt,
        'teacherAssigned': teacherAssigned,
        if (closeReason != null) 'closeReason': closeReason,
        if (closedAt != null) 'closedAt': closedAt,
      };
}

class ReportScores {
  const ReportScores({
    this.listening,
    this.speaking,
    this.reading,
    this.writing,
    this.grammarVocab,
  });

  final double? listening;
  final double? speaking;
  final double? reading;
  final double? writing;
  final double? grammarVocab;

  factory ReportScores.fromJson(Map<String, dynamic> json) {
    return ReportScores(
      listening: (json['listening'] as num?)?.toDouble(),
      speaking: (json['speaking'] as num?)?.toDouble(),
      reading: (json['reading'] as num?)?.toDouble(),
      writing: (json['writing'] as num?)?.toDouble(),
      grammarVocab: (json['grammarVocab'] as num?)?.toDouble(),
    );
  }

  Map<String, dynamic> toJson() => {
        if (listening != null) 'listening': listening,
        if (speaking != null) 'speaking': speaking,
        if (reading != null) 'reading': reading,
        if (writing != null) 'writing': writing,
        if (grammarVocab != null) 'grammarVocab': grammarVocab,
      };
}
