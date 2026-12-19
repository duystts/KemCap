import 'package:flutter/foundation.dart';
import 'models/assignment_dto.dart';
import 'models/assignment_validator.dart';
import 'models/learning_path_dto.dart';

/// File test tay để kiểm tra models hoạt động
/// Gọi từ main.dart để xem logs trong console
void testLearningModels() {
  debugPrint('=== TEST LEARNING MODELS ===');

  // Test 1: Parse AssignmentDto
  try {
    final json = {
      'id': 'assign123',
      'sessionId': 'session456',
      'studentId': 'student789',
      'teacherId': 'teacher101',
      'title': 'Test Assignment',
      'status': 'PENDING',
    };
    final assignment = AssignmentDto.fromJson(json);
    debugPrint('✅ AssignmentDto parsed: ${assignment.title}');
  } catch (e) {
    debugPrint('❌ AssignmentDto error: $e');
  }

  // Test 2: Validator điểm 0.5
  try {
    AssignmentValidator.validateScore(8.5);
    debugPrint('✅ Điểm 8.5 hợp lệ');
  } catch (e) {
    debugPrint('❌ Điểm 8.5 lỗi: $e');
  }

  try {
    AssignmentValidator.validateScore(8.3);
    debugPrint('❌ Điểm 8.3 không bị chặn (SAI!)');
  } catch (e) {
    debugPrint('✅ Điểm 8.3 bị chặn đúng: $e');
  }

  // Test 3: LearningPathDto
  try {
    final json = {
      'id': 'path123',
      'studentId': 'student456',
      'title': 'Lộ trình IELTS',
      'status': 'ACTIVE',
      'completionPercent': 35.5,
      'milestones': [],
    };
    final path = LearningPathDto.fromJson(json);
    debugPrint('✅ LearningPathDto parsed: ${path.title} (${path.completionPercent}%)');
  } catch (e) {
    debugPrint('❌ LearningPathDto error: $e');
  }

  debugPrint('=== END TEST ===');
}
