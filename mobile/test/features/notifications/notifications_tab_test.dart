import 'dart:async';

import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/app.dart';
import 'package:kemcap_mobile/core/network/api_client.dart';
import 'package:kemcap_mobile/core/router/app_router.dart';
import 'package:kemcap_mobile/features/auth/models/user_summary.dart';
import 'package:kemcap_mobile/features/auth/providers/auth_provider.dart';
import 'package:kemcap_mobile/features/notifications/data/notification_repository.dart';
import 'package:kemcap_mobile/features/notifications/models/notification_dto.dart';
import 'package:kemcap_mobile/features/notifications/presentation/notifications_tab.dart';
import 'package:kemcap_mobile/features/notifications/providers/notifications_provider.dart';
import 'package:kemcap_mobile/features/scheduling/data/scheduling_repository.dart';
import 'package:kemcap_mobile/features/scheduling/models/scheduling_models.dart';
import 'package:kemcap_mobile/features/scheduling/providers/student_home_provider.dart';
import 'package:material_ui/material_ui.dart';

const _student = UserSummary(
  id: 's1',
  email: 'student1@kemcap.test',
  fullName: 'Học viên',
  role: UserRole.student,
  timezone: 'Asia/Ho_Chi_Minh',
);

class _FakeAuth extends AuthNotifier {
  _FakeAuth(this.initial);

  final AuthState initial;

  @override
  AuthState build() => initial;

  void switchTo(String id) => state = AuthState(
    user: UserSummary(
      id: id,
      email: '$id@kemcap.test',
      fullName: 'Học viên $id',
      role: UserRole.student,
      timezone: 'Asia/Ho_Chi_Minh',
    ),
    isInitialized: true,
  );
}

class _FakeNotificationRepo extends NotificationRepository {
  _FakeNotificationRepo(this.unread) : super(Dio());

  int unread;
  int readAllCalls = 0;
  bool failFetch = false;
  int fetchCalls = 0;

  /// Đặt để giữ lần gọi kế tiếp ở trạng thái đang chờ.
  Completer<NotificationPageResponse>? pendingFetch;
  Completer<void>? pendingMarkRead;
  Completer<void>? pendingMarkAllRead;
  final List<String> readIds = [];
  final List<bool> fetchFilters = [];
  List<NotificationItem> items = [
    NotificationItem(
      id: 'n1',
      type: 'INFO',
      title: 'Buổi học mới',
      createdAt: DateTime.utc(2026, 12, 20),
    ),
  ];

  @override
  Future<NotificationPageResponse> fetch({
    bool unreadOnly = false,
    int page = 0,
    int size = 20,
  }) async {
    fetchCalls++;
    final pending = pendingFetch;
    if (pending != null) {
      pendingFetch = null;
      return pending.future;
    }
    if (failFetch) {
      throw DioException.connectionError(
        requestOptions: RequestOptions(path: '/notifications'),
        reason: 'offline',
      );
    }
    fetchFilters.add(unreadOnly);
    final list = unreadOnly ? items.where((e) => e.isUnread).toList() : items;
    return NotificationPageResponse(
      items: list,
      totalElements: list.length,
      totalPages: 1,
      page: 0,
      size: 20,
      unreadCount: unread,
    );
  }

  @override
  Future<void> markRead(String id) async {
    readIds.add(id);
    await pendingMarkRead?.future;
    if (unread > 0) unread--;
    items = [
      for (final e in items)
        e.id == id ? e.copyWith(readAt: DateTime.utc(2026, 12, 21)) : e,
    ];
  }

  @override
  Future<void> markAllRead() async {
    readAllCalls++;
    await pendingMarkAllRead?.future;
    unread = 0;
  }
}

/// Server có một buổi học; đổi [status] để giả lập giáo viên hủy buổi.
class _FakeSchedulingRepo extends SchedulingRepository {
  _FakeSchedulingRepo() : super(Dio());

  SessionStatus status = SessionStatus.booked;
  bool offline = false;

  @override
  Future<StudentStatusDto> fetchStudentStatus() async {
    if (offline) throw _offlineError();
    return const StudentStatusDto(prospect: false);
  }

  @override
  Future<List<SessionFeedbackDto>> fetchMyFeedback() async => const [];

  @override
  Future<List<EnrollmentDto>> fetchEnrollments({
    String? studentId,
    String? teacherId,
    EnrollmentStatus? status,
    EnrollmentSource? source,
    bool? teacherMissing,
  }) async => const [];

