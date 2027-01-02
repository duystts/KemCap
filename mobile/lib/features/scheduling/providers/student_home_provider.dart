import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../../core/network/api_error.dart';
import '../../auth/providers/auth_provider.dart';
import '../../profile/data/profile_repository.dart';
import '../../profile/models/profile_models.dart';
import '../data/scheduling_repository.dart';
import '../models/scheduling_models.dart';

const int kUpcomingSessionsLimit = 3;
const Object _keepAssignedTeacher = Object();

final schedulingClockProvider = Provider<DateTime Function()>(
  (ref) =>
      () => DateTime.now().toUtc(),
);

class StudentHomeData {
  const StudentHomeData({
    required this.studentStatus,
    required this.upcomingSessions,
    required this.activeEnrollmentCount,
    required this.sessionsRemaining,
    required this.sessionsToRate,
    required this.submittedFeedbackBySessionId,
    this.assignedTeacher,
  });

  const StudentHomeData.empty()
    : studentStatus = const StudentStatusDto(prospect: false),
      upcomingSessions = const [],
      activeEnrollmentCount = 0,
      sessionsRemaining = 0,
      sessionsToRate = const [],
      submittedFeedbackBySessionId = const {},
      assignedTeacher = null;

  factory StudentHomeData.prospect(StudentStatusDto status) => StudentHomeData(
    studentStatus: status,
    upcomingSessions: const [],
    activeEnrollmentCount: 0,
    sessionsRemaining: 0,
    sessionsToRate: const [],
    submittedFeedbackBySessionId: const {},
    assignedTeacher: null,
  );

  final StudentStatusDto studentStatus;
  final List<SessionDto> upcomingSessions;
  final int activeEnrollmentCount;
  final int sessionsRemaining;
  final List<SessionDto> sessionsToRate;
  final Map<String, SessionFeedbackDto> submittedFeedbackBySessionId;
  final AssignedTeacherDto? assignedTeacher;

  bool get isProspect => studentStatus.prospect;
  bool get hasActiveEnrollment => activeEnrollmentCount > 0;

  StudentHomeData copyWith({
    StudentStatusDto? studentStatus,
    List<SessionDto>? upcomingSessions,
    int? activeEnrollmentCount,
    int? sessionsRemaining,
    List<SessionDto>? sessionsToRate,
    Map<String, SessionFeedbackDto>? submittedFeedbackBySessionId,
    Object? assignedTeacher = _keepAssignedTeacher,
  }) {
    return StudentHomeData(
      studentStatus: studentStatus ?? this.studentStatus,
      upcomingSessions: upcomingSessions ?? this.upcomingSessions,
      activeEnrollmentCount:
          activeEnrollmentCount ?? this.activeEnrollmentCount,
      sessionsRemaining: sessionsRemaining ?? this.sessionsRemaining,
      sessionsToRate: sessionsToRate ?? this.sessionsToRate,
      submittedFeedbackBySessionId:
          submittedFeedbackBySessionId ?? this.submittedFeedbackBySessionId,
      assignedTeacher: identical(assignedTeacher, _keepAssignedTeacher)
          ? this.assignedTeacher
          : assignedTeacher as AssignedTeacherDto?,
    );
  }
}

final studentHomeProvider =
    AsyncNotifierProvider.autoDispose<StudentHomeNotifier, StudentHomeData>(
      StudentHomeNotifier.new,
      retry: (_, _) => null,
    );

class StudentHomeNotifier extends AsyncNotifier<StudentHomeData> {
  Future<void>? _refreshInFlight;
  int _generation = 0;
  int _dataEpoch = 0;

  @override
  Future<StudentHomeData> build() {
    _generation++;
    _dataEpoch++;
    final userId = ref.watch(authProvider.select((s) => s.user?.id));
    final repo = ref.watch(schedulingRepositoryProvider);
    final profileRepo = ref.watch(profileRepositoryProvider);
    final clock = ref.watch(schedulingClockProvider);
    _refreshInFlight = null;

    if (userId == null || userId.isEmpty) {
      return Future.value(const StudentHomeData.empty());
    }
    final initialFuture = _load(
      repo: repo,
      profileRepo: profileRepo,
      clock: clock,
      studentId: userId,
    );
    final tracking = initialFuture.then<void>((_) {}, onError: (Object _) {});
    _refreshInFlight = tracking;
    tracking.whenComplete(() {
      if (identical(_refreshInFlight, tracking)) {
        _refreshInFlight = null;
      }
    });
    return initialFuture;
  }

