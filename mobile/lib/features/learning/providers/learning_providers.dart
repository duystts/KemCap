import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../auth/providers/auth_provider.dart';
import '../data/learning_repository.dart';
import '../models/assignment_dto.dart';
import '../models/learning_path_dto.dart';
import '../models/proficiency_dto.dart';
import '../models/progress_dto.dart';
import '../models/session_report_dto.dart';
import '../models/student_summary_dto.dart';

String? _watchUserId(Ref ref) {
  final userId = ref.watch(authProvider.select((s) => s.user?.id));
  if (userId == null || userId.isEmpty) {
    return null;
  }
  return userId;
}

String? _watchStudentId(Ref ref) => _watchUserId(ref);

Duration? _noRetry(int retryCount, Object error) => null;

final activeLearningPathProvider =
    FutureProvider.autoDispose<LearningPathDto?>(
  (ref) async {
    final studentId = _watchStudentId(ref);
    if (studentId == null) return null;
    return ref.watch(learningRepositoryProvider).fetchLearningPath(studentId);
  },
  retry: _noRetry,
);

final archivedLearningPathsProvider =
    FutureProvider.autoDispose<List<LearningPathDto>>(
  (ref) async {
    final studentId = _watchStudentId(ref);
    if (studentId == null) return const [];
    return ref.watch(learningRepositoryProvider).fetchArchivedPaths(studentId);
  },
  retry: _noRetry,
);

final studentProgressProvider = FutureProvider.autoDispose<ProgressDto>(
  (ref) async {
    final studentId = _watchStudentId(ref);
    if (studentId == null) {
      return const ProgressDto(
        skillSeries: [],
        recentReports: [],
        testResults: [],
      );
    }
    return ref.watch(learningRepositoryProvider).fetchProgress(studentId);
  },
  retry: _noRetry,
);

final studentProficiencyProvider = FutureProvider.autoDispose<ProficiencyDto>(
  (ref) async {
    final studentId = _watchStudentId(ref);
    if (studentId == null) {
      return const ProficiencyDto(
        history: [],
        needsConsulting: false,
      );
    }
    return ref.watch(learningRepositoryProvider).fetchProficiency(studentId);
  },
  retry: _noRetry,
);

final studentAssignmentsProvider =
    FutureProvider.autoDispose<List<AssignmentDto>>(
  (ref) async {
    final studentId = _watchStudentId(ref);
    if (studentId == null) return const [];
    return ref
        .watch(learningRepositoryProvider)
        .fetchAssignments(studentId: studentId);
  },
  retry: _noRetry,
);

final sessionReportProvider =
    FutureProvider.autoDispose.family<SessionReportDto, String>(
  (ref, id) {
    _watchUserId(ref);
    return ref.watch(learningRepositoryProvider).fetchSessionReport(id);
  },
  retry: _noRetry,
);

final studentLearningPathByIdProvider =
    FutureProvider.autoDispose.family<LearningPathDto?, String>(
  (ref, studentId) async {
    if (_watchUserId(ref) == null) return null;
    return ref.watch(learningRepositoryProvider).fetchLearningPath(studentId);
  },
  retry: _noRetry,
);

final pendingSessionReportsProvider =
    FutureProvider.autoDispose<List<ReportListItem>>(
  (ref) async {
    if (_watchUserId(ref) == null) return const [];
    final items = await ref
        .watch(learningRepositoryProvider)
        .fetchSessionReports(status: 'PENDING');
    final sorted = List<ReportListItem>.of(items)
      ..sort((a, b) => a.dueAt.compareTo(b.dueAt));
    return sorted;
  },
  retry: _noRetry,
);

final teacherStudentsProvider =
    FutureProvider.autoDispose<List<StudentSummaryDto>>(
  (ref) async {
    if (_watchUserId(ref) == null) return const [];
    return ref.watch(learningRepositoryProvider).fetchStudents();
  },
  retry: _noRetry,
);

final teacherAssignmentsProvider =
    FutureProvider.autoDispose<List<AssignmentDto>>(
  (ref) async {
    if (_watchUserId(ref) == null) return const [];
    return ref.watch(learningRepositoryProvider).fetchAssignments();
  },
  retry: _noRetry,
);
