import 'dart:math' as math;
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../../core/network/api_error.dart';
import '../../../core/utils/date_time_utils.dart';
import '../../auth/providers/auth_provider.dart';
import '../data/scheduling_repository.dart';
import '../models/scheduling_models.dart';
import 'student_home_provider.dart';

const int kSchedulePageSize = 200;

typedef SlotQuery = ({
  String enrollmentId,
  String dateString,
  String timeZone,
  int refreshToken,
});

final availableSlotsProvider =
    FutureProvider.autoDispose.family<List<SlotDto>, SlotQuery>(
      (ref, query) {
        final userId = ref.watch(authProvider.select((s) => s.user?.id));
        final repo = ref.watch(schedulingRepositoryProvider);
        if (userId == null || userId.isEmpty || query.enrollmentId.isEmpty) {
          return Future.value(const <SlotDto>[]);
        }
        final range = DateTimeUtils.zonedDayRangeIso(
          query.dateString,
          timeZone: query.timeZone,
        );
        return repo.fetchSlots(
          enrollmentId: query.enrollmentId,
          from: DateTime.parse(range.from),
          to: DateTime.parse(range.to),
        );
      },
      retry: (_, _) => null,
    );

final cancelPreviewProvider =
    FutureProvider.autoDispose.family<CancelPreviewDto?, String>(
      (ref, sessionId) {
        final userId = ref.watch(authProvider.select((s) => s.user?.id));
        final repo = ref.watch(schedulingRepositoryProvider);
        if (userId == null || userId.isEmpty || sessionId.isEmpty) {
          return Future.value(null);
        }
        return repo.previewCancelSession(sessionId);
      },
      retry: (_, _) => null,
    );

class StudentScheduleData {
  const StudentScheduleData({
    required this.activeEnrollments,
    required this.allSessions,
    required this.upcomingSessions,
    required this.historySessions,
    required this.submittedFeedbackBySessionId,
    required this.loadedPages,
    required this.hasMoreSessions,
    this.isLoadingMore = false,
  });

  const StudentScheduleData.empty()
    : activeEnrollments = const [],
      allSessions = const [],
      upcomingSessions = const [],
      historySessions = const [],
      submittedFeedbackBySessionId = const {},
      loadedPages = 0,
      hasMoreSessions = false,
      isLoadingMore = false;

  final List<EnrollmentDto> activeEnrollments;
  final List<SessionDto> allSessions;
  final List<SessionDto> upcomingSessions;
  final List<SessionDto> historySessions;
  final Map<String, SessionFeedbackDto> submittedFeedbackBySessionId;
  final int loadedPages;
  final bool hasMoreSessions;
  final bool isLoadingMore;

  SessionDto? sessionById(String id) {
    for (final session in allSessions) {
      if (session.id == id) return session;
    }
    return null;
  }

  StudentScheduleData copyWith({
    List<EnrollmentDto>? activeEnrollments,
    List<SessionDto>? allSessions,
    List<SessionDto>? upcomingSessions,
    List<SessionDto>? historySessions,
    Map<String, SessionFeedbackDto>? submittedFeedbackBySessionId,
    int? loadedPages,
    bool? hasMoreSessions,
    bool? isLoadingMore,
  }) {
    return StudentScheduleData(
      activeEnrollments: activeEnrollments ?? this.activeEnrollments,
      allSessions: allSessions ?? this.allSessions,
      upcomingSessions: upcomingSessions ?? this.upcomingSessions,
      historySessions: historySessions ?? this.historySessions,
      submittedFeedbackBySessionId:
          submittedFeedbackBySessionId ?? this.submittedFeedbackBySessionId,
      loadedPages: loadedPages ?? this.loadedPages,
      hasMoreSessions: hasMoreSessions ?? this.hasMoreSessions,
      isLoadingMore: isLoadingMore ?? this.isLoadingMore,
    );
  }
}

final studentScheduleProvider =
    AsyncNotifierProvider.autoDispose<
      StudentScheduleNotifier,
      StudentScheduleData
    >(
      StudentScheduleNotifier.new,
      retry: (_, _) => null,
    );

