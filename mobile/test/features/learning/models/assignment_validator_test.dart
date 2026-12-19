import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/features/learning/models/assignment_validator.dart';

void main() {
  group('AssignmentValidator - validateScore', () {
    test('Điểm null được chấp nhận', () {
      expect(() => AssignmentValidator.validateScore(null), returnsNormally);
    });

    test('Điểm 0.0 hợp lệ', () {
      expect(() => AssignmentValidator.validateScore(0.0), returnsNormally);
    });

    test('Điểm 0.5 hợp lệ', () {
      expect(() => AssignmentValidator.validateScore(0.5), returnsNormally);
    });

    test('Điểm 1.0 hợp lệ', () {
      expect(() => AssignmentValidator.validateScore(1.0), returnsNormally);
    });

    test('Điểm 8.5 hợp lệ', () {
      expect(() => AssignmentValidator.validateScore(8.5), returnsNormally);
    });

    test('Điểm 9.0 hợp lệ', () {
      expect(() => AssignmentValidator.validateScore(9.0), returnsNormally);
    });

    test('Điểm 9.5 hợp lệ', () {
      expect(() => AssignmentValidator.validateScore(9.5), returnsNormally);
    });

    test('Điểm 10.0 hợp lệ', () {
      expect(() => AssignmentValidator.validateScore(10.0), returnsNormally);
    });

    test('Điểm 8.3 bị chặn (không phải bội của 0.5)', () {
      expect(
        () => AssignmentValidator.validateScore(8.3),
        throwsArgumentError,
      );
    });

    test('Điểm 8.7 bị chặn (không phải bội của 0.5)', () {
      expect(
        () => AssignmentValidator.validateScore(8.7),
        throwsArgumentError,
      );
    });

    test('Điểm -0.5 bị chặn (< 0.0)', () {
      expect(
        () => AssignmentValidator.validateScore(-0.5),
        throwsArgumentError,
      );
    });

    test('Điểm -1.0 bị chặn (< 0.0)', () {
      expect(
        () => AssignmentValidator.validateScore(-1.0),
        throwsArgumentError,
      );
    });

    test('Điểm 10.1 bị chặn (> 10.0)', () {
      expect(
        () => AssignmentValidator.validateScore(10.1),
        throwsArgumentError,
      );
    });

    test('Điểm 10.5 bị chặn (> 10.0)', () {
      expect(
        () => AssignmentValidator.validateScore(10.5),
        throwsArgumentError,
      );
    });
  });

  group('AssignmentValidator - isValidScore', () {
    test('Điểm hợp lệ trả về true', () {
      expect(AssignmentValidator.isValidScore(0.0), true);
      expect(AssignmentValidator.isValidScore(5.5), true);
      expect(AssignmentValidator.isValidScore(10.0), true);
      expect(AssignmentValidator.isValidScore(null), true);
    });

    test('Điểm không hợp lệ trả về false', () {
      expect(AssignmentValidator.isValidScore(8.3), false);
      expect(AssignmentValidator.isValidScore(-1.0), false);
      expect(AssignmentValidator.isValidScore(10.5), false);
    });
  });
}
