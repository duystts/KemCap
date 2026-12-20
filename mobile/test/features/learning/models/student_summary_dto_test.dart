import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/features/learning/models/student_summary_dto.dart';

void main() {
  group('StudentSummaryDto', () {
    test('Parse JSON khớp ProfileController.StudentListItem', () {
      final json = {
        'id': 'stu-1',
        'fullName': 'Trần Minh Anh',
        'email': 'student1@demo.local',
        'status': 'ACTIVE',
        'selfReportedLevel': 'B1',
        'teacherIds': ['teacher-1', 'teacher-2'],
        'needsConsulting': false,
      };

      final dto = StudentSummaryDto.fromJson(json);

      expect(dto.id, 'stu-1');
      expect(dto.fullName, 'Trần Minh Anh');
      expect(dto.email, 'student1@demo.local');
      expect(dto.status, 'ACTIVE');
      expect(dto.selfReportedLevel, 'B1');
      expect(dto.teacherIds, ['teacher-1', 'teacher-2']);
      expect(dto.needsConsulting, isFalse);

      final roundTrip = dto.toJson();
      expect(roundTrip['selfReportedLevel'], 'B1');
      expect(roundTrip['teacherIds'], ['teacher-1', 'teacher-2']);
      expect(roundTrip.containsKey('phone'), isFalse);
      expect(roundTrip.containsKey('currentLevel'), isFalse);
    });

    test('Parse khi selfReportedLevel là null và teacherIds rỗng', () {
      final dto = StudentSummaryDto.fromJson({
        'id': 'stu-2',
        'fullName': 'Lê Văn B',
        'email': 'student2@demo.local',
        'status': 'AWAITING_GUARDIAN_CONSENT',
        'selfReportedLevel': null,
        'teacherIds': <String>[],
        'needsConsulting': true,
      });

      expect(dto.selfReportedLevel, isNull);
      expect(dto.teacherIds, isEmpty);
      expect(dto.needsConsulting, isTrue);
    });

    test('Fail-closed khi thiếu teacherIds hoặc needsConsulting', () {
      expect(
        () => StudentSummaryDto.fromJson({
          'id': 'stu-3',
          'fullName': 'Test',
          'email': 't@demo.local',
          'status': 'ACTIVE',
        }),
        throwsFormatException,
      );
    });
  });
}