  /// Giáo viên phụ trách chỉ là thẻ bổ trợ: 404 trả `null`; lỗi tạm thời giữ
  /// lại dữ liệu cũ khi refresh hoặc ẩn thẻ khi tải đầu (khớp `MyTeacherCard.tsx`).
  /// Lỗi xác thực/phân quyền (`401`/`403`) được ném tiếp để không che lỗi thật.
  Future<({AssignedTeacherDto? teacher, bool failed})>
  _fetchAssignedTeacherSafe(ProfileRepository profileRepo) async {
    try {
      final teacher = await profileRepo.fetchMyTeacher();
      return (teacher: teacher, failed: false);
    } on ApiError catch (e) {
      if (e.status == 401 || e.status == 403) rethrow;
      return (teacher: null, failed: true);
    } on Exception {
      return (teacher: null, failed: true);
    }
  }

  Future<StudentHomeData> _load({
    required SchedulingRepository repo,
    required ProfileRepository profileRepo,
    required DateTime Function() clock,
    required String studentId,
    AssignedTeacherDto? previousTeacher,
  }) async {
    final now = clock().toUtc();

    final status = await repo.fetchStudentStatus();
    if (status.prospect) {
      return StudentHomeData.prospect(status);
    }

    // Dùng Future.wait để giữ nguyên ApiError đầu tiên thay vì bị bọc trong ParallelWaitError.
    final results = await Future.wait<dynamic>([
      repo.fetchSessions(status: SessionStatus.booked),
      repo.fetchSessions(status: SessionStatus.completed),
      repo.fetchMyFeedback(),
      repo.fetchEnrollments(studentId: studentId),
      _fetchAssignedTeacherSafe(profileRepo),
    ]);

    final booked = results[0] as List<SessionDto>;
    final completed = results[1] as List<SessionDto>;
    final mine = results[2] as List<SessionFeedbackDto>;
    final enrollments = results[3] as List<EnrollmentDto>;
    final teacherResult =
        results[4] as ({AssignedTeacherDto? teacher, bool failed});
    final assignedTeacher = teacherResult.failed
        ? previousTeacher
        : teacherResult.teacher;

    final upcoming =
        booked.where((s) => s.endsAt.toUtc().isAfter(now)).toList()
          ..sort((a, b) => a.startsAt.compareTo(b.startsAt));

    final activeEnrollments = enrollments.where((e) => e.isActive).toList();
    final remaining = activeEnrollments.fold<int>(
      0,
      (sum, e) => sum + e.sessionsRemaining,
    );

    final submittedMap = <String, SessionFeedbackDto>{
      for (final feedback in mine) feedback.sessionId: feedback,
    };
    final toRate =
        completed
            .where((s) => s.canRate(now) && !submittedMap.containsKey(s.id))
            .toList()
          ..sort((a, b) => b.endsAt.compareTo(a.endsAt));

    return StudentHomeData(
      studentStatus: status,
      upcomingSessions: upcoming
          .take(kUpcomingSessionsLimit)
          .toList(growable: false),
      activeEnrollmentCount: activeEnrollments.length,
      sessionsRemaining: remaining,
      sessionsToRate: List<SessionDto>.unmodifiable(toRate),
      submittedFeedbackBySessionId:
          Map<String, SessionFeedbackDto>.unmodifiable(submittedMap),
      assignedTeacher: assignedTeacher,
    );
  }

  Future<void> retry() {
    if (_refreshInFlight != null) return _refreshInFlight!;
    state = const AsyncLoading();
    return _runRefresh();
  }

  Future<void> refresh() {
    if (_refreshInFlight != null) return _refreshInFlight!;
    if (state.hasError) {
      state = const AsyncLoading();
    }
    return _runRefresh();
  }

