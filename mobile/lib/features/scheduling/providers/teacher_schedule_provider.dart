import 'dart:async';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../auth/providers/auth_provider.dart';
import '../../learning/providers/learning_providers.dart';
import '../data/scheduling_repository.dart';
import '../models/scheduling_models.dart';
import 'student_home_provider.dart';

const int kTeacherSchedulePageSize = 200;

class TeacherScheduleData {
  const TeacherScheduleData({
    required this.allSessions,
    required this.upcomingSessions,
    required this.pendingOutcomeSessions,
    required this.historySessions,
    required this.loadedPages,
    required this.hasMoreSessions,
    this.isLoadingMore = false,
  });

  const TeacherScheduleData.empty()
    : allSessions = const [],
      upcomingSessions = const [],
      pendingOutcomeSessions = const [],
      historySessions = const [],
      loadedPages = 0,
      hasMoreSessions = false,
      isLoadingMore = false;

  final List<SessionDto> allSessions;
  final List<SessionDto> upcomingSessions;
  final List<SessionDto> pendingOutcomeSessions;
  final List<SessionDto> historySessions;
  final int loadedPages;
  final bool hasMoreSessions;
  final bool isLoadingMore;

  SessionDto? sessionById(String id) {
    for (final session in allSessions) {
      if (session.id == id) return session;
    }
    return null;
  }

  TeacherScheduleData copyWith({
    List<SessionDto>? allSessions,
    List<SessionDto>? upcomingSessions,
    List<SessionDto>? pendingOutcomeSessions,
    List<SessionDto>? historySessions,
    int? loadedPages,
    bool? hasMoreSessions,
    bool? isLoadingMore,
  }) {
    return TeacherScheduleData(
      allSessions: allSessions ?? this.allSessions,
      upcomingSessions: upcomingSessions ?? this.upcomingSessions,
      pendingOutcomeSessions:
          pendingOutcomeSessions ?? this.pendingOutcomeSessions,
      historySessions: historySessions ?? this.historySessions,
      loadedPages: loadedPages ?? this.loadedPages,
      hasMoreSessions: hasMoreSessions ?? this.hasMoreSessions,
      isLoadingMore: isLoadingMore ?? this.isLoadingMore,
    );
  }
}

final teacherScheduleProvider =
    AsyncNotifierProvider.autoDispose<
      TeacherScheduleNotifier,
      TeacherScheduleData
    >(
      TeacherScheduleNotifier.new,
      retry: (_, _) => null,
    );

class TeacherScheduleNotifier extends AsyncNotifier<TeacherScheduleData> {
  Future<bool>? _refreshInFlight;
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
  Future<TeacherScheduleData> build() {
    _generation++;
    _bumpDataEpoch(clearRefresh: true);

    final userId = ref.watch(authProvider.select((s) => s.user?.id));
    final repo = ref.watch(schedulingRepositoryProvider);
    final clock = ref.watch(schedulingClockProvider);

    if (userId == null || userId.isEmpty) {
      return Future.value(const TeacherScheduleData.empty());
    }

    final initialFuture = _load(repo: repo, clock: clock, teacherId: userId);
    final tracking = initialFuture.then<bool>(
      (_) => true,
      onError: (Object _) => false,
    );
    _refreshInFlight = tracking;
    tracking.whenComplete(() {
      if (identical(_refreshInFlight, tracking)) {
        _refreshInFlight = null;
      }
    });
    return initialFuture;
  }

  Future<TeacherScheduleData> _load({
    required SchedulingRepository repo,
    required DateTime Function() clock,
    required String teacherId,
  }) async {
    final now = clock().toUtc();

    // Tải riêng buổi BOOKED tương lai để không bị đẩy sang trang sau khi lịch sử >= 200 buổi.
    // Dùng Future.wait để giữ nguyên ApiError đầu tiên thay vì bị bọc trong ParallelWaitError.
    final results = await Future.wait<dynamic>([
      repo.fetchSessions(
        teacherId: teacherId,
        page: 0,
        size: kTeacherSchedulePageSize,
      ),
      repo.fetchSessions(
        outcomePending: true,
        page: 0,
        size: kTeacherSchedulePageSize,
      ),
      repo.fetchSessions(
        teacherId: teacherId,
        status: SessionStatus.booked,
        from: now,
        page: 0,
        size: kTeacherSchedulePageSize,
      ),
    ]);

    final fetchedPage0 = results[0] as List<SessionDto>;
    final pendingRaw = results[1] as List<SessionDto>;
    final upcomingBooked = results[2] as List<SessionDto>;

    final allSessions = _dedupeSessions([
      ...pendingRaw,
      ...upcomingBooked,
      ...fetchedPage0,
    ]);
    final pendingIds = {for (final s in pendingRaw) s.id};
    final partitioned = _partitionSessions(
      allSessions,
      pendingIds: pendingIds,
      nowUtc: now,
    );

    return TeacherScheduleData(
      allSessions: List<SessionDto>.unmodifiable(allSessions),
      upcomingSessions: partitioned.upcoming,
      pendingOutcomeSessions: partitioned.pending,
      historySessions: partitioned.history,
      loadedPages: 1,
      hasMoreSessions: fetchedPage0.length >= kTeacherSchedulePageSize,
      isLoadingMore: false,
    );
  }

