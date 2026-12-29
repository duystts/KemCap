import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/app.dart';
import 'package:kemcap_mobile/core/network/api_client.dart';
import 'package:kemcap_mobile/core/router/app_router.dart';
import 'package:kemcap_mobile/core/theme/app_theme.dart';
import 'package:kemcap_mobile/features/auth/models/user_summary.dart';
import 'package:kemcap_mobile/features/auth/providers/auth_provider.dart';
import 'package:kemcap_mobile/features/classroom/data/classroom_repository.dart';
import 'package:kemcap_mobile/features/classroom/models/join_info_dto.dart';
import 'package:kemcap_mobile/features/scheduling/data/scheduling_repository.dart';
import 'package:kemcap_mobile/features/scheduling/models/scheduling_models.dart';
import 'package:material_ui/material_ui.dart';

class _StubClassroomRepo extends ClassroomRepository {
  _StubClassroomRepo() : super(Dio());

  @override
  Future<JoinInfoDto> joinSession(String sessionId) async => const JoinInfoDto(
    kind: JoinKind.external,
    url: 'https://meet.google.com/router-test',
  );
}

class _StubSchedulingRepo extends SchedulingRepository {
  _StubSchedulingRepo() : super(Dio());

  @override
  Future<SessionDto> fetchSession(String sessionId) async => SessionDto(
    id: sessionId,
    enrollmentId: 'en-1',
    teacherId: 't-1',
    studentId: 's-1',
    startsAt: DateTime.parse('2026-12-25T10:00:00Z'),
    endsAt: DateTime.parse('2026-12-25T11:00:00Z'),
    status: SessionStatus.booked,
    version: 1,
  );
}

class _FakeAuthNotifier extends AuthNotifier {
  _FakeAuthNotifier(this._initial);

  final AuthState _initial;
  int acceptPolicyCalls = 0;

  @override
  AuthState build() => _initial;

  @override
  Future<void> acceptPolicy() async {
    acceptPolicyCalls++;
    final user = state.user;
    if (user != null) {
      state = state.copyWith(user: user.copyWith(consentRequired: false));
    }
  }
}

/// Dio ngoại tuyến: mọi request lỗi ngay, để các tab thật không treo `pumpAndSettle`.
Dio _offlineDio() => Dio()
  ..interceptors.add(
    InterceptorsWrapper(
      onRequest: (options, handler) => handler.reject(
        DioException.connectionError(requestOptions: options, reason: 'offline'),
      ),
    ),
  );

