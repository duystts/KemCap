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
    FutureProvider.autoDispose.family<SessionReportDto?, String>(
  (ref, id) async {
    if (_watchUserId(ref) == null) return null;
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

abstract class _TeacherListNotifier<T> extends AsyncNotifier<List<T>> {
  Future<void>? _inFlight;
  int _generation = 0;

  Future<List<T>> load();

  @override
  Future<List<T>> build() async {
    _inFlight = null;
    _generation++;
    if (_watchUserId(ref) == null) return const [];
    return load();
  }

  Future<void> _runReload({required bool showLoading}) {
    final existing = _inFlight;
    if (existing != null) return existing;
    final gen = _generation;
    final userId = ref.read(authProvider).user?.id;
    if (userId == null || userId.isEmpty) {
      state = AsyncData<List<T>>(const []);
      return Future<void>.value();
    }
    if (showLoading) {
      state = AsyncLoading<List<T>>();
    }
    final future = () async {
      final result = await AsyncValue.guard(load);
      if (!ref.mounted ||
          _generation != gen ||
          ref.read(authProvider).user?.id != userId) {
        return;
      }
      state = result;
    }();
    _inFlight = future;
    future.whenComplete(() {
      if (identical(_inFlight, future)) {
        _inFlight = null;
      }
    });
    return future;
  }

  Future<void> refresh() => _runReload(showLoading: false);

  Future<void> retry() => _runReload(showLoading: true);
}

class PendingSessionReportsNotifier extends _TeacherListNotifier<ReportListItem> {
  @override
  Future<List<ReportListItem>> load() async {
    final items = await ref
        .read(learningRepositoryProvider)
        .fetchSessionReports(status: 'PENDING');
    final sorted = List<ReportListItem>.of(items)
      ..sort((a, b) => a.dueAt.compareTo(b.dueAt));
    return sorted;
  }
}

class TeacherStudentsNotifier extends _TeacherListNotifier<StudentSummaryDto> {
  @override
  Future<List<StudentSummaryDto>> load() {
    return ref.read(learningRepositoryProvider).fetchStudents();
  }
}

class TeacherAssignmentsNotifier extends _TeacherListNotifier<AssignmentDto> {
  @override
  Future<List<AssignmentDto>> load() {
    return ref.read(learningRepositoryProvider).fetchAssignments();
  }
}

final pendingSessionReportsProvider = AsyncNotifierProvider.autoDispose<
    PendingSessionReportsNotifier, List<ReportListItem>>(
  PendingSessionReportsNotifier.new,
  retry: _noRetry,
);

final teacherStudentsProvider = AsyncNotifierProvider.autoDispose<
    TeacherStudentsNotifier, List<StudentSummaryDto>>(
  TeacherStudentsNotifier.new,
  retry: _noRetry,
);

final teacherAssignmentsProvider = AsyncNotifierProvider.autoDispose<
    TeacherAssignmentsNotifier, List<AssignmentDto>>(
  TeacherAssignmentsNotifier.new,
  retry: _noRetry,
);
