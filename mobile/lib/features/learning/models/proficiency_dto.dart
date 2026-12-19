/// Trình độ CEFR hiện tại và lịch sử đánh giá
class ProficiencyDto {
  const ProficiencyDto({
    this.current,
    required this.history,
    required this.needsConsulting,
  });

  final AssessmentItem? current;
  final List<AssessmentItem> history;
  final bool needsConsulting;

  factory ProficiencyDto.fromJson(Map<String, dynamic> json) {
    return ProficiencyDto(
      current: json['current'] != null
          ? AssessmentItem.fromJson(json['current'] as Map<String, dynamic>)
          : null,
      history: (json['history'] as List<dynamic>?)
              ?.map((e) => AssessmentItem.fromJson(e as Map<String, dynamic>))
              .toList() ??
          [],
      needsConsulting: json['needsConsulting'] as bool? ?? false,
    );
  }

  Map<String, dynamic> toJson() => {
        if (current != null) 'current': current!.toJson(),
        'history': history.map((e) => e.toJson()).toList(),
        'needsConsulting': needsConsulting,
      };
}

class AssessmentItem {
  const AssessmentItem({
    required this.id,
    required this.studentId,
    required this.assessedBy,
    required this.assessedAt,
    required this.type,
    required this.listening,
    required this.speaking,
    required this.reading,
    required this.writing,
    required this.grammarVocab,
    this.notes,
  });

  final String id;
  final String studentId;
  final String assessedBy;
  final String assessedAt;
  final String type; // 'PLACEMENT' | 'PERIODIC'
  final String listening; // CEFR Level: 'A1', 'A2', 'B1', 'B2', 'C1', 'C2'
  final String speaking;
  final String reading;
  final String writing;
  final String grammarVocab;
  final String? notes;

  factory AssessmentItem.fromJson(Map<String, dynamic> json) {
    return AssessmentItem(
      id: json['id'] as String? ?? '',
      studentId: json['studentId'] as String? ?? '',
      assessedBy: json['assessedBy'] as String? ?? '',
      assessedAt: json['assessedAt'] as String? ?? '',
      type: json['type'] as String? ?? 'PERIODIC',
      listening: json['listening'] as String? ?? 'A1',
      speaking: json['speaking'] as String? ?? 'A1',
      reading: json['reading'] as String? ?? 'A1',
      writing: json['writing'] as String? ?? 'A1',
      grammarVocab: json['grammarVocab'] as String? ?? 'A1',
      notes: json['notes'] as String?,
    );
  }

  Map<String, dynamic> toJson() => {
        'id': id,
        'studentId': studentId,
        'assessedBy': assessedBy,
        'assessedAt': assessedAt,
        'type': type,
        'listening': listening,
        'speaking': speaking,
        'reading': reading,
        'writing': writing,
        'grammarVocab': grammarVocab,
        if (notes != null) 'notes': notes,
      };
}