class StudentScheduleNotifier extends AsyncNotifier<StudentScheduleData> {
  Future<void>? _refreshInFlight;
  Future<void>? _loadMoreInFlight;
  int _generation = 0;
  // Tách riêng với _generation để refresh/mutation cũ không ghi đè dữ liệu mới hoặc làm nhảy trang.
  int _dataEpoch = 0;

  void _bumpDataEpoch({bool clearRefresh = false}) {
    _dataEpoch++;
    _loadMoreInFlight = null;
    if (clearRefresh) {
      _refreshInFlight = null;
    }
  }

  @override
  Future<StudentScheduleData> build() {
    _generation++;
    _bumpDataEpoch(clearRefresh: true);

    final userId = ref.watch(authProvider.select((s) => s.user?.id));
    final repo = ref.watch(schedulingRepositoryProvider);
    final clock = ref.watch(schedulingClockProvider);

    if (userId == null || userId.isEmpty) {
      return Future.value(const StudentScheduleData.empty());
    }
    final initialFuture = _load(repo: repo, clock: clock, studentId: userId);
    final tracking = initialFuture.then<void>((_) {}, onError: (Object _) {});
    _refreshInFlight = tracking;
    tracking.whenComplete(() {
      if (identical(_refreshInFlight, tracking)) {
        _refreshInFlight = null;
      }
    });
    return initialFuture;
  }

