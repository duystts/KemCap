import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/app.dart';
import 'package:kemcap_mobile/core/router/app_router.dart';
import 'package:kemcap_mobile/features/auth/models/user_summary.dart';
import 'package:kemcap_mobile/features/auth/providers/auth_provider.dart';
import 'package:kemcap_mobile/features/notifications/data/notification_repository.dart';
import 'package:kemcap_mobile/features/notifications/models/notification_dto.dart';
import 'package:kemcap_mobile/features/notifications/presentation/notifications_tab.dart';
import 'package:kemcap_mobile/features/notifications/providers/notifications_provider.dart';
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
}

class _FakeNotificationRepo extends NotificationRepository {
  _FakeNotificationRepo(this.unread) : super(Dio());

  int unread;
  int readAllCalls = 0;
  bool failFetch = false;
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
    if (unread > 0) unread--;
    items = [
      for (final e in items)
        e.id == id ? e.copyWith(readAt: DateTime.utc(2026, 12, 21)) : e,
    ];
  }

  @override
  Future<void> markAllRead() async {
    readAllCalls++;
    unread = 0;
  }
}

Future<ProviderContainer> _pumpApp(
  WidgetTester tester,
  _FakeNotificationRepo repo, {
  AuthState auth = const AuthState(user: _student, isInitialized: true),
}) async {
  final container = ProviderContainer(
    overrides: [
      authProvider.overrideWith(() => _FakeAuth(auth)),
      notificationRepositoryProvider.overrideWithValue(repo),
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

  test('resolveNotificationLink chỉ nhận đường dẫn nội bộ theo vai trò', () {
    expect(
      resolveNotificationLink('/student/learning-path'),
      '/student/learning-path',
    );
    expect(
      resolveNotificationLink('https://kemcap.vn/teacher/students'),
      '/teacher/students',
    );
    expect(resolveNotificationLink('/admin/users'), isNull);
    expect(resolveNotificationLink(null), isNull);
  });
}