  Future<bool> retry() {
    if (_refreshInFlight != null) return _refreshInFlight!;
    state = const AsyncLoading();
    return _runRefresh();
  }

  Future<bool> refresh() {
    if (_refreshInFlight != null) return _refreshInFlight!;
    if (state.hasError) {
      state = const AsyncLoading();
    }
    return _runRefresh();
  }

  Future<bool> _runRefresh() {
    final generation = _generation;
    _bumpDataEpoch();
    final epoch = _dataEpoch;
    final future = () async {
      final userId = ref.read(authProvider).user?.id;
      if (userId == null || userId.isEmpty) {
        if (!ref.mounted || generation != _generation || epoch != _dataEpoch) {
          return false;
        }
        state = const AsyncData(TeacherScheduleData.empty());
        return true;
      }
      final repo = ref.read(schedulingRepositoryProvider);
      final clock = ref.read(schedulingClockProvider);
      final next = await AsyncValue.guard(
        () => _load(repo: repo, clock: clock, teacherId: userId),
      );
      if (!ref.mounted || generation != _generation || epoch != _dataEpoch) {
        return false;
      }
      // Giữ lại dữ liệu cũ khi refresh nền gặp lỗi mạng tạm thời.
      if (next.hasError && state.hasValue) {
        final existing = state.asData?.value;
        if (existing != null && existing.isLoadingMore) {
          state = AsyncData(existing.copyWith(isLoadingMore: false));
        }
        return false;
      }
      state = next;
      return !next.hasError;
    }();
    _refreshInFlight = future;
    return future.whenComplete(() {
      if (identical(_refreshInFlight, future)) {
        _refreshInFlight = null;
      }
    });
  }