  @override
  Future<List<SessionDto>> fetchSessions({
    DateTime? from,
    DateTime? to,
    String? teacherId,
    String? studentId,
    SessionStatus? status,
    bool? outcomePending,
    int? page,
    int? size,
  }) async {
    if (offline) throw _offlineError();
    final startsAt = DateTime.now().toUtc().add(const Duration(days: 2));
    return [
      if (status == null || status == this.status)
        SessionDto(
          id: 'ses-1',
          enrollmentId: 'en-1',
          teacherId: 't1',
          studentId: 's1',
          startsAt: startsAt,
          endsAt: startsAt.add(const Duration(hours: 1)),
          status: this.status,
          version: 0,
        ),
    ];
  }
}

DioException _offlineError() => DioException.connectionError(
  requestOptions: RequestOptions(path: '/'),
  reason: 'offline',
);

Dio _offlineDio([List<String>? log]) => Dio()
  ..interceptors.add(
    InterceptorsWrapper(
      onRequest: (options, handler) {
        log?.add(options.path);
        handler.reject(
          DioException.connectionError(
            requestOptions: options,
            reason: 'offline',
          ),
        );
      },
    ),
  );

Future<ProviderContainer> _pumpApp(
  WidgetTester tester,
  _FakeNotificationRepo repo, {
  AuthState auth = const AuthState(user: _student, isInitialized: true),
  SchedulingRepository? scheduling,
  List<String>? requestLog,
}) async {
  final container = ProviderContainer(
    overrides: [
      authProvider.overrideWith(() => _FakeAuth(auth)),
      notificationRepositoryProvider.overrideWithValue(repo),
      dioProvider.overrideWithValue(_offlineDio(requestLog)),
      if (scheduling != null)
        schedulingRepositoryProvider.overrideWithValue(scheduling),
    ],
  );
  addTearDown(container.dispose);
  await tester.pumpWidget(
    UncontrolledProviderScope(container: container, child: const KemCapApp()),
  );
  await tester.pumpAndSettle();
  return container;
}

