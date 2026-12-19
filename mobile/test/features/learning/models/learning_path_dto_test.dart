import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/features/learning/models/learning_path_dto.dart';

void main() {
  group('LearningPathDto', () {
    test('Parse JSON đầy đủ thành công', () {
      final json = {
        'id': 'path123',
        'studentId': 'student456',
        'title': 'Lộ trình IELTS 6.5',
        'status': 'ACTIVE',
        'completionPercent': 35.5,
        'version': 2,
        'source': 'TEACHER',
        'milestones': [
          {
            'id': 'ms1',
            'position': 1,
            'title': 'Chặng 1',
            'targetDate': '2026-12-31',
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
              }
            ],
          }
        ],
      };

      final dto = LearningPathDto.fromJson(json);

      expect(dto.id, 'path123');
      expect(dto.studentId, 'student456');
      expect(dto.title, 'Lộ trình IELTS 6.5');
      expect(dto.status, 'ACTIVE');
      expect(dto.completionPercent, 35.5);
      expect(dto.version, 2);
      expect(dto.source, 'TEACHER');
      expect(dto.milestones.length, 1);
      expect(dto.milestones[0].title, 'Chặng 1');
      expect(dto.milestones[0].topics.length, 2);
      expect(dto.milestones[0].topics[0].status, 'DONE');
      expect(dto.milestones[0].topics[1].objective, null);
    });

    test('Parse JSON thiếu fields optional thành công', () {
      final json = {
        'id': 'path123',
        'studentId': 'student456',
        'title': 'Lộ trình cơ bản',
        'status': 'ARCHIVED',
        'completionPercent': 100.0,
        'milestones': [],
      };

      final dto = LearningPathDto.fromJson(json);

      expect(dto.id, 'path123');
      expect(dto.version, null);
      expect(dto.source, null);
      expect(dto.milestones.isEmpty, true);
    });

    test('toJson() chuyển đổi đúng', () {
      final dto = LearningPathDto(
        id: 'path123',
        studentId: 'student456',
        title: 'Test Path',
        status: 'ACTIVE',
        milestones: [],
        completionPercent: 50.0,
        version: 1,
      );

      final json = dto.toJson();

      expect(json['id'], 'path123');
      expect(json['completionPercent'], 50.0);
      expect(json['version'], 1);
      expect(json['milestones'], []);
    });
  });

  group('TopicItem', () {
    test('Parse topic với objective null', () {
      final json = {
        'id': 'topic1',
        'position': 1,
        'title': 'Grammar Basics',
        'status': 'PLANNED',
      };

      final topic = TopicItem.fromJson(json);

      expect(topic.id, 'topic1');
      expect(topic.title, 'Grammar Basics');
      expect(topic.objective, null);
      expect(topic.status, 'PLANNED');
    });
  });
}