  Future<void> loadMoreSessions() async {
    if (_refreshInFlight != null) {
      await _refreshInFlight!;
      return;
    }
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
          teacherId: userId,
          page: nextPageIndex,
          size: kTeacherSchedulePageSize,
        );
        if (!ref.mounted || generation != _generation || epoch != _dataEpoch) {
          return;
        }
        final latest = state.asData?.value;
        if (latest == null) return;
        final merged = _dedupeSessions([...latest.allSessions, ...nextPage]);
        final pendingIds = {
          for (final s in latest.pendingOutcomeSessions) s.id,
        };
        final partitioned = _partitionSessions(
          merged,
          pendingIds: pendingIds,
          nowUtc: clock().toUtc(),
        );
        state = AsyncData(
          latest.copyWith(
            allSessions: List<SessionDto>.unmodifiable(merged),
            upcomingSessions: partitioned.upcoming,
            pendingOutcomeSessions: partitioned.pending,
            historySessions: partitioned.history,
            loadedPages: nextPageIndex + 1,
            hasMoreSessions: nextPage.length >= kTeacherSchedulePageSize,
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

  Future<SessionDto> recordOutcome({
    required String sessionId,
    required SessionStatus outcome,
    String? note,
  }) async {
    final userId = ref.read(authProvider).user?.id;
    if (userId == null || userId.isEmpty) {
      throw StateError('Chưa đăng nhập.');
    }
    final generation = _generation;
    final repo = ref.read(schedulingRepositoryProvider);
    final clock = ref.read(schedulingClockProvider);

    final updated = await repo.recordOutcome(
      sessionId: sessionId,
      outcome: outcome,
      note: note,
    );
    if (!ref.mounted || generation != _generation) return updated;

    _applyOptimisticSessionUpdate(updated, clock().toUtc());
    if (outcome == SessionStatus.completed ||
        updated.status == SessionStatus.completed) {
      ref.invalidate(pendingSessionReportsProvider);
    }
    unawaited(_reloadAfterMutation(generation));
    return updated;
  }

  Future<SessionDto> cancelSession({
    required String sessionId,
    String? reason,
  }) async {
    final userId = ref.read(authProvider).user?.id;
    if (userId == null || userId.isEmpty) {
      throw StateError('Chưa đăng nhập.');
    }
    final generation = _generation;
    final repo = ref.read(schedulingRepositoryProvider);
    final clock = ref.read(schedulingClockProvider);

    final updated = await repo.cancelSession(sessionId, reason: reason);
    if (!ref.mounted || generation != _generation) return updated;

    _applyOptimisticSessionUpdate(updated, clock().toUtc());
    unawaited(_reloadAfterMutation(generation));
    return updated;
  }

  void _applyOptimisticSessionUpdate(SessionDto updated, DateTime nowUtc) {
    _bumpDataEpoch(clearRefresh: true);
    final current = state.asData?.value;
    if (current == null) return;
    final merged = _dedupeSessions([
      for (final session in current.allSessions)
        session.id == updated.id ? updated : session,
      if (current.sessionById(updated.id) == null) updated,
    ]);
    final pendingIds = {
      for (final s in current.pendingOutcomeSessions)
        if (s.id != updated.id) s.id,
    };
    final partitioned = _partitionSessions(
      merged,
      pendingIds: pendingIds,
      nowUtc: nowUtc,
    );
    state = AsyncData(
      current.copyWith(
        allSessions: List<SessionDto>.unmodifiable(merged),
        upcomingSessions: partitioned.upcoming,
        pendingOutcomeSessions: partitioned.pending,
        historySessions: partitioned.history,
        isLoadingMore: false,
      ),
    );
  }

  Future<bool> _reloadAfterMutation(int generation) {
    _bumpDataEpoch(clearRefresh: true);
    final epoch = _dataEpoch;
    final future = () async {
      try {
        final userId = ref.read(authProvider).user?.id;
        if (userId == null || userId.isEmpty) return false;
        final repo = ref.read(schedulingRepositoryProvider);
        final clock = ref.read(schedulingClockProvider);
        final fresh = await _load(repo: repo, clock: clock, teacherId: userId);
        if (!ref.mounted || generation != _generation || epoch != _dataEpoch) {
          return false;
        }
        state = AsyncData(fresh);
        return true;
      } catch (_) {
        // Giữ cập nhật lạc quan sau khi ghi thành công để không báo lỗi giả.
        return false;
      }
    }();
    _refreshInFlight = future;
    return future.whenComplete(() {
      if (identical(_refreshInFlight, future)) {
        _refreshInFlight = null;
      }
    });
  }
}

List<SessionDto> _dedupeSessions(List<SessionDto> sessions) {
  final byId = <String, SessionDto>{};
  for (final session in sessions) {
    byId[session.id] = session;
  }
  return byId.values.toList(growable: false);
}

({
  List<SessionDto> upcoming,
  List<SessionDto> pending,
  List<SessionDto> history,
})
_partitionSessions(
  List<SessionDto> allSessions, {
  required Set<String> pendingIds,
  required DateTime nowUtc,
}) {
  final upcoming = <SessionDto>[];
  final pending = <SessionDto>[];
  final history = <SessionDto>[];

  // Lấy trực tiếp từ allSessions đã dedupe để pendingOutcome và sessionById không bao giờ lệch nhau.
  for (final session in allSessions) {
    final isBooked = session.status == SessionStatus.booked;
    final ended = !session.endsAt.toUtc().isAfter(nowUtc);
    if (isBooked && (pendingIds.contains(session.id) || ended)) {
      pending.add(session);
    } else if (isBooked) {
      upcoming.add(session);
    } else {
      history.add(session);
    }
  }

  upcoming.sort((a, b) {
    final cmp = a.startsAt.compareTo(b.startsAt);
    return cmp != 0 ? cmp : a.id.compareTo(b.id);
  });
  pending.sort((a, b) {
    final cmp = a.endsAt.compareTo(b.endsAt);
    return cmp != 0 ? cmp : a.id.compareTo(b.id);
  });
  history.sort((a, b) {
    final cmp = b.startsAt.compareTo(a.startsAt);
    return cmp != 0 ? cmp : b.id.compareTo(a.id);
  });

  return (
    upcoming: List<SessionDto>.unmodifiable(upcoming),
    pending: List<SessionDto>.unmodifiable(pending),
    history: List<SessionDto>.unmodifiable(history),
  );
}