void main() {
  const activeStudent = UserSummary(
    id: 's-1',
    email: 'student1@demo.local',
    fullName: 'Nguyễn Minh Anh',
    role: UserRole.student,
    timezone: 'Asia/Ho_Chi_Minh',
    consentRequired: false,
    currentPolicyVersion: '2026-12',
  );

  const teacherUser = UserSummary(
    id: 't-1',
    email: 'teacher1@demo.local',
    fullName: 'Nguyễn Thị Lan',
    role: UserRole.teacher,
    timezone: 'Asia/Ho_Chi_Minh',
    consentRequired: false,
    currentPolicyVersion: '2026-12',
  );

  test('AppTheme đồng bộ bảng màu Terracotta FE', () {
    expect(AppTheme.light.colorScheme.primary, const Color(0xFFB4532F));
    expect(AppTheme.dark.colorScheme.primary, const Color(0xFFD97757));
  });

  test('UserRole bỏ prospect và giữ đúng 3 role backend; StudentStatus.fromJson', () {
    expect(UserRole.values, [
      UserRole.admin,
      UserRole.teacher,
      UserRole.student,
      UserRole.unknown,
    ]);
    expect(UserRole.fromApi('PROSPECT'), UserRole.unknown);
    final status = StudentStatus.fromJson({
      'prospect': true,
      'pendingSelfEnrollmentId': 'en-1',
      'pendingPackageName': 'IELTS 24 buổi',
    });
    expect(status.prospect, isTrue);
    expect(status.pendingSelfEnrollmentId, 'en-1');
    expect(status.pendingPackageName, 'IELTS 24 buổi');
  });

  test('isProspectAllowedPath khớp PROSPECT_ALLOWED của RequireRole.tsx', () {
    expect(isProspectAllowedPath('/student/welcome'), isTrue);
    expect(isProspectAllowedPath('/student/notifications'), isTrue);
    expect(isProspectAllowedPath('/student/profile'), isTrue);
    expect(isProspectAllowedPath('/student/placement'), isTrue);
    expect(isProspectAllowedPath('/student/home'), isFalse);
    expect(isProspectAllowedPath('/student/schedule'), isFalse);
    expect(isProspectAllowedPath('/student/learning-path'), isFalse);
    expect(isProspectAllowedPath('/sessions/ses-1/classroom'), isFalse);
  });

  testWidgets('Consent Gate chặn tới /consent và đồng ý xong vào /student/home', (
    tester,
  ) async {
    late _FakeAuthNotifier notifier;
    final container = ProviderContainer(
      overrides: [
        authProvider.overrideWith(() {
          notifier = _FakeAuthNotifier(
            AuthState(
              user: activeStudent.copyWith(consentRequired: true),
              isInitialized: true,
            ),
          );
          return notifier;
        }),
        dioProvider.overrideWithValue(_offlineDio()),
      ],
    );
    addTearDown(container.dispose);

    await tester.pumpWidget(
      UncontrolledProviderScope(
        container: container,
        child: const KemCapApp(),
      ),
    );
    await tester.pumpAndSettle();

    expect(
      find.text('Cập nhật điều khoản và chính sách dữ liệu'),
      findsOneWidget,
    );
    expect(find.text('Phiên bản 2026-12'), findsOneWidget);

    await tester.tap(find.byType(CheckboxListTile));
    await tester.pump();
    await tester.tap(find.text('Đồng ý và tiếp tục'));
    await tester.pumpAndSettle();

    expect(notifier.acceptPolicyCalls, 1);
    expect(
      container.read(appRouterProvider).state.uri.path,
      '/student/home',
    );
  });

  testWidgets('Role guard chuyển Teacher khỏi /student/home và Student khỏi /teacher/schedule', (
    tester,
  ) async {
    final teacherContainer = ProviderContainer(
      overrides: [
        authProvider.overrideWith(
          () => _FakeAuthNotifier(
            const AuthState(user: teacherUser, isInitialized: true),
          ),
        ),
        dioProvider.overrideWithValue(_offlineDio()),
      ],
    );
    addTearDown(teacherContainer.dispose);

    await tester.pumpWidget(
      UncontrolledProviderScope(
        container: teacherContainer,
        child: const KemCapApp(),
      ),
    );
    await tester.pumpAndSettle();
    teacherContainer.read(appRouterProvider).go('/student/home');
    await tester.pumpAndSettle();
    expect(
      teacherContainer.read(appRouterProvider).state.uri.path,
      '/teacher/schedule',
    );

    teacherContainer.read(appRouterProvider).go('/teacher/students');
    await tester.pumpAndSettle();
    expect(
      teacherContainer.read(appRouterProvider).state.uri.path,
      '/teacher/students',
    );
    expect(find.text('Phiếu đánh giá cần nộp'), findsOneWidget);

    final studentContainer = ProviderContainer(
      overrides: [
        authProvider.overrideWith(
          () => _FakeAuthNotifier(
            const AuthState(user: activeStudent, isInitialized: true),
          ),
        ),
        dioProvider.overrideWithValue(_offlineDio()),
      ],
    );
    addTearDown(studentContainer.dispose);

    await tester.pumpWidget(
      UncontrolledProviderScope(
        container: studentContainer,
        child: const KemCapApp(),
      ),
    );
    await tester.pumpAndSettle();
    studentContainer.read(appRouterProvider).go('/teacher/schedule');
    await tester.pumpAndSettle();
    expect(
      studentContainer.read(appRouterProvider).state.uri.path,
      '/student/home',
    );
  });

  testWidgets('Prospect guard đưa học viên tiềm năng về /student/welcome và cho mở notifications/profile', (
    tester,
  ) async {
    final container = ProviderContainer(
      overrides: [
        authProvider.overrideWith(
          () => _FakeAuthNotifier(
            const AuthState(
              user: activeStudent,
              studentStatus: StudentStatus(
                prospect: true,
                pendingPackageName: 'IELTS 24 buổi',
              ),
              isInitialized: true,
            ),
          ),
        ),
        dioProvider.overrideWithValue(_offlineDio()),
      ],
    );
    addTearDown(container.dispose);

    await tester.pumpWidget(
      UncontrolledProviderScope(
        container: container,
        child: const KemCapApp(),
      ),
    );
    await tester.pumpAndSettle();

    expect(
      container.read(appRouterProvider).state.uri.path,
      '/student/welcome',
    );
    expect(find.textContaining('IELTS 24 buổi'), findsOneWidget);

    container.read(appRouterProvider).go('/student/home');
    await tester.pumpAndSettle();
    expect(
      container.read(appRouterProvider).state.uri.path,
      '/student/welcome',
    );

    container.read(appRouterProvider).go('/student/notifications');
    await tester.pumpAndSettle();
    expect(
      container.read(appRouterProvider).state.uri.path,
      '/student/notifications',
    );

    container.read(appRouterProvider).go('/student/profile');
    await tester.pumpAndSettle();
    expect(
      container.read(appRouterProvider).state.uri.path,
      '/student/profile',
    );
  });

  testWidgets('Route /sessions/:id/classroom cho phép Student/Teacher và chặn Prospect', (
    tester,
  ) async {
    final studentContainer = ProviderContainer(
      overrides: [
        authProvider.overrideWith(
          () => _FakeAuthNotifier(
            const AuthState(user: activeStudent, isInitialized: true),
          ),
        ),
        classroomRepositoryProvider.overrideWithValue(_StubClassroomRepo()),
        schedulingRepositoryProvider.overrideWithValue(_StubSchedulingRepo()),
        dioProvider.overrideWithValue(_offlineDio()),
      ],
    );
    addTearDown(studentContainer.dispose);

    await tester.pumpWidget(
      UncontrolledProviderScope(
        container: studentContainer,
        child: const KemCapApp(),
      ),
    );
    await tester.pumpAndSettle();
    studentContainer.read(appRouterProvider).go('/sessions/ses-1/classroom');
    await tester.pumpAndSettle();
    expect(
      studentContainer.read(appRouterProvider).state.uri.path,
      '/sessions/ses-1/classroom',
    );
    expect(find.byKey(const ValueKey('open_external_room_button')), findsOneWidget);

    final teacherContainer = ProviderContainer(
      overrides: [
        authProvider.overrideWith(
          () => _FakeAuthNotifier(
            const AuthState(user: teacherUser, isInitialized: true),
          ),
        ),
        classroomRepositoryProvider.overrideWithValue(_StubClassroomRepo()),
        schedulingRepositoryProvider.overrideWithValue(_StubSchedulingRepo()),
        dioProvider.overrideWithValue(_offlineDio()),
      ],
    );
    addTearDown(teacherContainer.dispose);

    await tester.pumpWidget(
      UncontrolledProviderScope(
        container: teacherContainer,
        child: const KemCapApp(),
      ),
    );
    await tester.pumpAndSettle();
    teacherContainer.read(appRouterProvider).go('/sessions/ses-1/classroom');
    await tester.pumpAndSettle();
    expect(
      teacherContainer.read(appRouterProvider).state.uri.path,
      '/sessions/ses-1/classroom',
    );
    expect(find.byKey(const ValueKey('open_external_room_button')), findsOneWidget);

    final prospectContainer = ProviderContainer(
      overrides: [
        authProvider.overrideWith(
          () => _FakeAuthNotifier(
            const AuthState(
              user: activeStudent,
              studentStatus: StudentStatus(prospect: true),
              isInitialized: true,
            ),
          ),
        ),
        classroomRepositoryProvider.overrideWithValue(_StubClassroomRepo()),
        schedulingRepositoryProvider.overrideWithValue(_StubSchedulingRepo()),
        dioProvider.overrideWithValue(_offlineDio()),
      ],
    );
    addTearDown(prospectContainer.dispose);

    await tester.pumpWidget(
      UncontrolledProviderScope(
        container: prospectContainer,
        child: const KemCapApp(),
      ),
    );
    await tester.pumpAndSettle();
    prospectContainer.read(appRouterProvider).go('/sessions/ses-1/classroom');
    await tester.pumpAndSettle();
    expect(
      prospectContainer.read(appRouterProvider).state.uri.path,
      '/student/welcome',
    );
  });
}