  Future<void> _runRefresh() {
    final generation = _generation;
    final epoch = ++_dataEpoch;
    final previousTeacher = state.asData?.value.assignedTeacher;
    final future = () async {
      final userId = ref.read(authProvider).user?.id;
      if (userId == null || userId.isEmpty) {
        if (!ref.mounted ||
            generation != _generation ||
            epoch != _dataEpoch ||
            ref.read(authProvider).user?.id != userId) {
          return;
        }
        state = const AsyncData(StudentHomeData.empty());
        return;
      }
      final repo = ref.read(schedulingRepositoryProvider);
      final profileRepo = ref.read(profileRepositoryProvider);
      final clock = ref.read(schedulingClockProvider);
      final next = await AsyncValue.guard(
        () => _load(
          repo: repo,
          profileRepo: profileRepo,
          clock: clock,
          studentId: userId,
          previousTeacher: previousTeacher,
        ),
      );
      if (!ref.mounted ||
          generation != _generation ||
          epoch != _dataEpoch ||
          ref.read(authProvider).user?.id != userId) {
        return;
      }
      state = next;
    }();
    _refreshInFlight = future;
    return future.whenComplete(() {
      if (identical(_refreshInFlight, future)) {
        _refreshInFlight = null;
      }
    });
  }

  Future<SessionFeedbackDto> submitFeedback({
    required String sessionId,
    required int stars,
    String? comment,
  }) async {
    final generation = _generation;
    final userId = ref.read(authProvider).user?.id;
    final repo = ref.read(schedulingRepositoryProvider);
    try {
      final feedback = await repo.submitFeedback(
        sessionId: sessionId,
        stars: stars,
        comment: comment,
      );
      if (ref.mounted &&
          generation == _generation &&
          ref.read(authProvider).user?.id == userId) {
        final current = state.asData?.value;
        if (current != null) {
          _dataEpoch++;
          final updatedMap = Map<String, SessionFeedbackDto>.of(
            current.submittedFeedbackBySessionId,
          )..[feedback.sessionId] = feedback;
          final updatedToRate = current.sessionsToRate
              .where((s) => s.id != sessionId)
              .toList(growable: false);
          state = AsyncData(
            current.copyWith(
              sessionsToRate: updatedToRate,
              submittedFeedbackBySessionId:
                  Map<String, SessionFeedbackDto>.unmodifiable(updatedMap),
            ),
          );
        }
      }
      return feedback;
    } on ApiError catch (e) {
      if (e.code == 'FEEDBACK_EXISTS') {
        await _syncAfterExistingFeedback(
          repo,
          generation: generation,
          userId: userId,
        );
      } else if (e.code == 'FEEDBACK_WINDOW_CLOSED') {
        _removeSessionToRate(sessionId, generation: generation, userId: userId);
      }
      rethrow;
    }
  }

  Future<void> _syncAfterExistingFeedback(
    SchedulingRepository repo, {
    required int generation,
    required String? userId,
  }) async {
    try {
      final mine = await repo.fetchMyFeedback();
      if (!ref.mounted ||
          generation != _generation ||
          ref.read(authProvider).user?.id != userId) {
        return;
      }
      final current = state.asData?.value;
      if (current == null) return;
      _dataEpoch++;
      final updatedMap = <String, SessionFeedbackDto>{
        for (final feedback in mine) feedback.sessionId: feedback,
      };
      final updatedToRate = current.sessionsToRate
          .where((s) => !updatedMap.containsKey(s.id))
          .toList(growable: false);
      state = AsyncData(
        current.copyWith(
          sessionsToRate: updatedToRate,
          submittedFeedbackBySessionId:
              Map<String, SessionFeedbackDto>.unmodifiable(updatedMap),
        ),
      );
    } on Exception {
      // Giữ nguyên lỗi FEEDBACK_EXISTS gốc để UI báo đúng thông điệp cho học viên.
    }
  }

  void _removeSessionToRate(
    String sessionId, {
    required int generation,
    required String? userId,
  }) {
    if (!ref.mounted ||
        generation != _generation ||
        ref.read(authProvider).user?.id != userId) {
      return;
    }
    final current = state.asData?.value;
    if (current == null) return;
    _dataEpoch++;
    final updatedToRate = current.sessionsToRate
        .where((s) => s.id != sessionId)
        .toList(growable: false);
    state = AsyncData(current.copyWith(sessionsToRate: updatedToRate));
  }
}
