import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:url_launcher/url_launcher.dart';
import '../../../core/network/api_error.dart';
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
  bool _initialLoadScheduled = false;

  @override
  ClassroomState build() {
    ref.watch(classroomRepositoryProvider);
    ref.watch(schedulingRepositoryProvider);
    ref.watch(classroomClockProvider);
    _loadInFlight = null;
    _initialLoadScheduled = false;

    if (!_initialLoadScheduled) {
      _initialLoadScheduled = true;
      Future.microtask(load);
    }
    return const ClassroomLoading();
  }

  Future<void> load() => _execute(showLoading: true);

  Future<void> retry() => _execute(showLoading: true);

  Future<void> refreshSilently() => _execute(showLoading: false);

  Future<void> _execute({required bool showLoading}) {
    if (_loadInFlight != null) return _loadInFlight!;
    if (showLoading && state is! ClassroomLoading) {
      state = const ClassroomLoading();
    }

    final future = () async {
      final classroomRepo = ref.read(classroomRepositoryProvider);
      final schedulingRepo = ref.read(schedulingRepositoryProvider);
      final clock = ref.read(classroomClockProvider);

      try {
        final joinInfo = await classroomRepo.joinSession(sessionId);
        SessionDto? session;
        try {
          session = await schedulingRepo.fetchSession(sessionId);
        } catch (_) {
          // Không chặn luồng vào phòng nếu tải phụ trạng thái điểm danh thất bại.
        }
        if (!ref.mounted) return;
        state = ClassroomJoined(joinInfo: joinInfo, session: session);
      } on ApiError catch (e) {
        if (e.status == 403 && e.code == 'ROOM_NOT_OPEN') {
          try {
            final session = await schedulingRepo.fetchSession(sessionId);
            final nowUtc = clock().toUtc();
            if (!ref.mounted) return;
            if (session.status == SessionStatus.booked &&
                session.startsAt.toUtc().isAfter(nowUtc)) {
              state = ClassroomWaiting(session: session);
              return;
            }
          } catch (_) {
            // Rơi về lỗi ROOM_NOT_OPEN gốc nếu không đọc được buổi học.
          }
        }
        if (!ref.mounted) return;
        state = ClassroomError(error: e);
      } catch (_) {
        if (!ref.mounted) return;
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