void main() {
  group('Badge thông báo chưa đọc', () {
    for (final (count, label) in [(3, '3'), (150, '99+')]) {
      testWidgets('hiển thị "$label" khi unreadCount = $count', (tester) async {
        await _pumpApp(tester, _FakeNotificationRepo(count));
        expect(find.text(label), findsOneWidget);
      });
    }

    testWidgets('ẩn khi unreadCount = 0', (tester) async {
      await _pumpApp(tester, _FakeNotificationRepo(0));
      expect(tester.widget<Badge>(find.byType(Badge)).isLabelVisible, isFalse);
    });
  });

  testWidgets('Đọc 1 giảm badge, lọc Chưa đọc và Đọc tất cả', (tester) async {
    final repo = _FakeNotificationRepo(2);
    final container = await _pumpApp(tester, repo);
    container.read(appRouterProvider).go('/student/notifications');
    await tester.pumpAndSettle();

    await tester.tap(find.text('Buổi học mới'));
    await tester.pumpAndSettle();
    expect(repo.readIds, ['n1']);
    expect(find.text('1'), findsOneWidget);

    await tester.tap(find.text('Chưa đọc'));
    await tester.pumpAndSettle();
    expect(repo.fetchFilters.last, isTrue);
    expect(find.text('Không có thông báo chưa đọc.'), findsOneWidget);

    await tester.tap(find.text('Đọc tất cả'));
    await tester.pumpAndSettle();
    expect(repo.readAllCalls, 1);
  });

  testWidgets('Polling lỗi mạng vẫn giữ badge và danh sách cũ', (tester) async {
    final repo = _FakeNotificationRepo(3);
    await _pumpApp(tester, repo);
    repo.failFetch = true;
    await tester.pump(kNotificationPollInterval + const Duration(seconds: 1));
    await tester.pumpAndSettle();
    expect(find.text('3'), findsOneWidget);
  });

  testWidgets('Không gọi API khi đang chờ đồng ý chính sách', (tester) async {
    final repo = _FakeNotificationRepo(5);
    final container = await _pumpApp(
      tester,
      repo,
      auth: AuthState(
        user: _student.copyWith(consentRequired: true),
        isInitialized: true,
      ),
    );
    expect(container.read(unreadCountProvider), 0);
    expect(repo.fetchFilters, isEmpty);
  });

  NotificationPageResponse pageWith(int unread) => NotificationPageResponse(
    items: const [],
    totalElements: 0,
    totalPages: 0,
    page: 0,
    size: 20,
    unreadCount: unread,
  );

  Future<ProviderContainer> openTab(
    WidgetTester tester,
    _FakeNotificationRepo repo,
  ) async {
    final container = await _pumpApp(tester, repo);
    container.read(appRouterProvider).go('/student/notifications');
    await tester.pumpAndSettle();
    return container;
  }

  void switchUser(ProviderContainer c, String id) =>
      (c.read(authProvider.notifier) as _FakeAuth).switchTo(id);

  testWidgets('Đổi tài khoản: bỏ kết quả tải trễ và đặt lại bộ lọc', (
    tester,
  ) async {
    final repo = _FakeNotificationRepo(2);
    final container = await openTab(tester, repo);
    await tester.tap(find.text('Chưa đọc'));
    await tester.pumpAndSettle();

    final late = repo.pendingFetch = Completer();
    unawaited(container.read(notificationsProvider.notifier).refresh());
    await tester.pump();
    switchUser(container, 's2');
    await tester.pumpAndSettle();
    late.complete(pageWith(77));
    await tester.pumpAndSettle();

    expect(container.read(unreadCountProvider), 2);
    expect(repo.fetchFilters.last, isFalse);
    expect(
      container.read(notificationsProvider).requireValue.unreadOnly,
      isFalse,
    );
  });

  testWidgets('markRead lỗi sau khi đổi tài khoản không báo cho user mới', (
    tester,
  ) async {
    final repo = _FakeNotificationRepo(1)..pendingMarkRead = Completer();
    final container = await openTab(tester, repo);
    await tester.tap(find.text('Buổi học mới'));
    await tester.pump();
    switchUser(container, 's2');
    await tester.pumpAndSettle();
    final calls = repo.fetchCalls;
    repo.pendingMarkRead!.completeError(Exception('trễ'));
    await tester.pumpAndSettle();

    expect(find.byType(SnackBar), findsNothing);
    expect(repo.fetchCalls, calls);
  });

  testWidgets('Đang lọc Chưa đọc: đọc thông báo vẫn mở đúng tab', (
    tester,
  ) async {
    final repo = _FakeNotificationRepo(1);
    repo.items = [
      NotificationItem(
        id: 'n1',
        type: 'INFO',
        title: 'Buổi học mới',
        link: 'https://kemcap.vn/sessions/abc',
        createdAt: DateTime.utc(2026, 12, 20),
      ),
    ];
    final container = await openTab(tester, repo);
    await tester.tap(find.text('Chưa đọc'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Buổi học mới'));
    await tester.pumpAndSettle();
    expect(
      container.read(appRouterProvider).state.uri.path,
      '/student/schedule',
    );
  });

  testWidgets(
    'Lỗi tải: không tự thử lại, Thử lại hiện loading và chỉ gọi 1 lần',
    (tester) async {
      final repo = _FakeNotificationRepo(1)..failFetch = true;
      final container = await openTab(tester, repo);
      await tester.pump(const Duration(seconds: 10));
      expect(repo.fetchCalls, 1);

      repo.failFetch = false;
      final pending = repo.pendingFetch = Completer();
      await tester.tap(find.text('Thử lại'));
      unawaited(container.read(notificationsProvider.notifier).refresh());
      await tester.pump();
      expect(find.byType(CircularProgressIndicator), findsOneWidget);
      expect(find.text('Thử lại'), findsNothing);
      expect(repo.fetchCalls, 2);

      pending.complete(pageWith(0));
      await tester.pumpAndSettle();
      expect(find.text('Không có thông báo nào.'), findsOneWidget);
    },
  );

  testWidgets('Danh sách rỗng vẫn kéo để tải lại được', (tester) async {
    final repo = _FakeNotificationRepo(0)..items = [];
    await openTab(tester, repo);
    final calls = repo.fetchCalls;
    await tester.fling(
      find.text('Không có thông báo nào.'),
      const Offset(0, 400),
      1000,
    );
    await tester.pumpAndSettle();
    expect(repo.fetchCalls, calls + 1);
  });

  testWidgets('Đọc tất cả: khóa nút chống bấm đúp khi đang gửi', (
    tester,
  ) async {
    final repo = _FakeNotificationRepo(2)..pendingMarkAllRead = Completer();
    await openTab(tester, repo);

    await tester.tap(find.text('Đọc tất cả'));
    await tester.pump();
    await tester.tap(find.text('Đọc tất cả'), warnIfMissed: false);
    await tester.pump();
    expect(repo.readAllCalls, 1);

    repo.pendingMarkAllRead!.complete();
    await tester.pumpAndSettle();
  });

  testWidgets('BUG-01: thông báo hủy buổi làm mới cả Lịch học và Trang chủ', (
    tester,
  ) async {
    final repo = _FakeNotificationRepo(1);
    repo.items = [
      NotificationItem(
        id: 'n1',
        type: 'INFO',
        title: 'Buổi học đã bị hủy',
        link: 'http://localhost:5173/sessions/ses-1',
        createdAt: DateTime.utc(2026, 12, 20),
      ),
    ];
    final scheduling = _FakeSchedulingRepo();
    await _pumpApp(tester, repo, scheduling: scheduling);
    Future<void> openTab(String label) async {
      await tester.tap(
        find.descendant(
          of: find.byType(NavigationBar),
          matching: find.text(label),
        ),
      );
      await tester.pumpAndSettle();
    }

    expect(find.text('Xem chi tiết'), findsOneWidget);
    await openTab('Lịch học');
    expect(find.text('Sắp tới (1)'), findsOneWidget);

    scheduling.status = SessionStatus.teacherAbsent;
    await openTab('Thông báo');
    await tester.tap(find.text('Buổi học đã bị hủy'));
    await tester.pumpAndSettle();
    expect(find.text('Sắp tới (0)'), findsOneWidget);

    await openTab('Trang chủ');
    expect(find.text('Xem chi tiết'), findsNothing);

    // Kéo làm mới Lịch học thì Trang chủ cũng mới theo.
    scheduling.status = SessionStatus.booked;
    await openTab('Lịch học');
    await tester.fling(find.text('Sắp tới (0)'), const Offset(0, 400), 1000);
    await tester.pumpAndSettle();
    expect(find.text('Sắp tới (1)'), findsOneWidget);
    await openTab('Trang chủ');
    expect(find.text('Xem chi tiết'), findsOneWidget);

    // Mất mạng: kéo làm mới không xóa dữ liệu đang có ở cả hai tab.
    scheduling.offline = true;
    await openTab('Lịch học');
    await tester.fling(find.text('Sắp tới (1)'), const Offset(0, 400), 1000);
    await tester.pumpAndSettle();
    expect(find.text('Sắp tới (1)'), findsOneWidget);
    await openTab('Trang chủ');
    expect(find.text('Xem chi tiết'), findsOneWidget);
  });

  NotificationItem sessionItem(
    String id,
    String title, [
    String link = '/sessions/ses-1',
  ]) => NotificationItem(
    id: id,
    type: 'INFO',
    title: title,
    link: link,
    createdAt: DateTime.utc(2026, 12, 20),
  );

  testWidgets('Đánh dấu đã đọc lỗi mạng: vẫn mở tab, giữ dữ liệu đang có', (
    tester,
  ) async {
    final repo = _FakeNotificationRepo(1)
      ..items = [sessionItem('n1', 'Nhắc lịch học')]
      ..pendingMarkRead = Completer();
    final scheduling = _FakeSchedulingRepo();
    final container = await _pumpApp(tester, repo, scheduling: scheduling);
    final router = container.read(appRouterProvider)..go('/student/schedule');
    await tester.pumpAndSettle();
    router.go('/student/notifications');
    await tester.pumpAndSettle();

    scheduling.offline = true;
    await tester.tap(find.text('Nhắc lịch học'));
    repo.pendingMarkRead!.completeError(_offlineError());
    await tester.pumpAndSettle();
    expect(router.state.uri.path, '/student/schedule');
    expect(find.text('Sắp tới (1)'), findsOneWidget);
  });

  testWidgets(
    'Mở lại thông báo đã đọc: mất mạng giữ dữ liệu, có mạng tải mới',
    (tester) async {
      final repo = _FakeNotificationRepo(0)
        ..items = [
          sessionItem(
            'n1',
            'Nhắc lịch học',
          ).copyWith(readAt: DateTime.utc(2026, 12, 21)),
        ];
      final scheduling = _FakeSchedulingRepo();
      final container = await _pumpApp(tester, repo, scheduling: scheduling);
      final router = container.read(appRouterProvider)..go('/student/schedule');
      await tester.pumpAndSettle();
      router.go('/student/notifications');
      await tester.pumpAndSettle();

      scheduling.offline = true;
      repo.failFetch = true;
      await tester.tap(find.text('Nhắc lịch học'));
      await tester.pumpAndSettle();
      expect(router.state.uri.path, '/student/schedule');
      expect(find.text('Sắp tới (1)'), findsOneWidget);

      scheduling
        ..offline = false
        ..status = SessionStatus.cancelledOnTime;
      repo.failFetch = false;
      router.go('/student/notifications');
      await tester.pumpAndSettle();
      await tester.tap(find.text('Nhắc lịch học'));
      await tester.pumpAndSettle();
      expect(find.text('Sắp tới (0)'), findsOneWidget);
      expect(repo.readIds, isEmpty);
    },
  );

  testWidgets('Bấm đúp chỉ mở 1 lần; đã sang tab khác thì không bị kéo về', (
    tester,
  ) async {
    final repo = _FakeNotificationRepo(1)
      ..items = [sessionItem('n1', 'Nhắc lịch học')]
      ..pendingMarkRead = Completer();
    final container = await openTab(tester, repo);
    final router = container.read(appRouterProvider);

    await tester.tap(find.text('Nhắc lịch học'));
    await tester.pump();
    await tester.tap(find.text('Nhắc lịch học'));
    await tester.pump();
    expect(repo.readIds, ['n1']);
    expect(router.state.uri.path, '/student/notifications');

    router.go('/student/profile');
    await tester.pump();
    repo.pendingMarkRead!.complete();
    await tester.pumpAndSettle();
    expect(router.state.uri.path, '/student/profile');
  });

  testWidgets('Bấm thông báo khác khi đang gửi: mở theo lần bấm sau cùng', (
    tester,
  ) async {
    final repo = _FakeNotificationRepo(2)
      ..items = [
        sessionItem('n1', 'Nhắc lịch học'),
        sessionItem('n2', 'Lộ trình mới', '/student/learning-path'),
      ]
      ..pendingMarkRead = Completer();
    final container = await openTab(tester, repo);
    await tester.tap(find.text('Nhắc lịch học'));
    await tester.pump();
    await tester.tap(find.text('Lộ trình mới'));
    await tester.pump();
    repo.pendingMarkRead!.complete();
    await tester.pumpAndSettle();
    expect(repo.readIds, ['n1', 'n2']);
    expect(
      container.read(appRouterProvider).state.uri.path,
      '/student/learning-path',
    );
  });

  for (final (role, link, tab, path) in [
    (
      UserRole.student,
      '/student/progress',
      '/student/learning-path',
      '/assignments',
    ),
    (UserRole.student, '/student/packages', '/student/profile', '/enrollments'),
    (UserRole.teacher, '/sessions/x', '/teacher/schedule', '/sessions'),
    (
      UserRole.teacher,
      '/teacher/students/x',
      '/teacher/students',
      '/session-reports',
    ),
  ]) {
    testWidgets('Mở "$link" (${role.name}) tải lại $path', (tester) async {
      final repo = _FakeNotificationRepo(1);
      repo.items = [
        NotificationItem(
          id: 'n1',
          type: 'INFO',
          title: 'Có cập nhật',
          link: link,
          createdAt: DateTime.utc(2026, 12, 20),
        ),
      ];
      final log = <String>[];
      final container = await _pumpApp(
        tester,
        repo,
        requestLog: log,
        auth: AuthState(
          user: _student.copyWith(role: role),
          isInitialized: true,
        ),
      );
      final router = container.read(appRouterProvider)..go(tab);
      await tester.pumpAndSettle();
      if (path == '/assignments') {
        await tester.tap(find.text('Bài tập'));
        await tester.pumpAndSettle();
      }
      router.go('/${role.name}/notifications');
      await tester.pumpAndSettle();
      expect(log, contains(path));

      log.clear();
      await tester.tap(find.text('Có cập nhật'));
      await tester.pumpAndSettle();
      expect(router.state.uri.path, tab);
      expect(log, contains(path));
    });
  }

  testWidgets('Có phiếu đánh giá: tab Lộ trình cũng tải lại khi mở', (
    tester,
  ) async {
    final repo = _FakeNotificationRepo(1)
      ..items = [sessionItem('n1', 'Đã có nhận xét buổi học')];
    final log = <String>[];
    final container = await _pumpApp(tester, repo, requestLog: log);
    final router = container.read(appRouterProvider)
      ..go('/student/learning-path');
    await tester.pumpAndSettle();
    router.go('/student/notifications');
    await tester.pumpAndSettle();
    log.clear();
    await tester.tap(find.text('Đã có nhận xét buổi học'));
    await tester.pumpAndSettle();
    router.go('/student/learning-path');
    await tester.pumpAndSettle();
    expect(log, contains(contains('learning-path')));
  });

  testWidgets('Bấm nhanh 2 thông báo: chỉ lần sau cùng làm mới dữ liệu', (
    tester,
  ) async {
    final first = Completer<void>();
    final second = Completer<void>();
    final repo = _FakeNotificationRepo(2)
      ..items = [
        sessionItem('n1', 'Nhắc lịch học'),
        sessionItem('n2', 'Lộ trình mới', '/student/learning-path'),
      ]
      ..pendingMarkRead = first;
    final log = <String>[];
    final container = await _pumpApp(tester, repo, requestLog: log);
    container.read(appRouterProvider).go('/student/notifications');
    // Giữ provider luôn hoạt động để mỗi lần làm mới đều gọi API.
    container.listen(studentHomeProvider, (_, _) {});
    await tester.pumpAndSettle();
    log.clear();

    await tester.tap(find.text('Nhắc lịch học'));
    await tester.pump();
    repo.pendingMarkRead = second;
    await tester.tap(find.text('Lộ trình mới'));
    await tester.pump();
    first.complete();
    await tester.pumpAndSettle();
    expect(log, isEmpty);

    second.complete();
    await tester.pumpAndSettle();
    expect(log, isNotEmpty);
  });

  testWidgets('Thông báo chưa có màn hình đích: không làm mới dữ liệu', (
    tester,
  ) async {
    final repo = _FakeNotificationRepo(1)
      ..items = [sessionItem('n1', 'Bài kiểm tra mới', '/student/tests')];
    final log = <String>[];
    final container = await _pumpApp(tester, repo, requestLog: log);
    final router = container.read(appRouterProvider)
      ..go('/student/notifications');
    container.listen(studentHomeProvider, (_, _) {});
    await tester.pumpAndSettle();
    log.clear();

    await tester.tap(find.text('Bài kiểm tra mới'));
    await tester.pumpAndSettle();
    expect(repo.readIds, ['n1']);
    expect(router.state.uri.path, '/student/notifications');
    expect(log, isEmpty);
  });

  for (final (role, type, tab) in [
    (UserRole.student, 'REPORT_SUBMITTED', '/student/learning-path'),
    (UserRole.teacher, 'REPORT_OVERDUE', '/teacher/students'),
  ]) {
    testWidgets('$type mở tab có phiếu đánh giá', (tester) async {
      final repo = _FakeNotificationRepo(1)
        ..items = [
          NotificationItem(
            id: 'n1',
            type: type,
            title: 'Phiếu đánh giá',
            link: 'https://k.vn/sessions/x',
            createdAt: DateTime.utc(2026, 12, 20),
          ),
        ];
      final container = await _pumpApp(
        tester,
        repo,
        auth: AuthState(
          user: _student.copyWith(role: role),
          isInitialized: true,
        ),
      );
      final router = container.read(appRouterProvider)
        ..go('/${role.name}/notifications');
      await tester.pumpAndSettle();
      await tester.tap(find.text('Phiếu đánh giá'));
      await tester.pumpAndSettle();
      expect(router.state.uri.path, tab);
    });
  }

  test('resolveNotificationLink chỉ trả route đang có trên mobile', () {
    for (final (link, role, expected) in [
      ('/student/learning-path', UserRole.student, '/student/learning-path'),
      ('/student/assignments', UserRole.student, '/student/learning-path'),
      ('/student/progress', UserRole.student, '/student/learning-path'),
      ('/student/packages', UserRole.student, '/student/profile'),
      ('https://k.vn/student/book', UserRole.student, '/student/schedule'),
      ('https://k.vn/sessions/1', UserRole.student, '/student/schedule'),
      ('https://k.vn/sessions/1', UserRole.teacher, '/teacher/schedule'),
      ('/teacher/students/1', UserRole.teacher, '/teacher/students'),
      ('/teacher/grading/1', UserRole.teacher, null),
      ('/student/attempts/1/result', UserRole.student, null),
      ('/teacher/students', UserRole.student, null),
      ('/admin/users', UserRole.student, null),
      (null, UserRole.student, null),
    ]) {
      expect(resolveNotificationLink(link, role), expected, reason: '$link');
    }
  });
}
