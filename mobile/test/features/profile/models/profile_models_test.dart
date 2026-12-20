import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/features/profile/models/profile_models.dart';

void main() {
  group('StatementDto & PaymentItem', () {
    test('parse sao kê gồm khoản thu dương, điều chỉnh âm và nhãn tiếng Việt', () {
      final raw = <String, dynamic>{
        'enrollmentId': 'enr-101',
        'amountDueVnd': 5000000,
        'amountPaidVnd': 3500000,
        'debtVnd': 1500000,
        'payments': [
          {
            'id': 'pay-1',
            'amountVnd': 4000000,
            'paidAt': '2026-12-10',
            'method': 'BANK_TRANSFER',
            'adjustment': false,
            'note': 'GD FT26344',
            'recordedBy': 'adm-1',
            'recordedAt': '2026-12-10T14:00:00+07:00',
          },
          {
            'id': 'pay-2',
            'amountVnd': -500000,
            'paidAt': '2026-12-11',
            'method': 'OTHER',
            'adjustment': true,
            'note': 'Điều chỉnh nhập dư',
            'recordedBy': 'adm-1',
            'recordedAt': '2026-12-11T02:15:00Z',
          },
          {
            'id': 'pay-3',
            'amountVnd': 0,
            'paidAt': '2026-12-12',
            'method': 'CASH',
            'adjustment': false,
            'note': null,
            'recordedBy': 'adm-1',
            'recordedAt': '2026-12-12T08:00:00Z',
          },
        ],
      };

      final statement = StatementDto.parse(raw);

      expect(statement.enrollmentId, 'enr-101');
      expect(statement.amountDueVnd, 5000000);
      expect(statement.amountPaidVnd, 3500000);
      expect(statement.debtVnd, 1500000);
      expect(statement.hasDebt, isTrue);
      expect(statement.payments, hasLength(3));

      expect(statement.payments[0].method, PaymentMethod.bankTransfer);
      expect(statement.payments[0].methodLabel, 'Chuyển khoản');
      expect(
        statement.payments[0].recordedAt,
        DateTime.utc(2026, 12, 10, 7, 0),
      );

      expect(statement.payments[1].adjustment, isTrue);
      expect(statement.payments[1].amountVnd, -500000);
      expect(statement.payments[1].methodLabel, 'Khác');

      expect(statement.payments[2].method, PaymentMethod.cash);
      expect(statement.payments[2].methodLabel, 'Tiền mặt');
      expect(statement.payments[2].note, isNull);

      expect(StatementDto.fromJson(statement.toJson()), statement);
    });

    test('method lạ map sang unknown (nhãn Khác) và chặn truyền nhầm List', () {
      final item = PaymentItem.fromJson(<String, dynamic>{
        'id': 'pay-x',
        'amountVnd': 100000,
        'paidAt': '2026-12-15',
        'method': 'E_WALLET',
        'adjustment': false,
        'recordedBy': 'adm-1',
        'recordedAt': '2026-12-15T01:00:00Z',
      });

      expect(item.method, PaymentMethod.unknown);
      expect(item.methodLabel, 'Khác');
      expect(() => StatementDto.parse(<dynamic>[]), throwsFormatException);
    });

    test('fail-closed khi paidAt sai định dạng YYYY-MM-DD hoặc thiếu trường', () {
      expect(
        () => PaymentItem.fromJson(<String, dynamic>{
          'id': 'pay-bad',
          'amountVnd': 100000,
          'paidAt': '15/12/2026',
          'method': 'CASH',
          'adjustment': false,
          'recordedBy': 'adm-1',
          'recordedAt': '2026-12-15T01:00:00Z',
        }),
        throwsFormatException,
      );

      expect(
        () => StatementDto.fromJson(<String, dynamic>{
          'amountDueVnd': 1000000,
          'amountPaidVnd': 0,
          'debtVnd': 1000000,
          'payments': <dynamic>[],
        }),
        throwsFormatException,
      );
    });
  });

  group('TeacherProfileDto, AssignedTeacherDto & UpdateMeRequest', () {
    test('parse TeacherProfileDto đầy đủ và trường tùy chọn null', () {
      final full = TeacherProfileDto.fromJson(<String, dynamic>{
        'userId': 'tch-1',
        'bio': '8 năm luyện thi IELTS',
        'specialties': ['IELTS Speaking', 'Giao tiếp'],
        'certificates': 'IELTS 8.5, CELTA',
        'meetingUrl': 'https://meet.google.com/abc-defg-hij',
      });

      expect(full.userId, 'tch-1');
      expect(full.specialties, ['IELTS Speaking', 'Giao tiếp']);
      expect(full.certificates, 'IELTS 8.5, CELTA');
      expect(full.meetingUrl, 'https://meet.google.com/abc-defg-hij');
      expect(TeacherProfileDto.fromJson(full.toJson()), full);

      final minimal = TeacherProfileDto.fromJson(<String, dynamic>{
        'userId': 'tch-2',
        'bio': null,
        'specialties': <dynamic>[],
        'certificates': null,
        'meetingUrl': null,
      });

      expect(minimal.bio, isNull);
      expect(minimal.specialties, isEmpty);
      expect(minimal.certificates, isNull);
      expect(minimal.meetingUrl, isNull);
    });

    test('parse AssignedTeacherDto (GET /me/teacher) và fail-closed', () {
      final teacher = AssignedTeacherDto.fromJson(<String, dynamic>{
        'teacherId': 'tch-1',
        'fullName': 'Nguyễn Thị Lan',
        'bio': 'Chuyên luyện phát âm',
        'specialties': ['Phát âm', 'IELTS'],
      });

      expect(teacher.teacherId, 'tch-1');
      expect(teacher.fullName, 'Nguyễn Thị Lan');
      expect(teacher.specialties, ['Phát âm', 'IELTS']);
      expect(AssignedTeacherDto.fromJson(teacher.toJson()), teacher);

      expect(
        () => AssignedTeacherDto.fromJson(<String, dynamic>{
          'teacherId': 'tch-1',
          'fullName': 'Cô Lan',
          'specialties': [123],
        }),
        throwsFormatException,
      );
    });

    test('UpdateMeRequest chuẩn hóa SĐT và meetingUrlError khớp FE (NFR-SEC-15)', () {
      const req = UpdateMeRequest(
        fullName: 'Trần Minh Anh',
        phone: '0912.345 678',
        timezone: 'Asia/Ho_Chi_Minh',
      );
      expect(req.toJson(), {
        'fullName': 'Trần Minh Anh',
        'phone': '0912345678',
        'timezone': 'Asia/Ho_Chi_Minh',
      });

      final updateProfile = UpdateTeacherProfileRequest(
        bio: 'Bio mới',
        specialties: ['IELTS'],
      );
      expect(updateProfile.toJson(), {
        'bio': 'Bio mới',
        'specialties': ['IELTS'],
      });

      expect(meetingUrlError(''), isNull);
      expect(meetingUrlError('   '), isNull);
      expect(meetingUrlError('https://meet.google.com/abc-defg-hij'), isNull);
      expect(
        meetingUrlError('http://meet.google.com/abc'),
        'Link phải bắt đầu bằng https://',
      );
      expect(
        meetingUrlError('https://${'a' * 500}.com'),
        'Link tối đa 500 ký tự',
      );
      expect(meetingUrlError('https://'), 'Link không hợp lệ');
      expect(
        meetingUrlError('https://meet.google.com/abc def'),
        'Link không hợp lệ',
      );
    });
  });

  group('phoneError & normalizePhone (BUG-ADM-002)', () {
    test('chấp nhận SĐT hợp lệ và chuỗi rỗng (khớp phone.test.ts)', () {
      for (final valid in [
        '0912345678',
        '+84912345678',
        '0912 345 678',
        '091-234-5678',
        '0912.345.678',
        '',
        '   ',
      ]) {
        expect(phoneError(valid), isNull, reason: 'Expected "$valid" to pass');
      }
    });

    test('từ chối SĐT sai định dạng (khớp phone.test.ts)', () {
      for (final invalid in [
        'abc-invalid-phone',
        '09123456789',
        '091234567',
        '+849123456789',
        '84912345678',
      ]) {
        expect(
          phoneError(invalid),
          phoneErrorMessage,
          reason: 'Expected "$invalid" to fail',
        );
      }
    });

    test('bỏ dấu cách, chấm, gạch khi chuẩn hóa gửi API', () {
      expect(normalizePhone('0912.345 678'), '0912345678');
      expect(normalizePhone('+84 912-345.678'), '+84912345678');
    });
  });
}
