import 'json_parsing.dart';

/// Trình độ CEFR hiện tại, lịch sử đánh giá và kết quả test đầu vào sơ bộ
/// (khớp ProficiencyController.ProfileDto)
class ProficiencyDto {
  const ProficiencyDto({
    this.current,
    required this.history,
    required this.needsConsulting,
    this.preliminary,
  });

  final AssessmentItem? current;
  final List<AssessmentItem> history;
  final bool needsConsulting;
  final PreliminaryAssessmentDto? preliminary;

  factory ProficiencyDto.fromJson(Map<String, dynamic> json) {
    final currentJson = optionalMap(json, 'current');
    final preliminaryJson = optionalMap(json, 'preliminary');
    return ProficiencyDto(
      current:
          currentJson != null ? AssessmentItem.fromJson(currentJson) : null,
      history: requireList(json, 'history')
          .map((e) => AssessmentItem.fromJson(requireMap(e, 'history[]')))
          .toList(),
      needsConsulting: requireBool(json, 'needsConsulting'),
      preliminary: preliminaryJson != null
          ? PreliminaryAssessmentDto.fromJson(preliminaryJson)
          : null,
    );
  }

  Map<String, dynamic> toJson() => {
        if (current != null) 'current': current!.toJson(),
        'history': history.map((e) => e.toJson()).toList(),
        'needsConsulting': needsConsulting,
        if (preliminary != null) 'preliminary': preliminary!.toJson(),
      };
}

/// Đánh giá năng lực CEFR (khớp ProficiencyController.AssessmentDto)
class AssessmentItem {
  const AssessmentItem({
    required this.id,
    required this.type,
    required this.assessedBy,
    required this.assessedAt,
    required this.listening,
    required this.speaking,
    required this.reading,
    required this.writing,
    required this.grammarVocab,
    this.notes,
    required this.recordedAt,
  });

  final String id;
  final String type; // 'PLACEMENT' | 'PERIODIC'
  final String assessedBy;
  final String assessedAt; // LocalDate: YYYY-MM-DD
  final String listening; // CEFR Level: 'A1'..'C2'
  final String speaking;
  final String reading;
  final String writing;
  final String grammarVocab;
  final String? notes;
  final DateTime recordedAt;

  factory AssessmentItem.fromJson(Map<String, dynamic> json) {
    return AssessmentItem(
      id: requireString(json, 'id'),
      type: requireString(json, 'type'),
      assessedBy: requireString(json, 'assessedBy'),
      assessedAt: requireString(json, 'assessedAt'),
      listening: requireString(json, 'listening'),
      speaking: requireString(json, 'speaking'),
      reading: requireString(json, 'reading'),
      writing: requireString(json, 'writing'),
      grammarVocab: requireString(json, 'grammarVocab'),
      notes: optionalString(json, 'notes'),
      recordedAt: requireUtcDateTime(json, 'recordedAt'),
    );
  }

  Map<String, dynamic> toJson() => {
        'id': id,
        'type': type,
        'assessedBy': assessedBy,
        'assessedAt': assessedAt,
        'listening': listening,
        'speaking': speaking,
        'reading': reading,
        'writing': writing,
        'grammarVocab': grammarVocab,
        if (notes != null) 'notes': notes,
        'recordedAt': recordedAt.toUtc().toIso8601String(),
      };
}

/// Kết quả sơ bộ từ test đầu vào (khớp PreliminaryResults.Preliminary)
class PreliminaryAssessmentDto {
  const PreliminaryAssessmentDto({
    required this.attemptId,
    required this.submittedAt,
    required this.status,
    this.overallCefr,
    required this.skills,
    required this.weakTopics,
    this.vocabLevel,
  });

  final String attemptId;
  final DateTime submittedAt;
  final String status; // e.g. 'GRADED' | 'AWAITING_GRADING'
  final String? overallCefr;
  final List<PreliminarySkillLevel> skills;
  final List<PreliminaryWeakTopic> weakTopics;
  final String? vocabLevel;

  factory PreliminaryAssessmentDto.fromJson(Map<String, dynamic> json) {
    return PreliminaryAssessmentDto(
      attemptId: requireString(json, 'attemptId'),
      submittedAt: requireUtcDateTime(json, 'submittedAt'),
      status: requireString(json, 'status'),
      overallCefr: optionalString(json, 'overallCefr'),
      skills: requireList(json, 'skills')
          .map((e) => PreliminarySkillLevel.fromJson(requireMap(e, 'skills[]')))
          .toList(),
      weakTopics: requireList(json, 'weakTopics')
          .map(
            (e) =>
                PreliminaryWeakTopic.fromJson(requireMap(e, 'weakTopics[]')),
          )
          .toList(),
      vocabLevel: optionalString(json, 'vocabLevel'),
    );
  }

  Map<String, dynamic> toJson() => {
        'attemptId': attemptId,
        'submittedAt': submittedAt.toUtc().toIso8601String(),
        'status': status,
        if (overallCefr != null) 'overallCefr': overallCefr,
        'skills': skills.map((e) => e.toJson()).toList(),
        'weakTopics': weakTopics.map((e) => e.toJson()).toList(),
        if (vocabLevel != null) 'vocabLevel': vocabLevel,
      };
}

class PreliminarySkillLevel {
  const PreliminarySkillLevel({
    required this.skill,
    this.cefr,
    required this.pending,
  });

  final String skill;
  final String? cefr;
  final bool pending;

  factory PreliminarySkillLevel.fromJson(Map<String, dynamic> json) {
    return PreliminarySkillLevel(
      skill: requireString(json, 'skill'),
      cefr: optionalString(json, 'cefr'),
      pending: requireBool(json, 'pending'),
    );
  }

  Map<String, dynamic> toJson() => {
        'skill': skill,
        if (cefr != null) 'cefr': cefr,
        'pending': pending,
      };
}

class PreliminaryWeakTopic {
  const PreliminaryWeakTopic({
    required this.topicId,
    required this.name,
    required this.wrong,
    required this.total,
  });

  final String topicId;
  final String name;
  final int wrong;
  final int total;

  factory PreliminaryWeakTopic.fromJson(Map<String, dynamic> json) {
    return PreliminaryWeakTopic(
      topicId: requireString(json, 'topicId'),
      name: requireString(json, 'name'),
      wrong: requireInt(json, 'wrong'),
      total: requireInt(json, 'total'),
    );
  }

  Map<String, dynamic> toJson() => {
        'topicId': topicId,
        'name': name,
        'wrong': wrong,
        'total': total,
      };
}
