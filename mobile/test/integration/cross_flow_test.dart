import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/app.dart';
import 'package:kemcap_mobile/core/network/api_client.dart';
import 'package:kemcap_mobile/core/storage/token_storage.dart';
import 'package:kemcap_mobile/features/auth/providers/auth_provider.dart';
import 'package:kemcap_mobile/features/scheduling/providers/student_home_provider.dart';
import 'package:material_ui/material_ui.dart';

import 'fake_backend.dart';

/// Test giao cắt MOB-16: chạy app thật (router, shell, provider, repository,
/// interceptor) theo kịch bản mục 8.2 của docs/MOBILE_PLAN.md, chỉ giả tầng HTTP.
void main() {
  late FakeBackend backend;
  final storage = TokenStorage();

  setUp(() {
    backend = FakeBackend();
    FlutterSecureStorage.setMockInitialValues({});
  });
  tearDown(() => expect(backend.unhandled, isEmpty));

  Dio newDio() =>
      Dio(BaseOptions(baseUrl: 'http://test.local/api/v1'))
        ..httpClientAdapter = backend;

  Future<void> login(
    WidgetTester tester,
    String email, {
    String password = kPassword,
  }) async {
    await tester.enterText(find.byType(TextFormField).at(0), email);
    await tester.enterText(find.byType(TextFormField).at(1), password);
    await tester.tap(find.widgetWithText(FilledButton, 'Đăng nhập'));
    await tester.pumpAndSettle();
  }

  Future<void> pumpApp(WidgetTester tester, [String? loginAs]) async {
    tester.view
      ..physicalSize = const Size(800, 2400)
      ..devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          schedulingClockProvider.overrideWithValue(() => kNow),
          dioProvider.overrideWith((ref) {
            final dio = newDio();
            dio.interceptors.add(
              AuthInterceptor(
                dio: dio,
                storage: storage,
                refreshDio: newDio(),
                onSessionExpired: () =>
                    ref.read(authProvider.notifier).handleSessionExpired(),
                onConsentRequired: () =>
                    ref.read(authProvider.notifier).markConsentRequired(),
              ),
            );
            return dio;
          }),
        ],
        child: const KemCapApp(),
      ),
    );
    await tester.pumpAndSettle();
    if (loginAs != null) await login(tester, loginAs);
  }

  Finder tab(String label) => find.descendant(
    of: find.byType(NavigationBar),
    matching: find.text(label),
  );
  Finder key(String value) => find.byKey(ValueKey(value));

  Future<void> tapAndSettle(WidgetTester tester, Finder finder) async {
    await tester.ensureVisible(finder);
    await tester.tap(finder);
    await tester.pumpAndSettle();
  }

  Finder badge(String count) => find.widgetWithText(Badge, count);
  void expectBadgeHidden(WidgetTester tester) =>
      expect(tester.widget<Badge>(find.byType(Badge)).isLabelVisible, isFalse);

  testWidgets('sai mật khẩu và Giáo vụ bị chặn, sau đó Học viên vào được', (
    tester,
  ) async {
    await pumpApp(tester);
    await login(tester, kStudent, password: 'sai-mat-khau');
    expect(find.text('Email hoặc mật khẩu không đúng'), findsOneWidget);
    expect(backend.refreshCalls, 0);

    await login(tester, kAdmin);
    expect(
      find.textContaining('dành cho Học viên và Giáo viên'),
      findsOneWidget,
    );
    expect(await storage.readAccessToken(), isNull);

    await login(tester, kStudent);
    expect(find.text('Buổi học sắp tới'), findsOneWidget);
  });

  testWidgets('token hết hạn khi nhiều API chạy song song: refresh 1 lần', (
    tester,
  ) async {
    await pumpApp(tester, kStudent);
    backend
      ..validToken = 'server-rotated'
      ..log.clear();
    await tapAndSettle(tester, tab('Lịch học'));

    // Mỗi request bị 401 rồi được gửi lại sau khi refresh.
    expect(backend.log.where((c) => c == 'GET /sessions').length, 4);
    expect(backend.refreshCalls, 1);
    expect(await storage.readRefreshToken(), 'refresh-2');
    expect(find.text('Sắp tới (1)'), findsOneWidget);
  });

  testWidgets('refresh token bị thu hồi thì về màn đăng nhập, xóa phiên', (
    tester,
  ) async {
    await pumpApp(tester, kStudent);
    backend
      ..validToken = 'server-rotated'
      ..refreshRevoked = true;
    await tapAndSettle(tester, tab('Lịch học'));
    expect(find.widgetWithText(FilledButton, 'Đăng nhập'), findsOneWidget);
    expect(await storage.readAccessToken(), isNull);
  });

  testWidgets('đặt lịch ở tab Lịch học thì Trang chủ cập nhật theo', (
    tester,
  ) async {
    await pumpApp(tester, kStudent);
    expect(find.text('5'), findsOneWidget);
    expect(find.text('Xem chi tiết'), findsOneWidget);

    await tapAndSettle(tester, tab('Lịch học'));
    await tapAndSettle(tester, key('schedule_segment_book'));
    await tapAndSettle(tester, key('slot_item_${hoursFromNow(8)}'));
    await tapAndSettle(tester, key('confirm_booking_button'));

    expect(find.text('Đặt lịch học thành công!'), findsOneWidget);
    expect(find.text('Sắp tới (2)'), findsOneWidget);
    expect(key('session_card_ses-new'), findsOneWidget);

    await tapAndSettle(tester, tab('Trang chủ'));
    expect(find.text('4'), findsOneWidget);
    expect(find.text('Xem chi tiết'), findsNWidgets(2));
  });

  testWidgets('đọc thông báo: badge giảm, mở đúng tab, đọc hết thì về 0', (
    tester,
  ) async {
    await pumpApp(tester, kStudent);
    expect(badge('2'), findsOneWidget);

    await tapAndSettle(tester, tab('Thông báo'));
    await tapAndSettle(tester, find.text('Nhắc lịch học'));
    expect(key('schedule_segment_sessions'), findsOneWidget);
    expect(badge('1'), findsOneWidget);

    await tapAndSettle(tester, tab('Thông báo'));
    await tapAndSettle(tester, find.text('Đọc tất cả'));
    expectBadgeHidden(tester);
  });

  testWidgets(
    'gói được kích hoạt, gia hạn: mở thông báo thì mọi tab mới theo',
    (tester) async {
      backend
        ..prospect = true
        ..notify('n-3', 'Gói học đã kích hoạt', '/student/packages');
      await pumpApp(tester, kStudent);
      await tapAndSettle(tester, find.text('Xem thông báo'));
      backend.prospect = false;
      await tapAndSettle(tester, find.text('Gói học đã kích hoạt'));
      expect(find.text('Gói 10 buổi · còn 5 buổi'), findsOneWidget);
      await tapAndSettle(tester, tab('Trang chủ'));
      expect(find.text('5'), findsOneWidget);

      backend
        ..remaining = 9
        ..notify('n-4', 'Gói học đã gia hạn', '/student/packages');
      await tapAndSettle(tester, tab('Thông báo'));
      await tester.fling(
        find.text('Gói học đã kích hoạt'),
        const Offset(0, 600),
        1000,
      );
      await tester.pumpAndSettle();
      await tapAndSettle(tester, find.text('Gói học đã gia hạn'));
      expect(find.text('Gói 10 buổi · còn 9 buổi'), findsOneWidget);
      await tapAndSettle(tester, tab('Trang chủ'));
      expect(find.text('9'), findsOneWidget);
    },
  );

  testWidgets('đổi giáo viên: mở thông báo thì slot trống được tải lại', (
    tester,
  ) async {
    backend.notify('n-3', 'Đổi giáo viên phụ trách', '/student/book');
    await pumpApp(tester, kStudent);
    await tapAndSettle(tester, tab('Lịch học'));
    await tapAndSettle(tester, key('schedule_segment_book'));
    expect(key('slot_item_${hoursFromNow(8)}'), findsOneWidget);

    backend.slotHour = 10;
    await tapAndSettle(tester, tab('Thông báo'));
    await tapAndSettle(tester, find.text('Đổi giáo viên phụ trách'));
    expect(key('slot_item_${hoursFromNow(8)}'), findsNothing);
    expect(key('slot_item_${hoursFromNow(10)}'), findsOneWidget);
  });

  testWidgets('chốt kết quả: buổi rời Chờ chốt và sang Lịch sử', (
    tester,
  ) async {
    await pumpApp(tester, kTeacher);
    await tapAndSettle(tester, key('pending_outcome_banner'));
    await tapAndSettle(tester, key('teacher_session_card_ses-ended'));
    await tapAndSettle(tester, key('outcome_option_COMPLETED'));
    await tapAndSettle(tester, key('confirm_outcome_button'));

    expect(find.text('Đã chốt kết quả buổi học thành công!'), findsOneWidget);
    expect(find.text('Chờ chốt (0)'), findsOneWidget);
    expect(find.text('Lịch sử (1)'), findsOneWidget);
    expect(key('pending_outcome_banner'), findsNothing);
  });

  testWidgets('đăng xuất Học viên rồi đăng nhập Giáo viên: không lẫn dữ liệu', (
    tester,
  ) async {
    await pumpApp(tester, kStudent);
    await tapAndSettle(tester, tab('Hồ sơ'));
    await tapAndSettle(
      tester,
      find.widgetWithText(OutlinedButton, 'Đăng xuất'),
    );
    await tapAndSettle(tester, find.widgetWithText(FilledButton, 'Đăng xuất'));
    expect(await storage.readAccessToken(), isNull);

    backend.log.clear();
    await login(tester, kTeacher);

    expect(find.widgetWithText(AppBar, 'Lịch dạy'), findsOneWidget);
    expect(tab('Trang chủ'), findsNothing);
    expectBadgeHidden(tester);
    expect(
      backend.log,
      isNot(contains(anyOf('GET /me/student-status', 'GET /enrollments'))),
    );
  });
}
