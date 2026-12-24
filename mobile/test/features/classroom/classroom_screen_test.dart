import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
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

  @override
  Future<SessionDto> fetchSession(String sessionId) => onFetchSession(sessionId);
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
    required _FakeClassroomRepository classroomRepo,
    required _FakeSchedulingRepository schedulingRepo,
    required DateTime Function() clock,
    ClassroomUrlLauncher? launcher,
  }) {
    return ProviderScope(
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
    '403 MEETING_URL_MISSING, 404 và 403 ROOM_NOT_OPEN (buổi CANCELLED/quá giờ) hiện màn lỗi + Thử lại',
    (tester) async {
      final now = DateTime.parse('2026-12-25T10:00:00Z');
      var scenario = 0;

      final classroomRepo = _FakeClassroomRepository((_) async {
        if (scenario == 0) {
          throw const ApiError(
            status: 403,
            code: 'MEETING_URL_MISSING',
            message:
                'Giáo viên chưa cài link phòng học. Hãy báo giáo viên hoặc giáo vụ.',
          );
        }
        if (scenario == 1) {
          throw const ApiError(
            status: 404,
            code: 'NOT_FOUND',
            message: 'Không tìm thấy dữ liệu.',
          );
        }
        throw const ApiError(
          status: 403,
          code: 'ROOM_NOT_OPEN',
          message:
              'Phòng học chỉ mở từ 10 phút trước giờ học đến 15 phút sau giờ kết thúc.',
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
      expect(find.textContaining('chưa cài link'), findsOneWidget);

      scenario = 1;
      await tester.tap(find.byKey(const ValueKey('classroom_retry_button')));
      await tester.pumpAndSettle();
      expect(find.text('Không tìm thấy dữ liệu.'), findsOneWidget);

      scenario = 2;
      await tester.tap(find.byKey(const ValueKey('classroom_retry_button')));
      await tester.pumpAndSettle();
      expect(find.text('Phòng chờ'), findsNothing);
      expect(find.textContaining('chỉ mở từ 10 phút trước'), findsOneWidget);
    },
  );
}
