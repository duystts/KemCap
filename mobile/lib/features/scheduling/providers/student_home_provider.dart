import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../../core/network/api_error.dart';
import '../../auth/providers/auth_provider.dart';
import '../data/scheduling_repository.dart';
import '../models/scheduling_models.dart';

const int kUpcomingSessionsLimit = 3;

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
  });

  factory StudentHomeData.prospect(StudentStatusDto status) => StudentHomeData(
    studentStatus: status,
    upcomingSessions: const [],
    activeEnrollmentCount: 0,
    sessionsRemaining: 0,
    sessionsToRate: const [],
    submittedFeedbackBySessionId: const {},
  );

  final StudentStatusDto studentStatus;
  final List<SessionDto> upcomingSessions;
  final int activeEnrollmentCount;
  final int sessionsRemaining;
  final List<SessionDto> sessionsToRate;
  final Map<String, SessionFeedbackDto> submittedFeedbackBySessionId;

  bool get isProspect => studentStatus.prospect;
  bool get hasActiveEnrollment => activeEnrollmentCount > 0;

  StudentHomeData copyWith({
    StudentStatusDto? studentStatus,
    List<SessionDto>? upcomingSessions,
    int? activeEnrollmentCount,
    int? sessionsRemaining,
    List<SessionDto>? sessionsToRate,
    Map<String, SessionFeedbackDto>? submittedFeedbackBySessionId,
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
    );
  }
}

final studentHomeProvider =
    AsyncNotifierProvider<StudentHomeNotifier, StudentHomeData>(
      StudentHomeNotifier.new,
    );

class StudentHomeNotifier extends AsyncNotifier<StudentHomeData> {
  @override
  Future<StudentHomeData> build() => _load();

  Future<StudentHomeData> _load() async {
    final repo = ref.read(schedulingRepositoryProvider);
    final now = ref.read(schedulingClockProvider)().toUtc();

    final status = await repo.fetchStudentStatus();
    if (status.prospect) {
      return StudentHomeData.prospect(status);
    }

    final rawStudentId = ref.read(authProvider).user?.id;
    final studentId = (rawStudentId != null && rawStudentId.isNotEmpty)
        ? rawStudentId
        : null;

    // Dùng Future.wait để giữ nguyên ApiError đầu tiên thay vì bị bọc trong ParallelWaitError.
    final results = await Future.wait<dynamic>([
      repo.fetchSessions(status: SessionStatus.booked),
      repo.fetchSessions(status: SessionStatus.completed),
      repo.fetchMyFeedback(),
      repo.fetchEnrollments(studentId: studentId),
    ]);

    final booked = results[0] as List<SessionDto>;
    final completed = results[1] as List<SessionDto>;
    final mine = results[2] as List<SessionFeedbackDto>;
    final enrollments = results[3] as List<EnrollmentDto>;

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
      submittedFeedbackBySessionId: Map<String, SessionFeedbackDto>.unmodifiable(
        submittedMap,
      ),
    );
  }

  Future<void> refresh() async {
    final next = await AsyncValue.guard(_load);
    if (!ref.mounted) return;
    state = next;
  }

  Future<SessionFeedbackDto> submitFeedback({
    required String sessionId,
    required int stars,
    String? comment,
  }) async {
    final repo = ref.read(schedulingRepositoryProvider);
    try {
      final feedback = await repo.submitFeedback(
        sessionId: sessionId,
        stars: stars,
        comment: comment,
      );
      if (ref.mounted) {
        final current = state.asData?.value;
        if (current != null) {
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
        await _syncAfterExistingFeedback(repo);
      } else if (e.code == 'FEEDBACK_WINDOW_CLOSED') {
        _removeSessionToRate(sessionId);
      }
      rethrow;
    }
  }

  Future<void> _syncAfterExistingFeedback(SchedulingRepository repo) async {
    try {
      final mine = await repo.fetchMyFeedback();
      if (!ref.mounted) return;
      final current = state.asData?.value;
      if (current == null) return;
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
    } catch (_) {
      // Giữ nguyên lỗi FEEDBACK_EXISTS gốc để UI báo đúng thông điệp cho học viên.
    }
  }

  void _removeSessionToRate(String sessionId) {
    if (!ref.mounted) return;
    final current = state.asData?.value;
    if (current == null) return;
    final updatedToRate = current.sessionsToRate
        .where((s) => s.id != sessionId)
        .toList(growable: false);
    state = AsyncData(current.copyWith(sessionsToRate: updatedToRate));
  }
}
