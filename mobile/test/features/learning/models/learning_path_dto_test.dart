import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/features/learning/models/learning_path_dto.dart';

void main() {
  group('LearningPathDto', () {
    test('Parse JSON đầy đủ khớp Backend PathDto & MilestoneDto', () {
      final json = {
        'id': 'path123',
        'studentId': 'student456',
        'title': 'Lộ trình IELTS 6.5',
        'status': 'ACTIVE',
        'completionPercent': 35,
        'version': 2,
        'source': 'PLACEMENT',
        'sourceSubmittedAt': '2026-12-01T08:00:00Z',
        'approvedAt': '2026-12-02T10:15:00Z',
        'approvedBy': 'teacher1',
        'milestones': [
          {
            'id': 'ms1',
            'position': 1,
            'title': 'Chặng 1',
            'targetDate': '2026-12-31',
            'status': 'IN_PROGRESS',
            'topics': [
              {
                'id': 'topic1',
                'position': 1,
                'title': 'Present Simple',
                'objective': 'Hiểu và sử dụng thành thạo',
                'status': 'DONE',
              },
              {
                'id': 'topic2',
                'position': 2,
                'title': 'Present Continuous',
                'status': 'PLANNED',
              },
            ],
          },
        ],
      };

      final dto = LearningPathDto.fromJson(json);

      expect(dto.id, 'path123');
      expect(dto.completionPercent, 35);
      expect(dto.version, 2);
      expect(dto.source, 'PLACEMENT');
      expect(dto.sourceSubmittedAt, DateTime.utc(2026, 12, 1, 8, 0, 0));
      expect(dto.approvedAt, DateTime.utc(2026, 12, 2, 10, 15, 0));
      expect(dto.archivedAt, isNull);
      expect(dto.milestones.length, 1);
      expect(dto.milestones.first.status, 'IN_PROGRESS');
      expect(dto.milestones.first.targetDate, '2026-12-31');
      expect(dto.milestones.first.topics.length, 2);
      expect(dto.milestones.first.topics[1].objective, isNull);
    });

    test('Parse JSON thiếu fields optional thành công', () {
      final json = {
        'id': 'path123',
        'studentId': 'student456',
        'title': 'Lộ trình cơ bản',
        'status': 'ARCHIVED',
        'completionPercent': 100,
        'archivedAt': '2026-12-20T00:00:00Z',
        'milestones': <dynamic>[],
      };

      final dto = LearningPathDto.fromJson(json);

      expect(dto.version, isNull);
      expect(dto.source, isNull);
      expect(dto.archivedAt, DateTime.utc(2026, 12, 20, 0, 0, 0));
      expect(dto.milestones, isEmpty);
    });

    test('Fail-closed khi MilestoneItem thiếu status', () {
      expect(
        () => MilestoneItem.fromJson({
          'id': 'ms1',
          'position': 1,
          'title': 'Chặng 1',
          'topics': <dynamic>[],
        }),
        throwsFormatException,
      );
    });

    test('toJson() giữ LocalDate và xuất UTC ISO-8601', () {
      final dto = LearningPathDto(
        id: 'path123',
        studentId: 'student456',
        title: 'Test Path',
        status: 'ACTIVE',
        milestones: const [
          MilestoneItem(
            id: 'ms1',
            position: 1,
            title: 'M1',
            targetDate: '2026-12-31',
            status: 'PLANNED',
            topics: [],
          ),
        ],
        completionPercent: 50,
        approvedAt: DateTime.utc(2026, 12, 5, 12, 0, 0),
      );

      final json = dto.toJson();

      expect(json['completionPercent'], 50);
      expect(json['approvedAt'], '2026-12-05T12:00:00.000Z');
      expect((json['milestones'] as List).first['status'], 'PLANNED');
      expect((json['milestones'] as List).first['targetDate'], '2026-12-31');
    });
  });
}
