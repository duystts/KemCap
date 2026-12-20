import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/features/learning/models/assignment_validator.dart';

void main() {
  group('AssignmentValidator - validateScore', () {
    test('Điểm hợp lệ bội 0.5 trong 0.0..10.0', () {
      for (final score in [0.0, 0.5, 1.0, 5.5, 8.5, 9.0, 9.5, 10.0]) {
        expect(() => AssignmentValidator.validateScore(score), returnsNormally);
      }
    });

    test('Điểm null bị chặn (GradeRequest @NotNull)', () {
      expect(
        () => AssignmentValidator.validateScore(null),
        throwsArgumentError,
      );
    });

    test('Điểm NaN và Infinity bị chặn', () {
      expect(
        () => AssignmentValidator.validateScore(double.nan),
        throwsArgumentError,
      );
      expect(
        () => AssignmentValidator.validateScore(double.infinity),
        throwsArgumentError,
      );
      expect(
        () => AssignmentValidator.validateScore(double.negativeInfinity),
        throwsArgumentError,
      );
    });

    test('Điểm lệch nhỏ như 8.00004 và 7.99996 bị chặn', () {
      expect(
        () => AssignmentValidator.validateScore(8.00004),
        throwsArgumentError,
      );
      expect(
        () => AssignmentValidator.validateScore(7.99996),
        throwsArgumentError,
      );
    });

    test('Điểm không phải bội 0.5 bị chặn (8.3, 8.7)', () {
      expect(
        () => AssignmentValidator.validateScore(8.3),
        throwsArgumentError,
      );
      expect(
        () => AssignmentValidator.validateScore(8.7),
        throwsArgumentError,
      );
    });

    test('Điểm ngoài khoảng 0.0..10.0 bị chặn', () {
      expect(
        () => AssignmentValidator.validateScore(-0.5),
        throwsArgumentError,
      );
      expect(
        () => AssignmentValidator.validateScore(10.1),
        throwsArgumentError,
      );
      expect(
        () => AssignmentValidator.validateScore(10.5),
        throwsArgumentError,
      );
    });
  });

  group('AssignmentValidator - isValidScore', () {
    test('Trả về true cho điểm hợp lệ', () {
      expect(AssignmentValidator.isValidScore(0.0), isTrue);
      expect(AssignmentValidator.isValidScore(8.5), isTrue);
      expect(AssignmentValidator.isValidScore(10.0), isTrue);
    });

    test('Trả về false cho null, NaN, Infinity, 8.00004, 8.3, ngoài khoảng', () {
      expect(AssignmentValidator.isValidScore(null), isFalse);
      expect(AssignmentValidator.isValidScore(double.nan), isFalse);
      expect(AssignmentValidator.isValidScore(double.infinity), isFalse);
      expect(AssignmentValidator.isValidScore(8.00004), isFalse);
      expect(AssignmentValidator.isValidScore(8.3), isFalse);
      expect(AssignmentValidator.isValidScore(-0.5), isFalse);
      expect(AssignmentValidator.isValidScore(10.5), isFalse);
    });
  });
}
