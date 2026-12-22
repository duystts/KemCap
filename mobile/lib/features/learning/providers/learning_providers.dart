import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../auth/providers/auth_provider.dart';
import '../data/learning_repository.dart';
import '../models/assignment_dto.dart';
import '../models/learning_path_dto.dart';
import '../models/proficiency_dto.dart';
import '../models/progress_dto.dart';
import '../models/session_report_dto.dart';

String _requireStudentId(Ref ref) {
  final userId = ref.watch(authProvider.select((s) => s.user?.id));
  if (userId == null || userId.isEmpty) {
    throw StateError('Chưa đăng nhập.');
  }
  return userId;
}

final activeLearningPathProvider =
    FutureProvider.autoDispose<LearningPathDto?>((ref) {
  final studentId = _requireStudentId(ref);
  return ref.watch(learningRepositoryProvider).fetchLearningPath(studentId);
});

final archivedLearningPathsProvider =
    FutureProvider.autoDispose<List<LearningPathDto>>((ref) {
  final studentId = _requireStudentId(ref);
  return ref.watch(learningRepositoryProvider).fetchArchivedPaths(studentId);
});

final studentProgressProvider =
    FutureProvider.autoDispose<ProgressDto>((ref) {
  final studentId = _requireStudentId(ref);
  return ref.watch(learningRepositoryProvider).fetchProgress(studentId);
});

final studentProficiencyProvider =
    FutureProvider.autoDispose<ProficiencyDto>((ref) {
  final studentId = _requireStudentId(ref);
  return ref.watch(learningRepositoryProvider).fetchProficiency(studentId);
});

final studentAssignmentsProvider =
    FutureProvider.autoDispose<List<AssignmentDto>>((ref) {
  final studentId = _requireStudentId(ref);
  return ref
      .watch(learningRepositoryProvider)
      .fetchAssignments(studentId: studentId);
});

final sessionReportProvider =
    FutureProvider.autoDispose.family<SessionReportDto, String>((ref, id) {
  return ref.watch(learningRepositoryProvider).fetchSessionReport(id);
});
