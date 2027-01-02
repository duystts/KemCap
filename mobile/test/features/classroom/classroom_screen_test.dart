import 'dart:async';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:kemcap_mobile/core/config/env.dart';
import 'package:kemcap_mobile/core/network/api_error.dart';
import 'package:kemcap_mobile/core/theme/app_theme.dart';
import 'package:kemcap_mobile/features/auth/models/user_summary.dart';
import 'package:kemcap_mobile/features/auth/providers/auth_provider.dart';
import 'package:kemcap_mobile/features/classroom/data/classroom_repository.dart';
import 'package:kemcap_mobile/features/classroom/models/join_info_dto.dart';
import 'package:kemcap_mobile/features/classroom/presentation/classroom_screen.dart';
import 'package:kemcap_mobile/features/classroom/providers/classroom_provider.dart';
import 'package:kemcap_mobile/features/scheduling/data/scheduling_repository.dart';
import 'package:kemcap_mobile/features/scheduling/models/scheduling_models.dart';
import 'package:material_ui/material_ui.dart';

class _FakeAuthNotifier extends AuthNotifier {
  _FakeAuthNotifier(this._initial);

  final AuthState _initial;

  @override
  AuthState build() => _initial;

  void setAuthState(AuthState next) => state = next;
}

class _FakeClassroomRepository extends ClassroomRepository {
  _FakeClassroomRepository(this.onJoin) : super(Dio());

  final Future<JoinInfoDto> Function(String sessionId) onJoin;
  int calls = 0;

  @override
  Future<JoinInfoDto> joinSession(String sessionId) {
    calls++;
    return onJoin(sessionId);
  }
}

class _FakeSchedulingRepository extends SchedulingRepository {
  _FakeSchedulingRepository(this.onFetchSession) : super(Dio());

  final Future<SessionDto> Function(String sessionId) onFetchSession;
  int calls = 0;

  @override
  Future<SessionDto> fetchSession(String sessionId) {
    calls++;
    return onFetchSession(sessionId);
  }
}

SessionDto _makeSession({
  required DateTime startsAt,
  required DateTime endsAt,
  SessionStatus status = SessionStatus.booked,
  DateTime? studentJoinedAt,
  DateTime? teacherJoinedAt,
}) {
  return SessionDto(
    id: 'ses-1',
    enrollmentId: 'en-1',
    teacherId: 't-1',
    studentId: 's-1',
    startsAt: startsAt,
    endsAt: endsAt,
    status: status,
    version: 1,
    studentJoinedAt: studentJoinedAt,
    teacherJoinedAt: teacherJoinedAt,
  );
}

