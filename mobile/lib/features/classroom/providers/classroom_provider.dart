import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:url_launcher/url_launcher.dart';
import '../../../core/network/api_error.dart';
import '../../auth/providers/auth_provider.dart';
import '../../scheduling/data/scheduling_repository.dart';
import '../../scheduling/models/scheduling_models.dart';
import '../data/classroom_repository.dart';
import '../models/join_info_dto.dart';

typedef ClassroomUrlLauncher = Future<bool> Function(Uri uri);

final classroomClockProvider = Provider<DateTime Function()>(
  (ref) => () => DateTime.now().toUtc(),
);

final classroomUrlLauncherProvider = Provider<ClassroomUrlLauncher>(
  (ref) => (uri) => launchUrl(uri, mode: LaunchMode.externalApplication),
);

sealed class ClassroomState {
  const ClassroomState();
}

class ClassroomLoading extends ClassroomState {
  const ClassroomLoading();
}

class ClassroomJoined extends ClassroomState {
  const ClassroomJoined({required this.joinInfo, this.session});

  final JoinInfoDto joinInfo;
  final SessionDto? session;
}

class ClassroomWaiting extends ClassroomState {
  const ClassroomWaiting({required this.session});

  final SessionDto session;
}

class ClassroomError extends ClassroomState {
  const ClassroomError({required this.error});

  final ApiError error;
}

final classroomProvider = NotifierProvider.autoDispose
    .family<ClassroomNotifier, ClassroomState, String>(
      ClassroomNotifier.new,
      retry: (_, _) => null,
    );

class ClassroomNotifier extends Notifier<ClassroomState> {
  ClassroomNotifier(this.sessionId);

  final String sessionId;
  Future<void>? _loadInFlight;
  Future<void>? _attendanceRefreshInFlight;
  int _generation = 0;

  @override
  ClassroomState build() {
    final userId = ref.watch(authProvider.select((s) => s.user?.id));
    ref.watch(classroomRepositoryProvider);
    ref.watch(schedulingRepositoryProvider);
    ref.watch(classroomClockProvider);
    _generation++;
    _loadInFlight = null;
    _attendanceRefreshInFlight = null;

    if (userId == null || userId.isEmpty) {
      return const ClassroomLoading();
    }

    final gen = _generation;
    Future.microtask(() {
      if (!ref.mounted || gen != _generation) return;
      load();
    });
    return const ClassroomLoading();
  }

  Future<void> load() => _execute(showLoading: true);

  Future<void> retry() => _execute(showLoading: true);

  Future<void> refreshSilently() => _execute(showLoading: false);

  /// Chỉ tải lại thông tin buổi học để cập nhật điểm danh mà không gọi lại `POST /sessions/{id}/join`.
  Future<void> refreshAttendance() {
    if (!ref.mounted) return Future.value();
    final userId = ref.read(authProvider).user?.id;
    if (userId == null || userId.isEmpty) return Future.value();
    if (state is! ClassroomJoined) return Future.value();
    if (_attendanceRefreshInFlight != null) return _attendanceRefreshInFlight!;

    final gen = _generation;
    final future = () async {
      final schedulingRepo = ref.read(schedulingRepositoryProvider);
      try {
        final session = await schedulingRepo.fetchSession(sessionId);
        if (!ref.mounted || gen != _generation) return;
        final current = state;
        if (current is ClassroomJoined) {
          state = ClassroomJoined(joinInfo: current.joinInfo, session: session);
        }
      } catch (_) {
        // Giữ nguyên trạng thái ClassroomJoined hiện tại nếu cập nhật điểm danh thất bại.
      }
    }();

    _attendanceRefreshInFlight = future;
    return future.whenComplete(() {
      if (identical(_attendanceRefreshInFlight, future)) {
        _attendanceRefreshInFlight = null;
      }
    });
  }

  Future<void> _execute({required bool showLoading}) {
    if (!ref.mounted) return Future.value();
    final userId = ref.read(authProvider).user?.id;
    if (userId == null || userId.isEmpty) return Future.value();
    if (_loadInFlight != null) return _loadInFlight!;

    final gen = _generation;
    if (showLoading && state is! ClassroomLoading) {
      state = const ClassroomLoading();
    }

    final future = () async {
      final classroomRepo = ref.read(classroomRepositoryProvider);
      final schedulingRepo = ref.read(schedulingRepositoryProvider);
      final clock = ref.read(classroomClockProvider);

      try {
        final joinInfo = await classroomRepo.joinSession(sessionId);
        if (!ref.mounted || gen != _generation) return;
        SessionDto? session;
        try {
          session = await schedulingRepo.fetchSession(sessionId);
        } catch (_) {
          // Không chặn luồng vào phòng nếu tải phụ trạng thái điểm danh thất bại.
        }
        if (!ref.mounted || gen != _generation) return;
        state = ClassroomJoined(joinInfo: joinInfo, session: session);
      } on ApiError catch (e) {
        if (!ref.mounted || gen != _generation) return;
        if (e.status == 403 && e.code == 'ROOM_NOT_OPEN') {
          try {
            final session = await schedulingRepo.fetchSession(sessionId);
            if (!ref.mounted || gen != _generation) return;
            final nowUtc = clock().toUtc();
            if (session.status == SessionStatus.booked &&
                session.startsAt.toUtc().isAfter(nowUtc)) {
              state = ClassroomWaiting(session: session);
              return;
            }
          } catch (_) {
            // Rơi về lỗi ROOM_NOT_OPEN gốc nếu không đọc được buổi học.
          }
        }
        if (!ref.mounted || gen != _generation) return;
        state = ClassroomError(error: e);
      } catch (_) {
        if (!ref.mounted || gen != _generation) return;
        state = const ClassroomError(
          error: ApiError(
            status: 0,
            code: 'INTERNAL_ERROR',
            message: 'Không thể tải thông tin phòng học. Vui lòng thử lại.',
          ),
        );
      }
    }();

    _loadInFlight = future;
    return future.whenComplete(() {
      if (identical(_loadInFlight, future)) {
        _loadInFlight = null;
      }
    });
  }
}
