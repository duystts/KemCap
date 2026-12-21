import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/features/scheduling/models/scheduling_models.dart';

void main() {
  group('EnrollmentDto', () {
    test('parse đầy đủ EXHAUSTED/SELF và round-trip toJson -> fromJson', () {
      final json = <String, dynamic>{
        'id': 'enr-1',
        'studentId': 'stu-1',
        'teacherId': 'tch-1',
        'packageId': 'pkg-1',
        'sessionsTotal': 20,
        'sessionsReserved': 0,
        'sessionsConsumed': 20,
        'sessionsRemaining': 0,
        'sessionMinutes': 60,
        'priceVnd': 4000000,
        'activatedAt': '2026-10-01T10:00:00+07:00',
        'expiresAt': '2027-01-01T10:00:00Z',
        'status': 'EXHAUSTED',
        'source': 'SELF',
        'version': 3,
      };

      final dto = EnrollmentDto.fromJson(json);

      expect(dto.id, 'enr-1');
      expect(dto.status, EnrollmentStatus.exhausted);
      expect(dto.source, EnrollmentSource.self);
      expect(dto.isActive, isFalse);
      expect(dto.priceVnd, 4000000);
      expect(dto.activatedAt, DateTime.utc(2026, 10, 1, 3));
      expect(dto.expiresAt, DateTime.utc(2027, 1, 1, 10));
      expect(EnrollmentDto.fromJson(dto.toJson()), dto);
    });

    test('chịu được teacherId, priceVnd, activatedAt, expiresAt null', () {
      final dto = EnrollmentDto.fromJson(<String, dynamic>{
        'id': 'enr-2',
        'studentId': 'stu-2',
        'teacherId': null,
        'packageId': 'pkg-2',
        'sessionsTotal': 10,
        'sessionsReserved': 0,
        'sessionsConsumed': 0,
        'sessionsRemaining': 10,
        'sessionMinutes': 45,
        'priceVnd': null,
        'activatedAt': null,
        'expiresAt': null,
        'status': 'ACTIVE',
        'source': 'ADMIN',
        'version': 0,
      });

      expect(dto.teacherId, isNull);
      expect(dto.priceVnd, isNull);
      expect(dto.activatedAt, isNull);
      expect(dto.expiresAt, isNull);
      expect(dto.isActive, isTrue);
      expect(dto.status, EnrollmentStatus.active);
      expect(dto.source, EnrollmentSource.admin);
    });

    test('enum lạ map sang unknown và không coi EXHAUSTED là COMPLETED', () {
      final dto = EnrollmentDto.fromJson(<String, dynamic>{
        'id': 'enr-3',
        'studentId': 'stu-3',
        'packageId': 'pkg-3',
        'sessionsTotal': 10,
        'sessionsReserved': 0,
        'sessionsConsumed': 0,
        'sessionsRemaining': 10,
        'sessionMinutes': 60,
        'status': 'COMPLETED',
        'source': 'PARTNER',
        'version': 1,
      });

      expect(dto.status, EnrollmentStatus.unknown);
      expect(dto.source, EnrollmentSource.unknown);
    });

    test('thiếu trường bắt buộc id ném FormatException', () {
      expect(
        () => EnrollmentDto.fromJson(<String, dynamic>{
          'studentId': 'stu-1',
          'packageId': 'pkg-1',
          'sessionsTotal': 10,
          'sessionsReserved': 0,
          'sessionsConsumed': 0,
          'sessionsRemaining': 10,
          'sessionMinutes': 60,
          'status': 'ACTIVE',
          'source': 'ADMIN',
          'version': 0,
        }),
        throwsFormatException,
      );
    });

    test('parse durationMonths, mặc định 1 khi thiếu/null và chặn sai kiểu', () {
      final base = <String, dynamic>{
        'id': 'enr-4',
        'studentId': 'stu-4',
        'packageId': 'pkg-4',
        'sessionsTotal': 24,
        'sessionsReserved': 2,
        'sessionsConsumed': 4,
        'sessionsRemaining': 18,
        'sessionMinutes': 60,
        'status': 'ACTIVE',
        'source': 'SELF',
        'version': 1,
      };

      final withDuration = EnrollmentDto.fromJson({
        ...base,
        'durationMonths': 3,
      });
      expect(withDuration.durationMonths, 3);
      expect(EnrollmentDto.fromJson(withDuration.toJson()), withDuration);

      final omitted = EnrollmentDto.fromJson(base);
      expect(omitted.durationMonths, 1);

      final nullDuration = EnrollmentDto.fromJson({
        ...base,
        'durationMonths': null,
      });
      expect(nullDuration.durationMonths, 1);

      expect(
        () => EnrollmentDto.fromJson({...base, 'durationMonths': '3'}),
        throwsFormatException,
      );
    });
  });

  group('StudentStatusDto', () {
    test('parse trạng thái prospect kèm gói tự đăng ký đang chờ', () {
      final dto = StudentStatusDto.fromJson(<String, dynamic>{
        'prospect': true,
        'pendingSelfEnrollmentId': 'enr-pending',
        'pendingPackageName': 'Giao tiếp 10 buổi',
      });

      expect(dto.prospect, isTrue);
      expect(dto.pendingSelfEnrollmentId, 'enr-pending');
      expect(dto.pendingPackageName, 'Giao tiếp 10 buổi');
      expect(StudentStatusDto.fromJson(dto.toJson()), dto);
    });

    test('parse học viên chính thức với trường pending null', () {
      final dto = StudentStatusDto.fromJson(<String, dynamic>{
        'prospect': false,
        'pendingSelfEnrollmentId': null,
        'pendingPackageName': null,
      });

      expect(dto.prospect, isFalse);
      expect(dto.pendingSelfEnrollmentId, isNull);
      expect(dto.pendingPackageName, isNull);
    });

    test('thiếu prospect ném FormatException', () {
      expect(
        () => StudentStatusDto.fromJson(<String, dynamic>{}),
        throwsFormatException,
      );
    });
  });

  group('SessionDto', () {
    Map<String, dynamic> baseSessionJson({
      String status = 'COMPLETED',
      String endsAt = '2026-12-10T12:00:00Z',
      String? interruptionDecision,
    }) {
      return <String, dynamic>{
        'id': 'ses-1',
        'enrollmentId': 'enr-1',
        'teacherId': 'tch-1',
        'studentId': 'stu-1',
        'startsAt': '2026-12-10T18:00:00+07:00',
        'endsAt': endsAt,
        'status': status,
        'version': 2,
        'interruptionDecision': interruptionDecision,
      };
    }

    test('parse payload backend không có teacherName/studentName và chuẩn UTC', () {
      final dto = SessionDto.fromJson(baseSessionJson());

      expect(dto.startsAt, DateTime.utc(2026, 12, 10, 11));
      expect(dto.endsAt, DateTime.utc(2026, 12, 10, 12));
      expect(dto.durationMinutes, 60);
      expect(dto.teacherName, isNull);
      expect(dto.studentName, isNull);
      expect(dto.teacherJoinedAt, isNull);
      expect(dto.studentJoinedAt, isNull);
      expect(dto.interruptionDecision, isNull);
      expect(SessionDto.fromJson(dto.toJson()), dto);
    });

    test('parse interruptionDecision COUNT/MAKE_UP và copyWith tên hiển thị', () {
      final countDto = SessionDto.fromJson(
        baseSessionJson(status: 'INTERRUPTED', interruptionDecision: 'COUNT'),
      );
      final makeUpDto = SessionDto.fromJson(
        baseSessionJson(status: 'INTERRUPTED', interruptionDecision: 'MAKE_UP'),
      );

      expect(countDto.interruptionDecision, InterruptionDecision.count);
      expect(makeUpDto.interruptionDecision, InterruptionDecision.makeUp);

      final enriched = countDto.copyWith(
        teacherName: 'Cô Lan',
        studentName: 'Minh Anh',
      );
      expect(enriched.teacherName, 'Cô Lan');
      expect(enriched.studentName, 'Minh Anh');
      expect(enriched.id, countDto.id);
    });

    test('canRate kiểm tra đúng cửa sổ 7 ngày và trạng thái COMPLETED', () {
      final completed = SessionDto.fromJson(baseSessionJson());
      final exactDeadline = DateTime.utc(2026, 12, 17, 12);
      final afterDeadline = exactDeadline.add(const Duration(milliseconds: 1));

      expect(completed.canRate(exactDeadline), isTrue);
      expect(completed.canRate(afterDeadline), isFalse);

      for (final st in ['BOOKED', 'INTERRUPTED', 'CANCELLED_LATE']) {
        final other = SessionDto.fromJson(baseSessionJson(status: st));
        expect(other.canRate(DateTime.utc(2026, 12, 11, 12)), isFalse);
      }
    });

    test('thiếu startsAt ném FormatException', () {
      final bad = baseSessionJson()..remove('startsAt');
      expect(() => SessionDto.fromJson(bad), throwsFormatException);
    });
  });

  group('SlotDto', () {
    test('tính đúng durationMinutes cho gói 25, 45, 60, 90 phút', () {
      for (final minutes in [25, 45, 60, 90]) {
        final start = DateTime.utc(2026, 12, 20, 12);
        final end = start.add(Duration(minutes: minutes));
        final slot = SlotDto.fromJson(<String, dynamic>{
          'startsAt': start.toIso8601String(),
          'endsAt': end.toIso8601String(),
        });
        expect(slot.durationMinutes, minutes);
        expect(SlotDto.fromJson(slot.toJson()), slot);
      }
    });

    test('hỗ trợ offset +07:00 và chuẩn hóa về UTC', () {
      final slot = SlotDto.fromJson(<String, dynamic>{
        'startsAt': '2026-12-20T19:00:00+07:00',
        'endsAt': '2026-12-20T20:00:00+07:00',
      });
      expect(slot.startsAt, DateTime.utc(2026, 12, 20, 12));
      expect(slot.endsAt, DateTime.utc(2026, 12, 20, 13));
      expect(slot.durationMinutes, 60);
    });
  });

  group('CancelPreviewDto', () {
    test('parse willConsume true/false và round-trip', () {
      final consume = CancelPreviewDto.fromJson(<String, dynamic>{
        'willConsume': true,
        'cutoffAt': '2026-12-19T12:00:00+07:00',
      });
      final free = CancelPreviewDto.fromJson(<String, dynamic>{
        'willConsume': false,
        'cutoffAt': '2026-12-21T05:00:00Z',
      });

      expect(consume.willConsume, isTrue);
      expect(consume.cutoffAt, DateTime.utc(2026, 12, 19, 5));
      expect(CancelPreviewDto.fromJson(consume.toJson()), consume);
      expect(free.willConsume, isFalse);
      expect(CancelPreviewDto.fromJson(free.toJson()), free);
    });
  });

  group('SessionFeedbackDto', () {
    test('parse có comment và comment null', () {
      final withComment = SessionFeedbackDto.fromJson(<String, dynamic>{
        'sessionId': 'ses-1',
        'studentId': 'stu-1',
        'teacherId': 'tch-1',
        'stars': 5,
        'comment': 'Giáo viên dạy dễ hiểu',
        'createdAt': '2026-12-11T03:00:00Z',
      });
      final withoutComment = SessionFeedbackDto.fromJson(<String, dynamic>{
        'sessionId': 'ses-2',
        'studentId': 'stu-1',
        'teacherId': 'tch-1',
        'stars': 4,
        'comment': null,
        'createdAt': '2026-12-11T10:00:00+07:00',
      });

      expect(withComment.stars, 5);
      expect(withComment.comment, 'Giáo viên dạy dễ hiểu');
      expect(SessionFeedbackDto.fromJson(withComment.toJson()), withComment);
      expect(withoutComment.comment, isNull);
      expect(withoutComment.createdAt, DateTime.utc(2026, 12, 11, 3));
    });

    test('thiếu stars ném FormatException', () {
      expect(
        () => SessionFeedbackDto.fromJson(<String, dynamic>{
          'sessionId': 'ses-1',
          'studentId': 'stu-1',
          'teacherId': 'tch-1',
          'createdAt': '2026-12-11T03:00:00Z',
        }),
        throwsFormatException,
      );
    });
  });
}