void main() {
  const studentUser = UserSummary(
    id: 's-1',
    email: 'student1@demo.local',
    fullName: 'Nguyễn Minh Anh',
    role: UserRole.student,
    timezone: 'Asia/Ho_Chi_Minh',
    consentRequired: false,
    currentPolicyVersion: '2026-12',
  );

  Widget buildApp({
    Key? key,
    required _FakeClassroomRepository classroomRepo,
    required _FakeSchedulingRepository schedulingRepo,
    required DateTime Function() clock,
    ClassroomUrlLauncher? launcher,
  }) {
    return ProviderScope(
      key: key,
      overrides: [
        authProvider.overrideWith(
          () => _FakeAuthNotifier(
            const AuthState(user: studentUser, isInitialized: true),
          ),
        ),
        classroomRepositoryProvider.overrideWithValue(classroomRepo),
        schedulingRepositoryProvider.overrideWithValue(schedulingRepo),
        classroomClockProvider.overrideWithValue(clock),
        if (launcher != null)
          classroomUrlLauncherProvider.overrideWithValue(launcher),
      ],
      child: MaterialApp(
        theme: AppTheme.light,
        home: const ClassroomScreen(sessionId: 'ses-1'),
      ),
    );
  }

  testWidgets('EXTERNAL hợp lệ mở URL https qua url_launcher', (tester) async {
    Uri? launchedUri;
    final now = DateTime.parse('2026-12-25T10:00:00Z');
    final classroomRepo = _FakeClassroomRepository(
      (_) async => const JoinInfoDto(
        kind: JoinKind.external,
        url: 'https://meet.google.com/abc-defg-hij',
      ),
    );
    final schedulingRepo = _FakeSchedulingRepository(
      (_) async => _makeSession(
        startsAt: now,
        endsAt: now.add(const Duration(minutes: 60)),
      ),
    );

    await tester.pumpWidget(
      buildApp(
        classroomRepo: classroomRepo,
        schedulingRepo: schedulingRepo,
        clock: () => now,
        launcher: (uri) async {
          launchedUri = uri;
          return true;
        },
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('Lớp học trực tuyến 1-1'), findsWidgets);
    final btn = tester.widget<FilledButton>(
      find.byKey(const ValueKey('open_external_room_button')),
    );
    expect(btn.onPressed, isNotNull);

    await tester.tap(find.byKey(const ValueKey('open_external_room_button')));
    await tester.pump();

    expect(launchedUri.toString(), 'https://meet.google.com/abc-defg-hij');
  });

  testWidgets('EXTERNAL không phải https vô hiệu hóa nút Mở phòng học', (
    tester,
  ) async {
    final now = DateTime.parse('2026-12-25T10:00:00Z');
    final classroomRepo = _FakeClassroomRepository(
      (_) async => const JoinInfoDto(
        kind: JoinKind.external,
        url: 'http://unsafe.example.com/room',
      ),
    );
    final schedulingRepo = _FakeSchedulingRepository(
      (_) async => _makeSession(
        startsAt: now,
        endsAt: now.add(const Duration(minutes: 60)),
      ),
    );

    await tester.pumpWidget(
      buildApp(
        classroomRepo: classroomRepo,
        schedulingRepo: schedulingRepo,
        clock: () => now,
      ),
    );
    await tester.pumpAndSettle();

    final btn = tester.widget<FilledButton>(
      find.byKey(const ValueKey('open_external_room_button')),
    );
    expect(btn.onPressed, isNull);
    expect(find.textContaining('HTTPS'), findsOneWidget);
  });

  testWidgets('EMBEDDED hiện Pre-join, điểm danh và mở phòng web', (
    tester,
  ) async {
    Uri? launchedUri;
    final now = DateTime.parse('2026-12-25T10:00:00Z');
    final classroomRepo = _FakeClassroomRepository(
      (_) async => const JoinInfoDto(
        kind: JoinKind.embedded,
        serverUrl: 'wss://lk.example.com',
        token: 'jwt-123',
        roomName: 'session-ses-1',
      ),
    );
    final schedulingRepo = _FakeSchedulingRepository(
      (_) async => _makeSession(
        startsAt: now,
        endsAt: now.add(const Duration(minutes: 60)),
        studentJoinedAt: DateTime.parse('2026-12-25T09:58:00Z'),
      ),
    );

    await tester.pumpWidget(
      buildApp(
        classroomRepo: classroomRepo,
        schedulingRepo: schedulingRepo,
        clock: () => now,
        launcher: (uri) async {
          launchedUri = uri;
          return true;
        },
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('Phòng học LiveKit đã sẵn sàng'), findsOneWidget);
    expect(find.text('Phòng: session-ses-1'), findsOneWidget);
    expect(find.textContaining('Đã vào lúc 25/12/2026 16:58'), findsOneWidget);
    expect(find.text('Chưa vào phòng'), findsOneWidget);

    await tester.tap(find.byKey(const ValueKey('open_embedded_web_button')));
    await tester.pump();
    expect(launchedUri.toString(), Env.classroomWebUrl('ses-1'));
  });

  testWidgets(
    'CRS-002: 403 ROOM_NOT_OPEN + BOOKED sắp tới hiện Phòng chờ và tự retry khi tới giờ',
    (tester) async {
      var now = DateTime.parse('2026-12-25T09:49:58Z');
      final startsAt = DateTime.parse('2026-12-25T10:00:00Z');
      var allowOpen = false;

      final classroomRepo = _FakeClassroomRepository((_) async {
        if (!allowOpen) {
          throw const ApiError(
            status: 403,
            code: 'ROOM_NOT_OPEN',
            message:
                'Phòng học chỉ mở từ 10 phút trước giờ học đến 15 phút sau giờ kết thúc.',
          );
        }
        return const JoinInfoDto(
          kind: JoinKind.external,
          url: 'https://meet.google.com/opened-room',
        );
      });
      final schedulingRepo = _FakeSchedulingRepository(
        (_) async => _makeSession(
          startsAt: startsAt,
          endsAt: startsAt.add(const Duration(minutes: 60)),
        ),
      );

      await tester.pumpWidget(
        buildApp(
          classroomRepo: classroomRepo,
          schedulingRepo: schedulingRepo,
          clock: () => now,
        ),
      );
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 50));

      expect(find.text('Phòng chờ'), findsWidgets);
      expect(find.text('00 phút 02 giây'), findsOneWidget);

      now = DateTime.parse('2026-12-25T09:50:00Z');
      allowOpen = true;
      await tester.pump(const Duration(seconds: 2));
      await tester.pumpAndSettle();

      expect(find.byKey(const ValueKey('open_external_room_button')), findsOneWidget);
      expect(classroomRepo.calls, 2);
    },
  );

  testWidgets(
    '409 MEETING_URL_MISSING, 404 và 403 ROOM_NOT_OPEN (buổi CANCELLED/quá giờ) hiện màn lỗi tiếng Việt + Thử lại',
    (tester) async {
      final now = DateTime.parse('2026-12-25T10:00:00Z');
      var scenario = 0;

      final classroomRepo = _FakeClassroomRepository((_) async {
        if (scenario == 0) {
          throw const ApiError(
            status: 409,
            code: 'MEETING_URL_MISSING',
            message: 'Conflict',
          );
        }
        if (scenario == 1) {
          throw const ApiError(
            status: 404,
            code: 'NOT_FOUND',
            message: '',
          );
        }
        throw const ApiError(
          status: 403,
          code: 'ROOM_NOT_OPEN',
          message: '',
        );
      });
      final schedulingRepo = _FakeSchedulingRepository(
        (_) async => _makeSession(
          startsAt: now.subtract(const Duration(hours: 2)),
          endsAt: now.subtract(const Duration(hours: 1)),
          status: SessionStatus.cancelledOnTime,
        ),
      );

      await tester.pumpWidget(
        buildApp(
          classroomRepo: classroomRepo,
          schedulingRepo: schedulingRepo,
          clock: () => now,
        ),
      );
      await tester.pumpAndSettle();

      expect(find.text('Không vào được phòng học'), findsOneWidget);
      expect(find.text(kErrorMessages['MEETING_URL_MISSING']!), findsOneWidget);

      scenario = 1;
      await tester.tap(find.byKey(const ValueKey('classroom_retry_button')));
      await tester.pumpAndSettle();
      expect(find.text(kErrorMessages['NOT_FOUND']!), findsOneWidget);

      scenario = 2;
      await tester.tap(find.byKey(const ValueKey('classroom_retry_button')));
      await tester.pumpAndSettle();
      expect(find.text('Phòng chờ'), findsNothing);
      expect(find.text(kErrorMessages['ROOM_NOT_OPEN']!), findsOneWidget);
    },
  );

  testWidgets(
    'EMBEDDED Cập nhật điểm danh chỉ gọi fetchSession, không gọi lại joinSession',
    (tester) async {
      final now = DateTime.parse('2026-12-25T10:00:00Z');
      final refreshCompleter = Completer<SessionDto>();
      var fetchCount = 0;

      final classroomRepo = _FakeClassroomRepository(
        (_) async => const JoinInfoDto(
          kind: JoinKind.embedded,
          serverUrl: 'wss://lk.example.com',
          token: 'jwt-123',
          roomName: 'session-ses-1',
        ),
      );
      final schedulingRepo = _FakeSchedulingRepository((_) {
        fetchCount++;
        if (fetchCount == 1) {
          return Future.value(
            _makeSession(
              startsAt: now,
              endsAt: now.add(const Duration(minutes: 60)),
              studentJoinedAt: DateTime.parse('2026-12-25T09:58:00Z'),
            ),
          );
        }
        return refreshCompleter.future;
      });

      await tester.pumpWidget(
        buildApp(
          classroomRepo: classroomRepo,
          schedulingRepo: schedulingRepo,
          clock: () => now,
        ),
      );
      await tester.pumpAndSettle();

      expect(classroomRepo.calls, 1);
      expect(schedulingRepo.calls, 1);
      expect(find.text('Chưa vào phòng'), findsOneWidget);

      await tester.ensureVisible(
        find.byKey(const ValueKey('refresh_attendance_button')),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const ValueKey('refresh_attendance_button')));
      await tester.pump();

      // Không nháy về ClassroomLoading và không gọi lại POST /join.
      expect(find.byType(CircularProgressIndicator), findsNothing);
      expect(classroomRepo.calls, 1);
      expect(schedulingRepo.calls, 2);

      refreshCompleter.complete(
        _makeSession(
          startsAt: now,
          endsAt: now.add(const Duration(minutes: 60)),
          studentJoinedAt: DateTime.parse('2026-12-25T09:58:00Z'),
          teacherJoinedAt: DateTime.parse('2026-12-25T09:59:00Z'),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.text('Chưa vào phòng'), findsNothing);
      expect(find.textContaining('Đã vào lúc 25/12/2026 16:59'), findsOneWidget);
    },
  );

  testWidgets('đổi tài khoản, đăng xuất và chặn response cũ ghi đè state mới', (
    tester,
  ) async {
    const userB = UserSummary(
      id: 's-2',
      email: 'student2@demo.local',
      fullName: 'Trần Bình',
      role: UserRole.student,
      timezone: 'Asia/Ho_Chi_Minh',
      consentRequired: false,
      currentPolicyVersion: '2026-12',
    );
    final now = DateTime.parse('2026-12-25T10:00:00Z');
    final authNotifier = _FakeAuthNotifier(
      const AuthState(user: studentUser, isInitialized: true),
    );
    final staleJoinA = Completer<JoinInfoDto>();
    var callNumber = 0;

    final classroomRepo = _FakeClassroomRepository((_) {
      callNumber++;
      if (callNumber == 1) {
        return Future.value(
          const JoinInfoDto(
            kind: JoinKind.external,
            url: 'https://meet.google.com/room-a',
          ),
        );
      }
      if (callNumber == 2) {
        return staleJoinA.future;
      }
      return Future.value(
        const JoinInfoDto(
          kind: JoinKind.embedded,
          serverUrl: 'wss://lk.example.com',
          token: 'jwt-b',
          roomName: 'room-b',
        ),
      );
    });
    final schedulingRepo = _FakeSchedulingRepository(
      (_) async => _makeSession(
        startsAt: now,
        endsAt: now.add(const Duration(minutes: 60)),
      ),
    );

    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          authProvider.overrideWith(() => authNotifier),
          classroomRepositoryProvider.overrideWithValue(classroomRepo),
          schedulingRepositoryProvider.overrideWithValue(schedulingRepo),
          classroomClockProvider.overrideWithValue(() => now),
        ],
        child: MaterialApp(
          theme: AppTheme.light,
          home: const ClassroomScreen(sessionId: 'ses-1'),
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey('open_external_room_button')), findsOneWidget);
    expect(classroomRepo.calls, 1);

    // Đăng xuất: xóa ClassroomJoined và không gọi thêm POST /join.
    authNotifier.setAuthState(const AuthState(isInitialized: true));
    await tester.pump();
    expect(find.byKey(const ValueKey('open_external_room_button')), findsNothing);
    expect(classroomRepo.calls, 1);

    // User A đăng nhập lại -> tạo request join in-flight (call #2).
    authNotifier.setAuthState(
      const AuthState(user: studentUser, isInitialized: true),
    );
    await tester.pump();
    await tester.pump();
    expect(classroomRepo.calls, 2);

    // Đổi sang User B trước khi request #2 hoàn tất.
    authNotifier.setAuthState(const AuthState(user: userB, isInitialized: true));
    await tester.pumpAndSettle();
    expect(classroomRepo.calls, 3);
    expect(find.text('Phòng: room-b'), findsOneWidget);

    // Response cũ của User A về sau -> không được ghi đè state của User B.
    staleJoinA.complete(
      const JoinInfoDto(
        kind: JoinKind.external,
        url: 'https://meet.google.com/stale-a',
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('Phòng: room-b'), findsOneWidget);
    expect(find.byKey(const ValueKey('open_external_room_button')), findsNothing);
  });

  test('dispose provider trước khi microtask chạy không ném lỗi và không gọi API', () async {
    final now = DateTime.parse('2026-12-25T10:00:00Z');
    final classroomRepo = _FakeClassroomRepository(
      (_) async => const JoinInfoDto(
        kind: JoinKind.external,
        url: 'https://meet.google.com/abc',
      ),
    );
    final schedulingRepo = _FakeSchedulingRepository(
      (_) async => _makeSession(
        startsAt: now,
        endsAt: now.add(const Duration(minutes: 60)),
      ),
    );

    final container = ProviderContainer(
      overrides: [
        authProvider.overrideWith(
          () => _FakeAuthNotifier(
            const AuthState(user: studentUser, isInitialized: true),
          ),
        ),
        classroomRepositoryProvider.overrideWithValue(classroomRepo),
        schedulingRepositoryProvider.overrideWithValue(schedulingRepo),
        classroomClockProvider.overrideWithValue(() => now),
      ],
    );

    final sub = container.listen(classroomProvider('ses-1'), (_, _) {});
    sub.close();
    container.dispose();

    await Future<void>.delayed(Duration.zero);
    expect(classroomRepo.calls, 0);
  });

  testWidgets('dispose khi timer WaitingRoomView đang chạy không gây lỗi hoặc gọi API thêm', (
    tester,
  ) async {
    final now = DateTime.parse('2026-12-25T09:40:00Z');
    final startsAt = DateTime.parse('2026-12-25T10:00:00Z');
    final classroomRepo = _FakeClassroomRepository(
      (_) async => throw const ApiError(
        status: 403,
        code: 'ROOM_NOT_OPEN',
        message: '',
      ),
    );
    final schedulingRepo = _FakeSchedulingRepository(
      (_) async => _makeSession(
        startsAt: startsAt,
        endsAt: startsAt.add(const Duration(minutes: 60)),
      ),
    );

    await tester.pumpWidget(
      buildApp(
        classroomRepo: classroomRepo,
        schedulingRepo: schedulingRepo,
        clock: () => now,
      ),
    );
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 50));
    expect(find.byKey(const ValueKey('waiting_room_countdown')), findsOneWidget);
    expect(classroomRepo.calls, 1);

    await tester.pumpWidget(const SizedBox.shrink());
    await tester.pump(const Duration(seconds: 15));
    expect(tester.takeException(), isNull);
    expect(classroomRepo.calls, 1);
  });

  testWidgets('_openUrl hiện SnackBar khi lỗi và không crash khi unmount giữa lúc await', (
    tester,
  ) async {
    final now = DateTime.parse('2026-12-25T10:00:00Z');
    final classroomRepo = _FakeClassroomRepository(
      (_) async => const JoinInfoDto(
        kind: JoinKind.external,
        url: 'https://meet.google.com/abc-defg-hij',
      ),
    );
    final schedulingRepo = _FakeSchedulingRepository(
      (_) async => _makeSession(
        startsAt: now,
        endsAt: now.add(const Duration(minutes: 60)),
      ),
    );

    await tester.pumpWidget(
      buildApp(
        key: const ValueKey('open_url_fail'),
        classroomRepo: classroomRepo,
        schedulingRepo: schedulingRepo,
        clock: () => now,
        launcher: (_) async => false,
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const ValueKey('open_external_room_button')));
    await tester.pump();
    expect(
      find.text('Không mở được trình duyệt. Vui lòng thử lại.'),
      findsOneWidget,
    );

    final pendingLaunch = Completer<bool>();
    await tester.pumpWidget(
      buildApp(
        key: const ValueKey('open_url_unmount'),
        classroomRepo: classroomRepo,
        schedulingRepo: schedulingRepo,
        clock: () => now,
        launcher: (_) => pendingLaunch.future,
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const ValueKey('open_external_room_button')));
    await tester.pump();
    await tester.pumpWidget(const SizedBox.shrink());
    pendingLaunch.complete(false);
    await tester.pump();
    expect(tester.takeException(), isNull);
  });

  testWidgets('layout 360x800 @ 2.0x không tràn ở cả 4 trạng thái', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(720, 1600);
    tester.view.devicePixelRatio = 2.0;
    addTearDown(tester.view.reset);

    final now = DateTime.parse('2026-12-25T10:00:00Z');
    final startsLater = DateTime.parse('2026-12-25T10:30:00Z');

    // EXTERNAL
    await tester.pumpWidget(
      buildApp(
        key: const ValueKey('layout_external'),
        classroomRepo: _FakeClassroomRepository(
          (_) async => const JoinInfoDto(
            kind: JoinKind.external,
            url: 'https://meet.google.com/abc-defg-hij',
          ),
        ),
        schedulingRepo: _FakeSchedulingRepository(
          (_) async => _makeSession(
            startsAt: now,
            endsAt: now.add(const Duration(minutes: 60)),
          ),
        ),
        clock: () => now,
      ),
    );
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);

    // EMBEDDED
    await tester.pumpWidget(
      buildApp(
        key: const ValueKey('layout_embedded'),
        classroomRepo: _FakeClassroomRepository(
          (_) async => const JoinInfoDto(
            kind: JoinKind.embedded,
            serverUrl: 'wss://lk.example.com',
            token: 'jwt-123',
            roomName: 'session-ses-1',
          ),
        ),
        schedulingRepo: _FakeSchedulingRepository(
          (_) async => _makeSession(
            startsAt: now,
            endsAt: now.add(const Duration(minutes: 60)),
          ),
        ),
        clock: () => now,
      ),
    );
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);

    // ClassroomError
    await tester.pumpWidget(
      buildApp(
        key: const ValueKey('layout_error'),
        classroomRepo: _FakeClassroomRepository(
          (_) async => throw const ApiError(
            status: 409,
            code: 'MEETING_URL_MISSING',
            message: 'Conflict',
          ),
        ),
        schedulingRepo: _FakeSchedulingRepository(
          (_) async => _makeSession(
            startsAt: now,
            endsAt: now.add(const Duration(minutes: 60)),
          ),
        ),
        clock: () => now,
      ),
    );
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);

    // WaitingRoomView
    await tester.pumpWidget(
      buildApp(
        key: const ValueKey('layout_waiting'),
        classroomRepo: _FakeClassroomRepository(
          (_) async => throw const ApiError(
            status: 403,
            code: 'ROOM_NOT_OPEN',
            message: '',
          ),
        ),
        schedulingRepo: _FakeSchedulingRepository(
          (_) async => _makeSession(
            startsAt: startsLater,
            endsAt: startsLater.add(const Duration(minutes: 60)),
          ),
        ),
        clock: () => now,
      ),
    );
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 50));
    expect(find.byKey(const ValueKey('waiting_room_countdown')), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('_handleBack fallback sang Navigator.maybePop khi không có GoRouter', (
    tester,
  ) async {
    final now = DateTime.parse('2026-12-25T10:00:00Z');
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          authProvider.overrideWith(
            () => _FakeAuthNotifier(
              const AuthState(user: studentUser, isInitialized: true),
            ),
          ),
          classroomRepositoryProvider.overrideWithValue(
            _FakeClassroomRepository(
              (_) async => const JoinInfoDto(
                kind: JoinKind.external,
                url: 'https://meet.google.com/abc-defg-hij',
              ),
            ),
          ),
          schedulingRepositoryProvider.overrideWithValue(
            _FakeSchedulingRepository(
              (_) async => _makeSession(
                startsAt: now,
                endsAt: now.add(const Duration(minutes: 60)),
              ),
            ),
          ),
          classroomClockProvider.overrideWithValue(() => now),
        ],
        child: MaterialApp(
          theme: AppTheme.light,
          home: Builder(
            builder: (context) => Scaffold(
              body: Center(
                child: ElevatedButton(
                  onPressed: () {
                    Navigator.of(context).push(
                      MaterialPageRoute<void>(
                        builder: (_) => const ClassroomScreen(sessionId: 'ses-1'),
                      ),
                    );
                  },
                  child: const Text('Mở lớp'),
                ),
              ),
            ),
          ),
        ),
      ),
    );

    await tester.tap(find.text('Mở lớp'));
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey('open_external_room_button')), findsOneWidget);

    await tester.tap(find.byTooltip('Quay lại'));
    await tester.pumpAndSettle();
    expect(find.text('Mở lớp'), findsOneWidget);
  });

  group('BUG-07: nút "Quay lại lịch học"', () {
    const teacherUser = UserSummary(
      id: 't-1',
      email: 'teacher1@demo.local',
      fullName: 'Nguyễn Thị Lan',
      role: UserRole.teacher,
      timezone: 'Asia/Ho_Chi_Minh',
      consentRequired: false,
      currentPolicyVersion: '2026-12',
    );
    final now = DateTime.parse('2026-12-25T10:00:00Z');

    // Mở lớp học từ màn [from] bằng `push` như trong app thật.
    Future<void> openClassroomFrom(
      WidgetTester tester, {
      required UserSummary user,
      required String from,
      required Future<JoinInfoDto> Function(String) onJoin,
      required DateTime startsAt,
    }) async {
      final router = GoRouter(
        initialLocation: from,
        routes: [
          for (final path in [
            '/student/home',
            '/student/schedule',
            '/teacher/students',
            '/teacher/schedule',
          ])
            GoRoute(
              path: path,
              builder: (_, _) => Scaffold(body: Text('Màn $path')),
            ),
          GoRoute(
            path: '/classroom',
            builder: (_, _) => const ClassroomScreen(sessionId: 'ses-1'),
          ),
        ],
      );
      addTearDown(router.dispose);
      await tester.pumpWidget(
        ProviderScope(
          overrides: [
            authProvider.overrideWith(
              () =>
                  _FakeAuthNotifier(AuthState(user: user, isInitialized: true)),
            ),
            classroomRepositoryProvider.overrideWithValue(
              _FakeClassroomRepository(onJoin),
            ),
            schedulingRepositoryProvider.overrideWithValue(
              _FakeSchedulingRepository(
                (_) async => _makeSession(
                  startsAt: startsAt,
                  endsAt: startsAt.add(const Duration(minutes: 60)),
                ),
              ),
            ),
            classroomClockProvider.overrideWithValue(() => now),
          ],
          child: MaterialApp.router(
            theme: AppTheme.light,
            routerConfig: router,
          ),
        ),
      );
      unawaited(router.push<void>('/classroom'));
      await tester.pumpAndSettle();
    }

    final states =
        <({String name, DateTime startsAt, Future<JoinInfoDto> Function(String) onJoin})>[
          (
            name: 'Phòng chờ',
            startsAt: now.add(const Duration(minutes: 30)),
            onJoin: (_) async => throw const ApiError(
              status: 403,
              code: 'ROOM_NOT_OPEN',
              message: '',
            ),
          ),
          (
            name: 'phòng EXTERNAL',
            startsAt: now,
            onJoin: (_) async => const JoinInfoDto(
              kind: JoinKind.external,
              url: 'https://meet.google.com/abc-defg-hij',
            ),
          ),
          (
            name: 'phòng EMBEDDED',
            startsAt: now,
            onJoin: (_) async => const JoinInfoDto(
              kind: JoinKind.embedded,
              serverUrl: 'wss://lk.example.com',
              token: 'jwt-123',
              roomName: 'session-ses-1',
            ),
          ),
          (
            name: 'màn lỗi',
            startsAt: now,
            onJoin: (_) async => throw const ApiError(
              status: 409,
              code: 'MEETING_URL_MISSING',
              message: 'Conflict',
            ),
          ),
        ];
    final roles = [
      (
        user: studentUser,
        name: 'học viên',
        from: '/student/home',
        schedule: '/student/schedule',
      ),
      (
        user: teacherUser,
        name: 'giáo viên',
        from: '/teacher/students',
        schedule: '/teacher/schedule',
      ),
    ];

    for (final role in roles) {
      for (final state in states) {
        testWidgets('${state.name}: ${role.name} về đúng tab lịch', (
          tester,
        ) async {
          await openClassroomFrom(
            tester,
            user: role.user,
            from: role.from,
            onJoin: state.onJoin,
            startsAt: state.startsAt,
          );

          final button = find.text('Quay lại lịch học');
          await tester.ensureVisible(button);
          await tester.pumpAndSettle();
          await tester.tap(button);
          await tester.pumpAndSettle();

          expect(find.text('Màn ${role.schedule}'), findsOneWidget);
          expect(find.byType(ClassroomScreen), findsNothing);
        });
      }
    }

    testWidgets('mũi tên AppBar vẫn về màn trước đó', (tester) async {
      await openClassroomFrom(
        tester,
        user: studentUser,
        from: '/student/home',
        onJoin: states.first.onJoin,
        startsAt: states.first.startsAt,
      );

      await tester.tap(find.byTooltip('Quay lại'));
      await tester.pumpAndSettle();

      expect(find.text('Màn /student/home'), findsOneWidget);
    });
  });
}
