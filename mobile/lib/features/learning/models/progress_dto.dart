/// Tiến độ học tập (kỹ năng, lộ trình, phiếu đánh giá, bài test)
class ProgressDto {
  const ProgressDto({
    required this.skillSeries,
    this.pathCompletion,
    required this.recentReports,
    this.testResults,
  });

  final List<SkillPoint> skillSeries;
  final double? pathCompletion;
  final List<RecentReport> recentReports;
  final List<ProgressTestResultDto>? testResults;

  factory ProgressDto.fromJson(Map<String, dynamic> json) {
    return ProgressDto(
      skillSeries: (json['skillSeries'] as List<dynamic>?)
              ?.map((e) => SkillPoint.fromJson(e as Map<String, dynamic>))
              .toList() ??
          [],
      pathCompletion: (json['pathCompletion'] as num?)?.toDouble(),
      recentReports: (json['recentReports'] as List<dynamic>?)
              ?.map((e) => RecentReport.fromJson(e as Map<String, dynamic>))
              .toList() ??
          [],
      testResults: (json['testResults'] as List<dynamic>?)
          ?.map((e) => ProgressTestResultDto.fromJson(e as Map<String, dynamic>))
          .toList(),
    );
  }

  Map<String, dynamic> toJson() => {
        'skillSeries': skillSeries.map((e) => e.toJson()).toList(),
        if (pathCompletion != null) 'pathCompletion': pathCompletion,
        'recentReports': recentReports.map((e) => e.toJson()).toList(),
        if (testResults != null) 'testResults': testResults!.map((e) => e.toJson()).toList(),
      };
}

class SkillPoint {
  const SkillPoint({
    required this.sessionId,
    required this.date,
    this.listening,
    this.speaking,
    this.reading,
    this.writing,
    this.grammarVocab,
  });

  final String sessionId;
  final String date; // YYYY-MM-DD
  final double? listening;
  final double? speaking;
  final double? reading;
  final double? writing;
  final double? grammarVocab;

  factory SkillPoint.fromJson(Map<String, dynamic> json) {
    return SkillPoint(
      sessionId: json['sessionId'] as String? ?? '',
      date: json['date'] as String? ?? '',
      listening: (json['listening'] as num?)?.toDouble(),
      speaking: (json['speaking'] as num?)?.toDouble(),
      reading: (json['reading'] as num?)?.toDouble(),
      writing: (json['writing'] as num?)?.toDouble(),
      grammarVocab: (json['grammarVocab'] as num?)?.toDouble(),
    );
  }

  Map<String, dynamic> toJson() => {
        'sessionId': sessionId,
        'date': date,
        if (listening != null) 'listening': listening,
        if (speaking != null) 'speaking': speaking,
        if (reading != null) 'reading': reading,
        if (writing != null) 'writing': writing,
        if (grammarVocab != null) 'grammarVocab': grammarVocab,
      };
}

class RecentReport {
  const RecentReport({
    required this.sessionId,
    required this.sessionEndsAt,
    required this.submittedAt,
    this.comment,
  });

  final String sessionId;
  final String sessionEndsAt;
  final String submittedAt;
  final String? comment;

  factory RecentReport.fromJson(Map<String, dynamic> json) {
    return RecentReport(
      sessionId: json['sessionId'] as String? ?? '',
      sessionEndsAt: json['sessionEndsAt'] as String? ?? '',
      submittedAt: json['submittedAt'] as String? ?? '',
      comment: json['comment'] as String?,
    );
  }

  Map<String, dynamic> toJson() => {
        'sessionId': sessionId,
        'sessionEndsAt': sessionEndsAt,
        'submittedAt': submittedAt,
        if (comment != null) 'comment': comment,
      };
}

class ProgressTestResultDto {
  const ProgressTestResultDto({
    required this.assignmentId,
    required this.title,
    required this.submittedAt,
    this.score10,
    required this.late,
  });

  final String assignmentId;
  final String title;
  final String submittedAt;
  final double? score10;
  final bool late;

  factory ProgressTestResultDto.fromJson(Map<String, dynamic> json) {
    return ProgressTestResultDto(
      assignmentId: json['assignmentId'] as String? ?? '',
      title: json['title'] as String? ?? '',
      submittedAt: json['submittedAt'] as String? ?? '',
      score10: (json['score10'] as num?)?.toDouble(),
      late: json['late'] as bool? ?? false,
    );
  }

  Map<String, dynamic> toJson() => {
        'assignmentId': assignmentId,
        'title': title,
        'submittedAt': submittedAt,
        if (score10 != null) 'score10': score10,
        'late': late,
      };
}