  Future<StudentScheduleData> _load({
    required SchedulingRepository repo,
    required DateTime Function() clock,
    required String studentId,
  }) async {
    final now = clock().toUtc();

    // Tải riêng buổi BOOKED tương lai vì BE sort startsAt ASC (dễ bị đẩy sang trang sau khi >= 200 buổi cũ).
    // Giữ nguyên ApiError đầu tiên thay vì bị bọc trong ParallelWaitError.
    final results = await Future.wait<dynamic>([
      repo.fetchEnrollments(
        studentId: studentId,
        status: EnrollmentStatus.active,
      ),
      repo.fetchSessions(
        studentId: studentId,
        page: 0,
        size: kSchedulePageSize,
      ),
      repo.fetchMyFeedback(),
      repo.fetchSessions(
        studentId: studentId,
        status: SessionStatus.booked,
        from: now,
        page: 0,
        size: kSchedulePageSize,
      ),
    ]);

    final enrollments = results[0] as List<EnrollmentDto>;
    final fetchedSessions = results[1] as List<SessionDto>;
    final mine = results[2] as List<SessionFeedbackDto>;
    final upcomingBooked = results[3] as List<SessionDto>;

    final activeEnrollments = enrollments
        .where((e) => e.isActive)
        .toList(growable: false);
    final deduped = _dedupeSessions([...upcomingBooked, ...fetchedSessions]);
    final split = _splitSessions(deduped, now);
    final feedbackMap = <String, SessionFeedbackDto>{
      for (final feedback in mine) feedback.sessionId: feedback,
    };

    return StudentScheduleData(
      activeEnrollments: List<EnrollmentDto>.unmodifiable(activeEnrollments),
      allSessions: List<SessionDto>.unmodifiable(deduped),
      upcomingSessions: split.upcoming,
      historySessions: split.history,
      submittedFeedbackBySessionId:
          Map<String, SessionFeedbackDto>.unmodifiable(feedbackMap),
      loadedPages: 1,
      hasMoreSessions: fetchedSessions.length >= kSchedulePageSize,
      isLoadingMore: false,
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
    _bumpDataEpoch();
    final epoch = _dataEpoch;
    final future = () async {
      final userId = ref.read(authProvider).user?.id;
      if (userId == null || userId.isEmpty) {
        if (!ref.mounted || generation != _generation || epoch != _dataEpoch) {
          return;
        }
        state = const AsyncData(StudentScheduleData.empty());
        return;
      }
      final repo = ref.read(schedulingRepositoryProvider);
      final clock = ref.read(schedulingClockProvider);
      final next = await AsyncValue.guard(
        () => _load(repo: repo, clock: clock, studentId: userId),
      );
      if (!ref.mounted || generation != _generation || epoch != _dataEpoch) {
        return;
      }
      if (next.hasError && state.hasValue) {
        final existing = state.asData?.value;
        if (existing != null && existing.isLoadingMore) {
          state = AsyncData(existing.copyWith(isLoadingMore: false));
        }
        return;
      }
      state = next;
      // Trang chủ hiện cùng buổi học nên phải mới theo; mất mạng thì giữ nguyên.
      if (!next.hasError) ref.invalidate(studentHomeProvider);
    }();
    _refreshInFlight = future;
    return future.whenComplete(() {
      if (identical(_refreshInFlight, future)) {
        _refreshInFlight = null;
      }
    });
  }

  Future<void> loadMoreSessions() async {
    if (_refreshInFlight != null) return _refreshInFlight!;
    if (_loadMoreInFlight != null) return _loadMoreInFlight!;
    final userId = ref.read(authProvider).user?.id;
    final current = state.asData?.value;
    if (userId == null ||
        userId.isEmpty ||
        current == null ||
        !current.hasMoreSessions) {
      return;
    }

    final generation = _generation;
    final epoch = _dataEpoch;
    final repo = ref.read(schedulingRepositoryProvider);
    final clock = ref.read(schedulingClockProvider);
    final nextPageIndex = current.loadedPages;

    final future = () async {
      state = AsyncData(current.copyWith(isLoadingMore: true));
      try {
        final nextPage = await repo.fetchSessions(
          studentId: userId,
          page: nextPageIndex,
          size: kSchedulePageSize,
        );
        if (!ref.mounted || generation != _generation || epoch != _dataEpoch) {
          return;
        }
        final latest = state.asData?.value;
        if (latest == null) return;
        final merged = _dedupeSessions([...latest.allSessions, ...nextPage]);
        final split = _splitSessions(merged, clock().toUtc());
        state = AsyncData(
          latest.copyWith(
            allSessions: List<SessionDto>.unmodifiable(merged),
            upcomingSessions: split.upcoming,
            historySessions: split.history,
            loadedPages: nextPageIndex + 1,
            hasMoreSessions: nextPage.length >= kSchedulePageSize,
            isLoadingMore: false,
          ),
        );
      } catch (_) {
        if (!ref.mounted || generation != _generation || epoch != _dataEpoch) {
          return;
        }
        final latest = state.asData?.value;
        if (latest != null) {
          state = AsyncData(latest.copyWith(isLoadingMore: false));
        }
        rethrow;
      }
    }();

    _loadMoreInFlight = future;
    return future.whenComplete(() {
      if (identical(_loadMoreInFlight, future)) {
        _loadMoreInFlight = null;
      }
    });
  }

  Future<SessionDto> bookSession({
    required String enrollmentId,
    required DateTime startsAt,
  }) async {
    final generation = _generation;
    final repo = ref.read(schedulingRepositoryProvider);
    final clock = ref.read(schedulingClockProvider);

    final created = await repo.bookSession(
      enrollmentId: enrollmentId,
      startsAt: startsAt,
    );
    if (!ref.mounted || generation != _generation) return created;

    _bumpDataEpoch(clearRefresh: true);
    final current = state.asData?.value;
    if (current != null) {
      final merged = _dedupeSessions([...current.allSessions, created]);
      final split = _splitSessions(merged, clock().toUtc());
      final updatedEnrollments = current.activeEnrollments
          .map(
            (e) => e.id == enrollmentId
                ? _copyEnrollmentWithDelta(
                    e,
                    reservedDelta: 1,
                    remainingDelta: -1,
                  )
                : e,
          )
          .toList(growable: false);
      state = AsyncData(
        current.copyWith(
          activeEnrollments: List<EnrollmentDto>.unmodifiable(
            updatedEnrollments,
          ),
          allSessions: List<SessionDto>.unmodifiable(merged),
          upcomingSessions: split.upcoming,
          historySessions: split.history,
          isLoadingMore: false,
        ),
      );
    }

    ref.invalidate(studentHomeProvider);
    await _reloadAfterMutation(generation);
    return created;
  }

  Future<SessionDto> cancelSession({
    required String sessionId,
    String? reason,
  }) async {
    final generation = _generation;
    final repo = ref.read(schedulingRepositoryProvider);
    final clock = ref.read(schedulingClockProvider);

    final updated = await repo.cancelSession(sessionId, reason: reason);
    if (!ref.mounted || generation != _generation) return updated;

    _bumpDataEpoch(clearRefresh: true);
    final current = state.asData?.value;
    if (current != null) {
      final merged = _dedupeSessions([
        for (final session in current.allSessions)
          session.id == sessionId ? updated : session,
        if (current.sessionById(sessionId) == null) updated,
      ]);
      final split = _splitSessions(merged, clock().toUtc());
      final updatedEnrollments = current.activeEnrollments
          .map((e) {
            if (e.id != updated.enrollmentId) return e;
            if (updated.status == SessionStatus.cancelledOnTime) {
              return _copyEnrollmentWithDelta(
                e,
                reservedDelta: -1,
                remainingDelta: 1,
              );
            }
            if (updated.status == SessionStatus.cancelledLate) {
              return _copyEnrollmentWithDelta(
                e,
                reservedDelta: -1,
                consumedDelta: 1,
              );
            }
            return e;
          })
          .toList(growable: false);
      state = AsyncData(
        current.copyWith(
          activeEnrollments: List<EnrollmentDto>.unmodifiable(
            updatedEnrollments,
          ),
          allSessions: List<SessionDto>.unmodifiable(merged),
          upcomingSessions: split.upcoming,
          historySessions: split.history,
          isLoadingMore: false,
        ),
      );
    }

    ref.invalidate(studentHomeProvider);
    await _reloadAfterMutation(generation);
    return updated;
  }

  Future<SessionDto> rescheduleSession({
    required String sessionId,
    required DateTime newStartsAt,
  }) async {
    final generation = _generation;
    final repo = ref.read(schedulingRepositoryProvider);
    final clock = ref.read(schedulingClockProvider);

    final next = await repo.rescheduleSession(
      sessionId: sessionId,
      newStartsAt: newStartsAt,
    );
    if (!ref.mounted || generation != _generation) return next;

    _bumpDataEpoch(clearRefresh: true);
    final current = state.asData?.value;
    if (current != null) {
      final merged = _dedupeSessions([
        for (final session in current.allSessions)
          session.id == sessionId
              ? session.copyWith(status: SessionStatus.cancelledOnTime)
              : session,
        next,
      ]);
      final split = _splitSessions(merged, clock().toUtc());
      state = AsyncData(
        current.copyWith(
          allSessions: List<SessionDto>.unmodifiable(merged),
          upcomingSessions: split.upcoming,
          historySessions: split.history,
          isLoadingMore: false,
        ),
      );
    }

    ref.invalidate(studentHomeProvider);
    await _reloadAfterMutation(generation);
    return next;
  }

  Future<SessionFeedbackDto> submitFeedback({
    required String sessionId,
    required int stars,
    String? comment,
  }) async {
    final generation = _generation;
    final repo = ref.read(schedulingRepositoryProvider);
    try {
      final feedback = await repo.submitFeedback(
        sessionId: sessionId,
        stars: stars,
        comment: comment,
      );
      if (ref.mounted && generation == _generation) {
        final current = state.asData?.value;
        if (current != null) {
          final updatedMap = Map<String, SessionFeedbackDto>.of(
            current.submittedFeedbackBySessionId,
          )..[feedback.sessionId] = feedback;
          state = AsyncData(
            current.copyWith(
              submittedFeedbackBySessionId:
                  Map<String, SessionFeedbackDto>.unmodifiable(updatedMap),
            ),
          );
        }
        ref.invalidate(studentHomeProvider);
      }
      return feedback;
    } on ApiError catch (e) {
      if (e.code == 'FEEDBACK_EXISTS') {
        await _syncAfterExistingFeedback(repo, generation);
      }
      rethrow;
    }
  }

  Future<void> _reloadAfterMutation(int generation) {
    _bumpDataEpoch(clearRefresh: true);
    final epoch = _dataEpoch;
    final future = () async {
      try {
        final userId = ref.read(authProvider).user?.id;
        if (userId == null || userId.isEmpty) return;
        final repo = ref.read(schedulingRepositoryProvider);
        final clock = ref.read(schedulingClockProvider);
        final fresh = await _load(repo: repo, clock: clock, studentId: userId);
        if (!ref.mounted || generation != _generation || epoch != _dataEpoch) {
          return;
        }
        state = AsyncData(fresh);
      } catch (_) {
        // Giữ cập nhật lạc quan sau khi ghi thành công để không báo lỗi giả.
      }
    }();
    _refreshInFlight = future;
    return future.whenComplete(() {
      if (identical(_refreshInFlight, future)) {
        _refreshInFlight = null;
      }
    });
  }

  Future<void> _syncAfterExistingFeedback(
    SchedulingRepository repo,
    int generation,
  ) async {
    try {
      final mine = await repo.fetchMyFeedback();
      if (!ref.mounted || generation != _generation) return;
      final current = state.asData?.value;
      if (current == null) return;
      final updatedMap = <String, SessionFeedbackDto>{
        for (final feedback in mine) feedback.sessionId: feedback,
      };
      state = AsyncData(
        current.copyWith(
          submittedFeedbackBySessionId:
              Map<String, SessionFeedbackDto>.unmodifiable(updatedMap),
        ),
      );
      ref.invalidate(studentHomeProvider);
    } catch (_) {
      // Giữ nguyên lỗi FEEDBACK_EXISTS gốc để UI báo đúng thông điệp.
    }
  }
}

EnrollmentDto _copyEnrollmentWithDelta(
  EnrollmentDto e, {
  int reservedDelta = 0,
  int consumedDelta = 0,
  int remainingDelta = 0,
}) {
  return EnrollmentDto(
    id: e.id,
    studentId: e.studentId,
    teacherId: e.teacherId,
    packageId: e.packageId,
    sessionsTotal: e.sessionsTotal,
    sessionsReserved: math.max(0, e.sessionsReserved + reservedDelta),
    sessionsConsumed: math.max(0, e.sessionsConsumed + consumedDelta),
    sessionsRemaining: math.max(0, e.sessionsRemaining + remainingDelta),
    sessionMinutes: e.sessionMinutes,
    priceVnd: e.priceVnd,
    activatedAt: e.activatedAt,
    expiresAt: e.expiresAt,
    status: e.status,
    source: e.source,
    durationMonths: e.durationMonths,
    version: e.version,
  );
}

List<SessionDto> _dedupeSessions(List<SessionDto> sessions) {
  final byId = <String, SessionDto>{};
  for (final session in sessions) {
    byId[session.id] = session;
  }
  return byId.values.toList(growable: false);
}

({List<SessionDto> upcoming, List<SessionDto> history}) _splitSessions(
  List<SessionDto> sessions,
  DateTime nowUtc,
) {
  final upcoming = <SessionDto>[];
  final history = <SessionDto>[];

  for (final session in sessions) {
    if (session.status == SessionStatus.booked &&
        session.endsAt.toUtc().isAfter(nowUtc)) {
      upcoming.add(session);
    } else {
      history.add(session);
    }
  }

  upcoming.sort((a, b) {
    final cmp = a.startsAt.compareTo(b.startsAt);
    return cmp != 0 ? cmp : a.id.compareTo(b.id);
  });
  history.sort((a, b) {
    final cmp = b.startsAt.compareTo(a.startsAt);
    return cmp != 0 ? cmp : b.id.compareTo(a.id);
  });

  return (
    upcoming: List<SessionDto>.unmodifiable(upcoming),
    history: List<SessionDto>.unmodifiable(history),
  );
}
